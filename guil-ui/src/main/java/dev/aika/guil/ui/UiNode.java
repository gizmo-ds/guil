package dev.aika.guil.ui;

import dev.aika.guil.Display;
import dev.aika.guil.Layout;
import dev.aika.guil.LayoutStyle;
import dev.aika.guil.Node;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * A retained UI node backed by a persistent GUIL {@link Node}.
 * Supports read-only geometry access, dynamic child updates, reactive {@link State} bindings,
 * and extensible painting/input hooks for controls and custom host widgets.
 */
public class UiNode {
    final Node layout;
    final List<UiNode> children;
    private final boolean acceptsChildren;
    private final List<StateBinding<?>> bindings = new ArrayList<>();
    private final List<Runnable> activeSubscriptions = new ArrayList<>();

    UiNode parent;
    UiStyle style = UiStyle.DEFAULT;
    UiRuntime runtime;
    boolean visible = true;
    UiRect bounds = UiRect.EMPTY;
    UiRect visibleBounds = UiRect.EMPTY;

    UiNode(Node layout, List<UiNode> initialChildren) {
        this(layout, initialChildren, true);
    }

    UiNode(Node layout, List<UiNode> initialChildren, boolean acceptsChildren) {
        this.layout = Objects.requireNonNull(layout, "layout must not be null");
        this.acceptsChildren = acceptsChildren;
        this.children = new ArrayList<>(initialChildren.size());
        for (UiNode child : initialChildren) {
            Objects.requireNonNull(child, "child must not be null");
            if (child.parent != null) {
                throw new IllegalArgumentException("UiNode already has a parent");
            }
            child.parent = this;
            this.children.add(child);
        }
        this.style = UiStyle.fromLayout(layout.style());
    }

    static UiNode container(boolean row, UiNode... children) {
        Objects.requireNonNull(children, "children must not be null");
        List<UiNode> list = Arrays.asList(children);
        Node[] layoutChildren = new Node[children.length];
        for (int i = 0; i < children.length; i++) {
            layoutChildren[i] = Objects.requireNonNull(children[i], "child must not be null").layout;
        }
        return new UiNode(row ? Node.row(layoutChildren) : Node.column(layoutChildren), list, true);
    }

    // ---- Read-only inspection ----

    /** Returns this node's parent, or {@code null} if it is a root or detached. */
    public UiNode parent() { return parent; }

    /** Returns an unmodifiable snapshot of this node's direct children. */
    public List<UiNode> children() { return List.copyOf(children); }

    /** Returns this node's current UI style snapshot. */
    public UiStyle style() { return style; }

    /** Returns the last computed absolute bounds in viewport logical pixels. */
    public UiRect bounds() { return bounds; }

    /** Returns the last computed clipped visible bounds in viewport logical pixels. */
    public UiRect visibleBounds() { return visibleBounds; }

    /** Returns whether the backing layout node has a published layout snapshot. */
    public boolean hasLayout() { return layout.hasLayout(); }

    /** Returns the backing layout node's published {@link Layout} snapshot. */
    public Layout layoutSnapshot() { return layout.layout(); }

    /** Returns whether this node is currently visible. */
    public boolean visible() { return visible; }

    // ---- Style & visibility ----

    /** Applies a style edit to this node before the next paint/layout pass. */
    public UiNode style(Consumer<UiStyle.Builder> editor) {
        Objects.requireNonNull(editor, "editor must not be null");
        if (runtime != null) runtime.checkUserMutation();
        UiStyle.Builder builder = style.toBuilder();
        editor.accept(builder);
        applyStyle(builder.build());
        return this;
    }

    /** Enables clipping of descendants to this node's bounds. */
    public UiNode clip() {
        return style(UiStyle.Builder::clip);
    }

    /** Shows or hides this node without losing its configured {@link Display} mode. */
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

    /** Reactively binds this node's visibility to a {@link State}. */
    public UiNode visible(State<Boolean> state) {
        return bind(state, value -> visible(Boolean.TRUE.equals(value)));
    }

    /** Reactively updates this node's style whenever {@code state} changes. */
    public <T> UiNode bindStyle(State<T> state, BiConsumer<T, UiStyle.Builder> updater) {
        Objects.requireNonNull(updater, "updater must not be null");
        return bind(state, value -> style(b -> updater.accept(value, b)));
    }

    /** Reactively replaces this node's children whenever {@code state} changes. */
    public <T> UiNode bindChildren(State<T> state, Function<T, List<? extends UiNode>> builder) {
        Objects.requireNonNull(builder, "builder must not be null");
        ensureAcceptsChildren();
        return bind(state, value -> {
            List<? extends UiNode> next = Objects.requireNonNull(builder.apply(value), "children builder returned null");
            setChildren(next);
        });
    }

    /**
     * Registers a node-scoped reactive observer on {@code state}.
     * The observer is invoked upon mounting (or immediately if already mounted) and on every state change,
     * and automatically unsubscribed when this node is detached or its runtime closes.
     */
    public <T> UiNode bind(State<T> state, Consumer<T> onChange) {
        Objects.requireNonNull(state, "state must not be null");
        Objects.requireNonNull(onChange, "onChange must not be null");
        if (!(state instanceof StateImpl<T> impl)) {
            throw new IllegalArgumentException("State must be created by UiScope.useState()");
        }
        StateBinding<T> binding = new StateBinding<>(impl, onChange);
        if (runtime != null) {
            runtime.checkUserMutation();
            if (!impl.belongsTo(runtime)) {
                throw new IllegalArgumentException("State must belong to this UiRuntime's UiScope");
            }
            bindings.add(binding);
            activeSubscriptions.add(impl.observe(onChange));
            onChange.accept(impl.get());
        } else {
            bindings.add(binding);
        }
        return this;
    }

    // ---- Dynamic child mutation ----

    /** Appends one or more unattached child nodes to this container. */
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

    /** Removes a direct child from this container and detaches its reactive subscriptions. */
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

    /** Replaces this container's children with the given sequence. */
    public UiNode setChildren(UiNode... nodes) {
        Objects.requireNonNull(nodes, "nodes must not be null");
        return setChildren(Arrays.asList(nodes));
    }

    /** Replaces this container's children with the given list. */
    public UiNode setChildren(List<? extends UiNode> nodes) {
        Objects.requireNonNull(nodes, "nodes must not be null");
        ensureAcceptsChildren();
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

    /** Removes all direct children from this container. */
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
        onMount(owner);
        for (StateBinding<?> binding : List.copyOf(bindings)) {
            binding.attach(activeSubscriptions);
        }
        for (UiNode child : List.copyOf(children)) {
            if (child.runtime == null) child.bind(owner);
        }
    }

    void unbind() {
        UiRuntime oldRuntime = runtime;
        if (oldRuntime == null) return;
        for (Runnable unsubscribe : activeSubscriptions) {
            unsubscribe.run();
        }
        activeSubscriptions.clear();
        for (UiNode child : children) {
            child.unbind();
        }
        onUnmount();
        runtime = null;
        oldRuntime.nodeDetached(this);
    }

    void onMount(UiRuntime owner) { }
    void onUnmount() { }
    void onInvalidateTextMetrics() { }

    boolean isEffectivelyVisible() {
        return visible && layout.style().display() != Display.NONE;
    }

    boolean isFocusableNode() { return false; }
    boolean isEnabled() { return true; }
    boolean isInteractiveHit() { return isFocusableNode(); }
    boolean isScrollable() { return false; }

    int childOriginOffsetX() { return 0; }
    int childOriginOffsetY() { return 0; }
    boolean clipsChildren() { return style.clips(); }
    void beforeChildBounds() { }
    void onAfterLayout() { }

    void paintSelf(PaintContext context) {
        if (context.visibleBounds().isEmpty()) return;
        Integer bg = style.background();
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
            drawBorder(context.canvas(), context.bounds(), layout.layout(), style.borderColor());
        }
    }

    void paintOverlay(PaintContext context) { }

    boolean onMouseDown(double x, double y, int button) { return false; }
    boolean onMouseUp(double x, double y, int button, boolean inside) { return false; }
    boolean onMouseMove(double x, double y) { return false; }
    boolean onMouseDrag(double x, double y, int button, double deltaX, double deltaY) { return false; }
    boolean onMouseScroll(double x, double y, double deltaX, double deltaY) { return false; }
    boolean onKeyDown(UiKey key, boolean shift) { return false; }
    boolean onCharTyped(char codePoint) { return false; }

    static void drawOutline(PaintCanvas canvas, UiRect rect, int color) {
        if (rect.isEmpty()) return;
        canvas.fillRect(rect.left(), rect.top(), rect.right(), Math.min(rect.top() + 1, rect.bottom()), color);
        canvas.fillRect(rect.left(), Math.max(rect.bottom() - 1, rect.top()), rect.right(), rect.bottom(), color);
        canvas.fillRect(rect.left(), rect.top(), Math.min(rect.left() + 1, rect.right()), rect.bottom(), color);
        canvas.fillRect(Math.max(rect.right() - 1, rect.left()), rect.top(), rect.right(), rect.bottom(), color);
    }

    private static void drawBorder(PaintCanvas canvas, UiRect rect, Layout layout, int color) {
        if (rect.isEmpty()) return;
        int top = Math.round(layout.border().top());
        int right = Math.round(layout.border().right());
        int bottom = Math.round(layout.border().bottom());
        int left = Math.round(layout.border().left());
        if (top > 0) canvas.fillRect(rect.left(), rect.top(), rect.right(), Math.min(rect.top() + top, rect.bottom()), color);
        if (bottom > 0) canvas.fillRect(rect.left(), Math.max(rect.bottom() - bottom, rect.top()), rect.right(), rect.bottom(), color);
        if (left > 0) canvas.fillRect(rect.left(), rect.top(), Math.min(rect.left() + left, rect.right()), rect.bottom(), color);
        if (right > 0) canvas.fillRect(Math.max(rect.right() - right, rect.left()), rect.top(), rect.right(), rect.bottom(), color);
    }

    private record StateBinding<T>(StateImpl<T> state, Consumer<T> consumer) {
        void attach(List<Runnable> subscriptions) {
            subscriptions.add(state.observe(consumer));
            consumer.accept(state.get());
        }
    }
}
