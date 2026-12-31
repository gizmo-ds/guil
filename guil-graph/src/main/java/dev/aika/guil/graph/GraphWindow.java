package dev.aika.guil.graph;

import dev.aika.guil.graph.Graph.Edge;
import dev.aika.guil.graph.Graph.Endpoint;
import dev.aika.guil.graph.Graph.Node;
import dev.aika.guil.graph.Graph.Snapshot;
import dev.aika.guil.ui.CanvasItemSource;
import dev.aika.guil.ui.CanvasViewport;
import dev.aika.guil.ui.Element;
import dev.aika.guil.ui.InfiniteCanvas;
import dev.aika.guil.ui.Ui;
import dev.aika.guil.ui.UiNode;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/** View-local stacking and collapse survive eviction. No card or socket is needed to query the document. */
final class GraphWindow implements CanvasItemSource.Recycling<GraphWindow.Entry> {
    interface Binding {
        void update(Node node);
        void rebind(Entry entry);
        boolean dragging();
    }

    static final class Entry {
        Node node;
        boolean collapsed;
        boolean required;
        boolean linked;
        boolean recent;
        Binding binding;

        Entry(Node node) { this.node = node; }
    }

    private record Link(Edge edge, Entry from, Entry to) { }

    final InfiniteCanvas canvas = Ui.infiniteCanvas(64, this);
    final List<Edge> candidates = new ArrayList<>();
    final Set<Endpoint> connected = new HashSet<>();
    private final Map<Long, Entry> order = new LinkedHashMap<>();
    private final List<Link> links = new ArrayList<>();
    private final Function<Entry, Element> mount;
    private final double width, height;
    private final WireStyle wire;
    private CanvasViewport area, previous;
    private Entry menuEntry;

    GraphWindow(double width, double height, WireStyle wire, Function<Entry, Element> mount) {
        this.width = width;
        this.height = height;
        this.wire = wire;
        this.mount = mount;
    }

    void update(Snapshot next) {
        order.keySet().retainAll(next.nodes().keySet());
        for (var node : next.nodes().entrySet()) {
            Entry entry = order.get(node.getKey());
            if (entry == null) order.put(node.getKey(), new Entry(node.getValue()));
            else {
                if (entry.node != node.getValue()) {
                    entry.node = node.getValue();
                    if (entry.binding != null) entry.binding.update(entry.node);
                }
                entry.linked = false;
            }
        }
        links.clear();
        connected.clear();
        for (Edge edge : next.edges()) {
            Entry from = order.get(edge.output().node()), to = order.get(edge.input().node());
            from.linked = to.linked = true;
            links.add(new Link(edge, from, to));
            connected.add(edge.output());
            connected.add(edge.input());
        }
        canvas.refreshItems();
    }

    void pinMenu(long id) { menuEntry = order.get(id); }

    void unpinMenu() {
        Entry entry = menuEntry;
        menuEntry = null;
        // Visible cards and wire endpoints were already selected independently of the menu.
        if (entry != null && entry.binding != null && !entry.recent && entry.node.type().parameters().isEmpty()) {
            canvas.invalidateItems();
        }
    }

    void raise(long id) {
        Entry entry = order.remove(id);
        order.put(id, entry);
    }

    void replace(Node node) {
        Entry entry = order.get(node.id());
        Node old = entry.node;
        entry.node = node;
        if (entry.binding != null) entry.binding.update(node);
        if (area == null || area == CanvasViewport.ALL || !node.type().parameters().isEmpty()) return;
        // Every incident edge of an in-window item is already a candidate. A distant
        // move, however, can bring a wire into view without either endpoint entering.
        boolean wasInside = intersects(old), inside = intersects(node);
        if (wasInside != inside || !inside && entry.linked) canvas.invalidateItems();
    }

    private boolean intersects(Node node) {
        // Layout rounds to integer coordinates; do not discard a fractional boundary pixel.
        return area.intersects(node.x() - 1, node.y() - 1, width + 2, height + 2);
    }

    @Override public Element item(Entry entry) { return mount.apply(entry); }

    @Override public Object reuseGroup(Entry entry) {
        Node node = entry.node;
        // Mouse-up releases capture before the drop handler runs. A callback may edit the graph then.
        if (entry == menuEntry || entry.binding != null && entry.binding.dragging()) return null;
        return node.type().parameters().isEmpty() ? node.type() : null;
    }

    @Override public void rebind(Entry previous, Entry next, UiNode root) {
        previous.binding.rebind(next);
    }

    @Override public void query(CanvasViewport area, Set<Entry> pinned, Sink<Entry> items) {
        boolean moving = this.area != null && this.area != CanvasViewport.ALL && !this.area.isEmpty()
            && area != CanvasViewport.ALL && !area.isEmpty() && !area.equals(this.area);
        boolean sweeping = moving && overlaps(this.area, area);
        boolean returning = moving && !sweeping && overlaps(previous, area);
        previous = this.area;
        this.area = area;
        candidates.clear();
        double worldPixel = 1 / canvas.zoom();
        for (Link link : links) {
            Node a = link.from.node, b = link.to.node;
            if (!a.type().parameters().isEmpty() || !b.type().parameters().isEmpty()
                    || WireCurve.intersects(area, a, b, width, height, wire, worldPixel)) {
                candidates.add(link.edge);
                link.from.required = link.to.required = true;
            }
        }
        int spare = 0;
        if (sweeping || returning) {
            // A fractional row entering and leaving the window should not cause a new GCSS
            // mount every few frames. Absorb shrinkage, but never keep an unbounded trail.
            int resident = 0, needed = 0;
            for (Entry entry : order.values()) {
                entry.required |= intersects(entry.node);
                if (entry.required) needed++;
                if (entry.binding != null && entry.node.type().parameters().isEmpty()) resident++;
            }
            spare = returning ? 2 * needed : Math.min(needed, resident - needed);
        }
        for (Entry entry : order.values()) {
            Node node = entry.node;
            boolean nearby = entry.required || !sweeping && !returning && intersects(node);
            boolean keep = nearby || !node.type().parameters().isEmpty() || entry == menuEntry || pinned.contains(entry);
            if (!keep && spare > 0 && entry.binding != null && (sweeping || entry.recent)) {
                keep = true;
                spare--;
            }
            entry.recent = nearby;
            entry.required = false;
            if (keep) items.add(entry, node.x(), node.y());
        }
    }

    private static boolean overlaps(CanvasViewport old, CanvasViewport next) {
        return old != null && old != CanvasViewport.ALL && old.intersects(next.left(), next.top(),
            next.right() - next.left(), next.bottom() - next.top());
    }
}
