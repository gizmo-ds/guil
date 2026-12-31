package dev.aika.guil.ui;

import dev.aika.guil.Length;
import dev.aika.guil.Node;
import dev.aika.guil.Position;
import dev.aika.guil.ui.UiStyle.Builder;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/** A virtual world is the layer itself, not another wrapper around each item. */
final class CanvasWindow<K> extends UiNode {
    private final CanvasItemSource<K> source;
    private final double overscan;
    private Map<K, UiNode> mounted = Map.of();
    private CanvasViewport area;
    private double queryZoom;
    private boolean dirty;
    boolean selecting;

    CanvasWindow(double overscan, CanvasItemSource<K> source) {
        super(Node.column(), List.of());
        if (!Double.isFinite(overscan) || overscan < 0) throw new IllegalArgumentException("Invalid canvas overscan");
        this.overscan = overscan;
        this.source = Objects.requireNonNull(source);
    }

    void invalidate() {
        dirty = true;
        if (runtime != null) runtime.markBoundsDirty();
    }

    @Override void onComputedStyleChanged() {
        if (runtime != null && (area == CanvasViewport.ALL || gcss != null && gcss.scope != null
                && (gcss.scope.states & (GcssData.EMPTY | GcssData.POSITION)) != 0)) runtime.markBoundsDirty();
    }

    // Check once per geometry pass, not once per item appended by a query.
    private boolean readsChildren() {
        var scope = gcss == null ? null : gcss.scope;
        if (scope == null) return false;
        if (scope.impact(this, GcssData.EMPTY) != 0) return true;
        if ((scope.states & GcssData.POSITION) != 0) {
            for (UiNode child : children) if (scope.impact(child, GcssData.POSITION) != 0) return true;
        }
        return false;
    }

    @Override void onAfterLayout() { runtime.afterGeometry(this); }

    @Override void onGeometryReady() {
        if (runtime == null) return; // An enclosing window may have removed this subtree.
        InfiniteCanvas canvas = (InfiniteCanvas) parent;
        // A pan can move the entire world box outside the viewport. Its children still overflow it.
        UiRect clip = canvas.childClip;
        CanvasViewport next;
        if (readsChildren()) next = CanvasViewport.ALL;
        else if (clip.isEmpty()) next = CanvasViewport.EMPTY;
        else {
            double left = geometry.localX(clip.left()) - bounds.left() + canvas.originX();
            double top = geometry.localY(clip.top()) - bounds.top() + canvas.originY();
            double right = geometry.localX(clip.right()) - bounds.left() + canvas.originX();
            double bottom = geometry.localY(clip.bottom()) - bounds.top() + canvas.originY();
            double pad = overscan / localGeometry.scale;
            // Zooming out can bring a screen-space stroke into view even inside the cached area.
            if (!dirty && area != null && canvas.zoom() >= queryZoom
                    && area.left() <= left && area.top() <= top && area.right() >= right && area.bottom() >= bottom
                    && area.right() - area.left() <= right - left + 4 * pad
                    && area.bottom() - area.top() <= bottom - top + 4 * pad) return;
            next = new CanvasViewport(left - pad, top - pad, right + pad, bottom + pad);
        }
        if (!dirty && next == area) return;
        area = next;
        dirty = false;
        refresh(canvas);
    }

    void refresh(InfiniteCanvas canvas) {
        if (area == null) return;
        try {
            queryZoom = canvas.zoom();
            select(canvas, area);
        } catch (RuntimeException | Error failure) {
            invalidate();
            throw failure;
        }
    }

    private void select(InfiniteCanvas canvas, CanvasViewport next) {
        Set<K> pinned = null;
        for (var entry : mounted.entrySet()) {
            if (runtime.keepsMounted(entry.getValue())) {
                if (pinned == null) pinned = new HashSet<>();
                pinned.add(entry.getKey());
            }
        }
        var order = new ArrayList<UiNode>(mounted.size());
        var selected = new HashMap<K, UiNode>();
        var moves = new ArrayList<Move>();
        CanvasItemSource.Recycling<K> recycling = next != CanvasViewport.ALL && !mounted.isEmpty()
            && source instanceof CanvasItemSource.Recycling<K> r ? r : null;
        var entering = recycling == null ? List.<Incoming<K>>of() : new ArrayList<Incoming<K>>();
        int before = children.size();
        // Defer position updates until the full order is known; each append shifts every reverse index.
        selecting = true;
        try {
            source.query(next, pinned == null ? Set.of() : pinned, (key, x, y) -> {
                Objects.requireNonNull(key, "Canvas item key");
                if (selected.containsKey(key)) throw new IllegalArgumentException("Duplicate canvas key: " + key);
                UiNode node = mounted.get(key);
                if (node == null && recycling == null) node = mount(source.item(key));
                selected.put(key, node);
                float left = (float) (x - canvas.originX()), top = (float) (y - canvas.originY());
                if (node == null) entering.add(new Incoming<>(key, order.size(), left, top));
                else if (!positioned(node, left, top)) moves.add(new Move(node, left, top));
                order.add(node);
            });
            // Only now do we know which old keys actually left, including keys emitted last.
            if (!entering.isEmpty()) match(recycling, selected, pinned, entering);
            for (Incoming<K> item : entering) {
                UiNode node = item.previous == null ? mount(source.item(item.key)) : mounted.get(item.previous);
                selected.put(item.key, node);
                order.set(item.index, node);
                if (!positioned(node, item.left, item.top)) moves.add(new Move(node, item.left, item.top));
            }
            // A failed query or entering item must not move or rebind any old root.
            for (Incoming<K> item : entering) {
                if (item.previous == null) continue;
                UiNode root = order.get(item.index);
                // New attributes may enable a transition for the first time. There is no
                // before-change style for this key, even though its root has old bounds.
                UiRuntime owner = runtime;
                UiNode previous = owner.rebinding;
                owner.rebinding = root;
                try {
                    recycling.rebind(item.previous, item.key, root);
                } finally {
                    owner.rebinding = previous;
                }
            }
            for (Move move : moves) move.node.style(move);
        } catch (RuntimeException | Error failure) {
            // mount appends. Keep the old scopes alive until all new items have bound successfully.
            for (int i = children.size() - 1; i >= before; i--) {
                UiNode child = children.get(i);
                UiRuntime.cleanup(failure, () -> remove(child));
            }
            throw failure;
        } finally {
            selecting = false;
        }
        mounted = selected;
        if (!children.equals(order)) replaceChildren(order);
        else if (before != children.size()) GcssStyleResolver.structureChanged(this, before, before);
    }

    private static final class Incoming<K> {
        final K key;
        final int index;
        final float left, top;
        K previous;

        Incoming(K key, int index, float left, float top) {
            this.key = key;
            this.index = index;
            this.left = left;
            this.top = top;
        }
    }

    private void match(CanvasItemSource.Recycling<K> recycling, Map<K, UiNode> selected,
                       Set<K> pinned, List<Incoming<K>> entering) {
        var groups = new IdentityHashMap<Object, ArrayDeque<K>>();
        for (var entry : mounted.entrySet()) {
            K key = entry.getKey();
            if (selected.containsKey(key) || pinned != null && pinned.contains(key)) continue;
            Object group = recycling.reuseGroup(key);
            UiNode root = entry.getValue();
            if (group != null && !runtime.hasPointerState(root) && reusable(root)) {
                groups.computeIfAbsent(group, ignored -> new ArrayDeque<>()).add(key);
            }
        }
        if (groups.isEmpty()) return;
        for (Incoming<K> item : entering) {
            var available = groups.get(recycling.reuseGroup(item.key));
            if (available != null) item.previous = available.poll();
        }
    }

    private static boolean reusable(UiNode node) {
        if (node.visuals != null || node.gcss != null && node.gcss.partEffects != null) return false;
        for (int i = 0; i < node.children.size(); i++) if (!reusable(node.children.get(i))) return false;
        return true;
    }

    private record Move(UiNode node, float x, float y) implements Consumer<Builder> {
        @Override public void accept(UiStyle.Builder style) { style.absolute().left(x).top(y); }
    }

    private static boolean positioned(UiNode node, float x, float y) {
        var style = node.baseStyle().layoutStyle();
        return style.position() == Position.ABSOLUTE && style.insetLeft().kind() == Length.Kind.PX
            && style.insetTop().kind() == Length.Kind.PX && style.insetLeft().pixels() == x
            && style.insetTop().pixels() == y;
    }

    @Override void onUnmount() {
        mounted = Map.of();
        area = null;
        // Scope-owned children cannot be rebound if the canvas itself is reattached.
        if (!children.isEmpty()) clearChildren();
    }
}
