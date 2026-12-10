package dev.aika.guil.ui;

import dev.aika.guil.Display;
import dev.aika.guil.Layout;
import dev.aika.guil.LayoutStyle;
import dev.aika.guil.Node;
import dev.aika.guil.Overflow;
import dev.aika.guil.ui.animation.Transition;
import dev.aika.guil.ui.animation.UiState;
import dev.aika.guil.ui.animation.Visual;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/** Retained UI node backed by a {@link Node}, with styling, dynamic children, and reactive {@link State} bindings. */
public class UiNode {
    final Node layout;
    final List<UiNode> children;
    List<UiNode> paintOrder;
    Supplier<UiNode> tooltip;
    private final boolean acceptsChildren;
    private final List<StateBinding<?>> bindings = new ArrayList<>();
    private boolean inputEnabled = true;

    UiNode parent;
    UiStyle style = UiStyle.DEFAULT;
    UiRuntime runtime;
    boolean visible = true;
    UiRect bounds = UiRect.EMPTY;
    UiRect visibleBounds = UiRect.EMPTY;
    UiRect childClip = UiRect.EMPTY;
    NodeVisuals visuals;
    VisualGeometry geometry = VisualGeometry.IDENTITY;
    VisualGeometry localGeometry = VisualGeometry.IDENTITY;
    UiRect screenClip = UiRect.EMPTY;

    UiNode(Node layout, List<UiNode> initialChildren) {
        this(layout, initialChildren, true);
    }

    UiNode(Node layout, List<UiNode> initialChildren, boolean acceptsChildren) {
        this.layout = Objects.requireNonNull(layout, "layout must not be null");
        this.acceptsChildren = acceptsChildren;
        this.children = new ArrayList<>(initialChildren.size());
        for (UiNode child : initialChildren) {
            Objects.requireNonNull(child, "child must not be null");
            if (child.parent != null || child.runtime != null) {
                throw new IllegalArgumentException("UiNode already has a parent");
            }
        }
        for (UiNode child : initialChildren) {
            child.parent = this;
            this.children.add(child);
        }
        this.style = UiStyle.fromLayout(layout.style());
    }

    static UiNode container(boolean row, UiNode... children) {
        Node[] layoutChildren = validateDetachedChildren(children);
        return new UiNode(row ? Node.row(layoutChildren) : Node.column(layoutChildren), Arrays.asList(children), true);
    }

    static Node[] validateDetachedChildren(UiNode[] children) {
        Objects.requireNonNull(children, "children must not be null");
        Set<UiNode> seen = new HashSet<>(children.length * 2);
        Node[] layoutChildren = new Node[children.length];
        for (int i = 0; i < children.length; i++) {
            UiNode child = Objects.requireNonNull(children[i], "child must not be null");
            if (!seen.add(child)) throw new IllegalArgumentException("Duplicate child node");
            if (child.runtime != null) throw new IllegalArgumentException("UI node is already mounted");
            if (child.parent != null) throw new IllegalArgumentException("UiNode already has a parent");
            layoutChildren[i] = child.layout;
        }
        return layoutChildren;
    }

    // ---- Read-only inspection ----

    public UiNode parent() { return parent; }

    public List<UiNode> children() { return List.copyOf(children); }

    public UiStyle style() { return style; }

    /** Last computed unclipped layout bounds, before visual transforms. */
    public UiRect bounds() { return bounds; }

    /** Last computed ancestor-clipped visible bounds in viewport logical pixels. */
    public UiRect visibleBounds() {
        return geometry == VisualGeometry.IDENTITY || visibleBounds.isEmpty()
            ? visibleBounds : geometry.screenRect(visibleBounds).intersect(screenClip);
    }

    boolean containsPointer(double x, double y) {
        return screenClip.contains(x, y) && bounds.contains(geometry.localX(x), geometry.localY(y));
    }

    public boolean hasLayout() { return layout.hasLayout(); }

    public Layout layoutSnapshot() { return layout.layout(); }

    public boolean visible() { return visible; }

    // ---- Style & visibility ----

    public UiNode style(Consumer<UiStyle.Builder> editor) {
        Objects.requireNonNull(editor, "editor must not be null");
        if (runtime != null) runtime.checkUserMutation();
        UiStyle.Builder builder = style.toBuilder();
        editor.accept(builder);
        applyStyle(builder.build());
        return this;
    }

    /** Replaces this node's style with an immutable style snapshot. */
    public UiNode style(UiStyle style) {
        if (runtime != null) runtime.checkUserMutation();
        applyStyle(Objects.requireNonNull(style, "style must not be null"));
        return this;
    }

    public UiNode clip() {
        return style(UiStyle.Builder::clip);
    }

    /** Shows freshly created content in a top-level tooltip after hovering. Pass null to clear it. */
    public UiNode tooltip(Supplier<UiNode> content) {
        if (runtime != null) runtime.checkUserMutation();
        tooltip = content;
        return this;
    }

    /** Toggles visibility ({@link Display#NONE} when hidden) without overwriting configured {@link Display}. */
    public UiNode visible(boolean visible) {
        if (runtime != null) runtime.checkUserMutation();
        if (this.visible == visible) return this;
        this.visible = visible;
        syncLayoutStyle();
        if (runtime != null) {
            runtime.nodeAvailabilityChanged(this);
            runtime.markLayoutDirty();
        }
        return this;
    }

    public UiNode visible(ReadOnlyState<Boolean> state) {
        bindReplacing("visible", state, value -> visible(Boolean.TRUE.equals(value)));
        return this;
    }

    /** Returns this node's input setting. An ancestor can also disable input for this node. */
    public boolean inputEnabled() { return inputEnabled; }

    /**
     * Enables or disables input for this subtree while preserving layout and painting.
     * Disabling skips pointer hits and releases focus and pointer capture in the subtree.
     * For modal content, the overlay still controls backdrop input and dismissal.
     */
    public UiNode inputEnabled(boolean enabled) {
        if (runtime != null) runtime.checkUserMutation();
        if (inputEnabled == enabled) return this;
        inputEnabled = enabled;
        if (runtime != null) runtime.nodeAvailabilityChanged(this);
        return this;
    }

    /** Binds this subtree's input setting to a Boolean state. */
    public UiNode inputEnabled(ReadOnlyState<Boolean> state) {
        bindReplacing("inputEnabled", state, value -> inputEnabled(Boolean.TRUE.equals(value)));
        return this;
    }

    public <T> UiNode bindStyle(ReadOnlyState<T> state, BiConsumer<T, UiStyle.Builder> updater) {
        Objects.requireNonNull(updater, "updater must not be null");
        return bind(state, value -> style(b -> updater.accept(value, b)));
    }

    /** Sets the node's base paint-only properties. Scaling is centered on its layout box. */
    public UiNode visual(Consumer<Visual.Builder> editor) {
        visuals().base = describeVisual(editor);
        return this;
    }

    /**
     * Sets a paint-only override for an interaction state. For an enabled node the focused,
     * hovered, and pressed overrides are applied in that order. Disabled nodes only use the disabled override.
     */
    public UiNode visualWhen(UiState state, Consumer<Visual.Builder> editor) {
        Objects.requireNonNull(state, "state must not be null");
        visuals().states.put(state, describeVisual(editor));
        return this;
    }

    /** Binds a paint-only contribution. Translation adds, and scale and opacity multiply. */
    public <T> UiNode bindVisual(ReadOnlyState<T> state, BiConsumer<T, Visual.Builder> updater) {
        Objects.requireNonNull(updater, "updater must not be null");
        bindReplacing("visual", state, value -> visuals().bound = describeVisual(builder -> updater.accept(value, builder)));
        return this;
    }

    /** Sets how paint-only property changes interpolate. */
    public UiNode transition(Transition transition) {
        Objects.requireNonNull(transition, "transition must not be null");
        visuals().transition = transition;
        return this;
    }

    NodeVisuals visuals() {
        if (runtime != null) runtime.checkUserMutation();
        if (visuals == null) {
            visuals = new NodeVisuals();
            if (runtime != null) runtime.addVisualNode(this);
        }
        return visuals;
    }

    private static Visual describeVisual(Consumer<Visual.Builder> editor) {
        Visual.Builder builder = Visual.builder();
        Objects.requireNonNull(editor, "visual editor must not be null").accept(builder);
        return builder.build();
    }

    public <T> UiNode bindChildren(ReadOnlyState<T> state, Function<T, List<? extends UiNode>> builder) {
        Objects.requireNonNull(builder, "builder must not be null");
        ensureAcceptsChildren();
        return bind(state, value -> {
            List<? extends UiNode> next = Objects.requireNonNull(builder.apply(value), "children builder returned null");
            setChildren(next);
        });
    }

    /** Observes {@code state} while mounted; unsubscribes automatically on detach or runtime close. */
    public <T> UiNode bind(ReadOnlyState<T> state, Consumer<T> onChange) {
        addBinding(null, state, onChange);
        return this;
    }

    <T> void bindReplacing(String slot, ReadOnlyState<T> state, Consumer<T> onChange) {
        addBinding(Objects.requireNonNull(slot), state, onChange);
    }

    private <T> void addBinding(String slot, ReadOnlyState<T> state, Consumer<T> onChange) {
        Objects.requireNonNull(state, "state must not be null");
        Objects.requireNonNull(onChange, "onChange must not be null");
        if (!(state instanceof StateImpl<T> impl)) {
            throw new IllegalArgumentException("State must be created by UiScope");
        }
        if (runtime != null) {
            runtime.checkUserMutation();
            if (!impl.belongsTo(runtime)) {
                throw new IllegalArgumentException("State must belong to this UiRuntime's UiScope");
            }
        }
        StateBinding<T> binding = new StateBinding<>(slot, impl, onChange);
        if (slot != null) {
            for (int i = 0; i < bindings.size(); i++) {
                StateBinding<?> previous = bindings.get(i);
                if (!slot.equals(previous.slot)) continue;
                previous.detach();
                bindings.set(i, binding);
                if (runtime != null) binding.attach();
                return;
            }
        }
        bindings.add(binding);
        if (runtime != null) binding.attach();
    }

    // ---- Dynamic child mutation ----

    public UiNode add(UiNode... nodes) {
        Objects.requireNonNull(nodes, "nodes must not be null");
        if (nodes.length == 0) return this;
        ensureAcceptsChildren();
        if (runtime != null) runtime.checkUserMutation();

        Set<UiNode> seen = new HashSet<>(nodes.length * 2);
        Node[] layoutNodes = new Node[nodes.length];
        for (int i = 0; i < nodes.length; i++) {
            UiNode child = Objects.requireNonNull(nodes[i], "child must not be null");
            if (!seen.add(child)) throw new IllegalArgumentException("Duplicate child node in add()");
            validateNewChild(child, false);
            layoutNodes[i] = child.layout;
        }
        if (runtime != null) {
            for (UiNode child : nodes) child.validateBindingsOwner(runtime);
        }

        childContainerLayout().add(layoutNodes);
        for (UiNode child : nodes) {
            child.parent = this;
            children.add(child);
            if (runtime != null) child.bind(runtime);
        }
        if (runtime != null) runtime.markLayoutDirty();
        return this;
    }

    /** Detaches a direct child and unsubscribes its active {@link State} bindings. */
    public UiNode remove(UiNode child) {
        Objects.requireNonNull(child, "child must not be null");
        ensureAcceptsChildren();
        if (runtime != null) runtime.checkUserMutation();
        if (child.parent != this) {
            throw new IllegalArgumentException("Node is not a direct child of this parent");
        }
        childContainerLayout().remove(child.layout);
        children.remove(child);
        child.parent = null;
        if (runtime != null) {
            child.unbind();
            runtime.markLayoutDirty();
        }
        return this;
    }

    public UiNode setChildren(UiNode... nodes) {
        Objects.requireNonNull(nodes, "nodes must not be null");
        return setChildren(Arrays.asList(nodes));
    }

    public UiNode setChildren(List<? extends UiNode> nodes) {
        Objects.requireNonNull(nodes, "nodes must not be null");
        ensureAcceptsChildren();
        return setChildrenInternal(nodes);
    }

    /** Internal child replacement for fixed label slots, preserving validation and lifecycle. */
    UiNode setChildrenInternal(List<? extends UiNode> nodes) {
        Objects.requireNonNull(nodes, "nodes must not be null");
        if (runtime != null) runtime.checkUserMutation();

        Set<UiNode> nextSet = new HashSet<>(nodes.size() * 2);
        Node[] layoutNodes = new Node[nodes.size()];
        for (int i = 0; i < nodes.size(); i++) {
            UiNode child = Objects.requireNonNull(nodes.get(i), "child must not be null");
            if (!nextSet.add(child)) throw new IllegalArgumentException("Duplicate child node in setChildren()");
            validateNewChild(child, true);
            layoutNodes[i] = child.layout;
        }
        if (runtime != null) {
            for (UiNode child : nodes) {
                if (child.runtime == null) child.validateBindingsOwner(runtime);
            }
        }

        List<UiNode> removed = new ArrayList<>();
        for (UiNode old : children) {
            if (!nextSet.contains(old)) {
                old.parent = null;
                removed.add(old);
            }
        }
        childContainerLayout().setChildren(layoutNodes);
        children.clear();
        for (UiNode child : nodes) {
            boolean newlyAttached = child.parent != this;
            child.parent = this;
            children.add(child);
            if (runtime != null && (newlyAttached || child.runtime == null)) {
                child.bind(runtime);
            }
        }
        for (UiNode old : removed) {
            if (old.runtime != null) old.unbind();
        }
        if (runtime != null) runtime.markLayoutDirty();
        return this;
    }

    public UiNode clearChildren() {
        return setChildren(List.of());
    }

    // ---- Internal lifecycle & hooks ----

    Node childContainerLayout() { return layout; }

    boolean canAcceptChildren() {
        return acceptsChildren && childContainerLayout().measure() == null;
    }

    private void ensureAcceptsChildren() {
        if (!canAcceptChildren()) {
            throw new IllegalStateException("This UiNode does not accept children");
        }
    }

    private void validateNewChild(UiNode child, boolean allowAlreadyOwnChild) {
        if (child == this) throw new IllegalArgumentException("A UiNode cannot be its own child");
        if (child.runtime != null && (child.runtime != runtime || child.parent != this)) {
            throw new IllegalArgumentException("UI node is already mounted");
        }
        if (child.parent != null && !(allowAlreadyOwnChild && child.parent == this)) {
            throw new IllegalArgumentException("UiNode already has a parent");
        }
        UiNode cur = this.parent;
        while (cur != null) {
            if (cur == child) throw new IllegalArgumentException("Cannot create a cycle in the UI tree");
            cur = cur.parent;
        }
    }

    void applyStyle(UiStyle next) {
        style = Objects.requireNonNull(next, "style must not be null");
        syncLayoutStyle();
        if (runtime != null) runtime.markLayoutDirty();
    }

    void syncLayoutStyle() {
        LayoutStyle effective = visible
            ? style.layoutStyle()
            : style.layoutStyle().toBuilder().display(Display.NONE).build();
        layout.style(effective);
    }

    void validateBindingsOwner(UiRuntime owner) {
        for (StateBinding<?> binding : bindings) {
            if (!binding.state.belongsTo(owner)) {
                throw new IllegalArgumentException("State must belong to this UiRuntime's UiScope");
            }
        }
        for (UiNode child : children) {
            child.validateBindingsOwner(owner);
        }
    }

    void bind(UiRuntime owner) {
        if (runtime != null) throw new IllegalArgumentException("A UiNode tree can only be mounted once");
        validateBindingsOwner(owner);
        runtime = owner;
        if (visuals != null) owner.addVisualNode(this);
        onMount(owner);
        for (StateBinding<?> binding : List.copyOf(bindings)) {
            if (bindings.contains(binding)) binding.attach();
        }
        for (UiNode child : List.copyOf(children)) {
            if (child.runtime == null) child.bind(owner);
        }
    }

    void unbind() {
        UiRuntime oldRuntime = runtime;
        if (oldRuntime == null) return;
        for (StateBinding<?> binding : bindings) binding.detach();
        for (UiNode child : children) {
            child.unbind();
        }
        onUnmount();
        if (visuals != null) visuals.reset();
        geometry = VisualGeometry.IDENTITY;
        localGeometry = VisualGeometry.IDENTITY;
        runtime = null;
        oldRuntime.nodeDetached(this);
    }

    void onMount(UiRuntime owner) { }
    void onUnmount() { }
    void onInvalidateTextMetrics() { }

    boolean isEffectivelyVisible() {
        return visible && layout.style().display() != Display.NONE;
    }

    boolean isInputEnabledInTree() {
        for (UiNode node = this; node != null; node = node.parent) {
            if (!node.inputEnabled) return false;
        }
        return true;
    }

    boolean isFocusableNode() { return false; }
    boolean isEnabled() { return true; }
    boolean isInteractiveHit() { return isFocusableNode(); }
    boolean interceptsPointer(double x, double y) { return false; }
    boolean isScrollable() { return false; }

    int childOriginOffsetX() { return 0; }
    int childOriginOffsetY() { return 0; }

    boolean forcesChildClip() { return style.clips(); }

    UiRect clipChildrenTo(UiRect inheritedClip) {
        LayoutStyle layoutStyle = layout.style();
        Overflow x = layoutStyle.overflowX();
        Overflow y = layoutStyle.overflowY();
        boolean forceClip = forcesChildClip();
        if (x == Overflow.VISIBLE && y == Overflow.VISIBLE) {
            return forceClip ? inheritedClip.intersect(bounds) : inheritedClip;
        }

        // A scrollable overflow value also clips the other axis. A clip/visible pair does not.
        boolean clipBoth = forceClip || x == Overflow.HIDDEN || x == Overflow.SCROLL
            || y == Overflow.HIDDEN || y == Overflow.SCROLL;
        boolean clipX = clipBoth || x == Overflow.CLIP;
        boolean clipY = clipBoth || y == Overflow.CLIP;
        Layout l = layout.layout();
        // Use floor to ensure clip edges are fully inside the content area.
        // This avoids 1px gaps when multiple adjacent nodes each round their borders.
        int clipLeft = clipX ? bounds.left() + (int)Math.floor(l.border().left()) : inheritedClip.left();
        int clipTop = clipY ? bounds.top() + (int)Math.floor(l.border().top()) : inheritedClip.top();
        int clipRight = clipX ? bounds.right() - (int)Math.floor(l.border().right()) : inheritedClip.right();
        int clipBottom = clipY ? bounds.bottom() - (int)Math.floor(l.border().bottom()) : inheritedClip.bottom();
        return inheritedClip.intersect(new UiRect(clipLeft, clipTop, clipRight, clipBottom));
    }

    void beforeChildBounds() { }
    void onAfterLayout() { }

    Integer backgroundColor(UiTheme theme, UiState state) { return style.background(); }

    Integer paintedBackground(PaintContext context) {
        return visuals == null ? backgroundColor(context.theme(), null) : visuals.displayed.backgroundColor();
    }

    void paintSelf(PaintContext context) {
        if (context.visibleBounds().isEmpty()) return;
        Integer bg = paintedBackground(context);
        if (bg != null) {
            context.canvas().fillRect(
                context.visibleBounds().left(),
                context.visibleBounds().top(),
                context.visibleBounds().right(),
                context.visibleBounds().bottom(),
                bg
            );
        }
        if (style.borderColor() != null) {
            drawBorder(context.canvas(), context.bounds(), context.visibleBounds(), layout.layout(), style.borderColor());
        }
    }

    void paintOverlay(PaintContext context) { }

    boolean onMouseDown(double x, double y, int button) { return false; }
    boolean onMouseUp(double x, double y, int button, boolean inside) { return false; }
    boolean onMouseMove(double x, double y) { return false; }
    boolean onMouseDrag(double x, double y, int button, double deltaX, double deltaY) { return false; }
    boolean onMouseScroll(double x, double y, double deltaX, double deltaY) { return false; }
    boolean onKeyDown(UiKey key, int modifiers) { return false; }
    boolean onCharTyped(int codePoint) { return false; }

    UiRect contentBounds() {
        Layout l = layout.layout();
        int left = Math.round(l.border().left() + l.padding().left());
        int right = Math.round(l.border().right() + l.padding().right());
        int top = Math.round(l.border().top() + l.padding().top());
        int bottom = Math.round(l.border().bottom() + l.padding().bottom());
        return new UiRect(bounds.left() + left, bounds.top() + top,
            bounds.right() - right, bounds.bottom() - bottom);
    }

    static void drawOutline(PaintCanvas canvas, UiRect rect, UiRect visible, int color) {
        if (rect.isEmpty()) return;
        fillClipped(canvas, visible, rect.left(), rect.top(), rect.right(), rect.top() + 1, color);
        fillClipped(canvas, visible, rect.left(), rect.bottom() - 1, rect.right(), rect.bottom(), color);
        fillClipped(canvas, visible, rect.left(), rect.top(), rect.left() + 1, rect.bottom(), color);
        fillClipped(canvas, visible, rect.right() - 1, rect.top(), rect.right(), rect.bottom(), color);
    }

    static void fillClipped(PaintCanvas canvas, UiRect clip, int left, int top, int right, int bottom, int color) {
        left = Math.max(left, clip.left());
        top = Math.max(top, clip.top());
        right = Math.min(right, clip.right());
        bottom = Math.min(bottom, clip.bottom());
        if (left < right && top < bottom) canvas.fillRect(left, top, right, bottom, color);
    }

    private static void drawBorder(PaintCanvas canvas, UiRect rect, UiRect visible, Layout layout, int color) {
        if (rect.isEmpty()) return;
        int top = Math.round(layout.border().top());
        int right = Math.round(layout.border().right());
        int bottom = Math.round(layout.border().bottom());
        int left = Math.round(layout.border().left());
        if (top > 0) fillClipped(canvas, visible, rect.left(), rect.top(), rect.right(), rect.top() + top, color);
        if (bottom > 0) fillClipped(canvas, visible, rect.left(), rect.bottom() - bottom, rect.right(), rect.bottom(), color);
        if (left > 0) fillClipped(canvas, visible, rect.left(), rect.top(), rect.left() + left, rect.bottom(), color);
        if (right > 0) fillClipped(canvas, visible, rect.right() - right, rect.top(), rect.right(), rect.bottom(), color);
    }

    private static final class StateBinding<T> {
        private final String slot;
        private final StateImpl<T> state;
        private final Consumer<T> consumer;
        private Runnable unsubscribe;

        StateBinding(String slot, StateImpl<T> state, Consumer<T> consumer) {
            this.slot = slot;
            this.state = state;
            this.consumer = consumer;
        }

        void attach() {
            if (unsubscribe != null) return;
            unsubscribe = state.observe(value -> {
                if (unsubscribe != null) consumer.accept(value);
            });
            consumer.accept(state.get());
        }

        void detach() {
            if (unsubscribe == null) return;
            unsubscribe.run();
            unsubscribe = null;
        }
    }
}
