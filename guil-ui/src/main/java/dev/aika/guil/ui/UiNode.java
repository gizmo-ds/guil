package dev.aika.guil.ui;

import dev.aika.guil.Direction;
import dev.aika.guil.Display;
import dev.aika.guil.Layout;
import dev.aika.guil.LayoutStyle;
import dev.aika.guil.Node;
import dev.aika.guil.Overflow;
import dev.aika.guil.Size;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;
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
    TooltipPainter tooltipPainter;
    long tooltipDelayNanos = 500_000_000L;
    Consumer<Boolean> hoverListener;
    private Map<Integer, Runnable> pointerClicks;
    private DragHandler dragHandler;
    private int dragButton;
    CursorShape cursor;
    CursorResolver cursorResolver;
    CursorShape dragCursor;
    private final boolean acceptsChildren;
    private final List<StateBinding<?>> bindings = new ArrayList<>();
    private boolean inputEnabled = true;
    private boolean panelBackground;

    UiNode parent;
    UiStyle style = UiStyle.DEFAULT;
    UiTheme themeOverride;
    UiRuntime runtime;
    private RuntimeScope elementScope;
    private boolean unbinding;
    boolean visible = true;
    boolean disabled;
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

    /** Effective inline direction, inherited from ancestors, then {@link UiHost#defaultDirection()} (LTR when detached). */
    public Direction direction() {
        UiNode node = this;
        while (true) {
            Direction direction = node.style.layoutStyle().direction();
            if (direction != Direction.INHERIT) return direction;
            if (node.parent == null) return runtime == null ? Direction.LTR : runtime.inheritedDirection(node);
            node = node.parent;
        }
    }

    public boolean isRtl() { return direction() == Direction.RTL; }

    /** Last computed unclipped layout bounds, before visual transforms. */
    public UiRect bounds() { return bounds; }

    /** Converts an untransformed layout X coordinate to host space using the last computed geometry. */
    public double hostX(double x) { return geometry.x + geometry.scale * x; }

    /** Converts an untransformed layout Y coordinate to host space using the last computed geometry. */
    public double hostY(double y) { return geometry.y + geometry.scale * y; }

    /** Converts host X to the layout coordinate received by pointer handlers, without subtracting the node origin. */
    public double localX(double hostX) { return geometry.localX(hostX); }

    /** Converts host Y to the layout coordinate received by pointer handlers, without subtracting the node origin. */
    public double localY(double hostY) { return geometry.localY(hostY); }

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

    /** Monotonic time from the bound host, or {@link System#nanoTime()} while detached. */
    public long nanoTime() { return runtime != null ? runtime.nanoTime() : System.nanoTime(); }

    // ---- Style & visibility ----

    /**
     * Sets the theme for this node and its descendants. A closer override takes precedence.
     * Pass {@code null} to inherit again. Explicit style values still apply.
     * Dropdown menus, GUIL hover tooltips and anchored overlays inherit their source node's theme.
     */
    public UiNode theme(UiTheme theme) {
        checkMutation();
        if (themeOverride == theme) return this;
        UiTheme previous = runtime == null ? null : runtime.themeFor(this);
        themeOverride = theme;
        if (runtime != null && !previous.metrics().equals(runtime.themeFor(this).metrics())) runtime.themeChanged();
        return this;
    }

    public UiNode style(Consumer<UiStyle.Builder> editor) {
        Objects.requireNonNull(editor, "editor must not be null");
        checkMutation();
        UiStyle.Builder builder = style.toBuilder();
        editor.accept(builder);
        applyStyle(builder.build());
        return this;
    }

    /** Replaces this node's style with an immutable style snapshot. */
    public UiNode style(UiStyle style) {
        checkMutation();
        applyStyle(Objects.requireNonNull(style, "style must not be null"));
        return this;
    }

    public UiNode clip() {
        checkMutation();
        applyStyle(style.toBuilder().clip().build());
        return this;
    }

    /** Shows freshly created content in a top-level tooltip after hovering. Pass null to clear it. */
    public UiNode tooltip(Supplier<UiNode> content) {
        checkMutation();
        tooltip = content;
        tooltipPainter = null;
        return this;
    }

    /** Paints a host tooltip after hovering. Pass null to clear it. */
    public UiNode hostTooltip(TooltipPainter painter) {
        checkMutation();
        tooltip = null;
        tooltipPainter = painter;
        return this;
    }

    /** Sets the hover delay in milliseconds. The default is 500. */
    public UiNode tooltipDelay(long milliseconds) {
        checkMutation();
        if (milliseconds < 0) throw new IllegalArgumentException("Tooltip delay must be non-negative");
        tooltipDelayNanos = TimeUnit.MILLISECONDS.toNanos(milliseconds);
        return this;
    }

    /** Overrides the hover cursor without adding a pointer action. Null restores the control default. */
    public UiNode cursor(CursorShape shape) {
        checkMutation();
        cursor = shape;
        return this;
    }

    /**
     * Resolves the hover cursor dynamically from untransformed layout coordinates inside this node
     * without adding a pointer action. Returning {@code null} falls back to {@link #cursor(CursorShape)},
     * the control default, or an ancestor's cursor. Pass {@code null} to clear it.
     */
    public UiNode cursorResolver(CursorResolver resolver) {
        checkMutation();
        cursorResolver = resolver;
        return this;
    }

    @FunctionalInterface
    public interface CursorResolver {
        /** Receives a layout coordinate inside this node (same space as {@link #bounds()}); return {@code null} to fall back. */
        CursorShape resolve(double x, double y);
    }

    /** Overrides the cursor during a captured drag, including outside this node. Null clears it. */
    public UiNode dragCursor(CursorShape shape) {
        checkMutation();
        dragCursor = shape;
        return this;
    }

    CursorShape defaultCursor(double x, double y) {
        return pointerClicks != null && pointerClicks.containsKey(0) ? CursorShape.POINTER : CursorShape.DEFAULT;
    }

    /** Handles a primary-button press and release inside this node. */
    public UiNode onClick(Runnable action) { return setPointerClick(0, action); }

    /** Handles a press and release for a host button ID. */
    public UiNode onClick(int button, Runnable action) {
        return button == 0 ? onClick(action) : setPointerClick(button, action);
    }

    /** Handles a secondary-button click (button ID 1). */
    public UiNode onRightClick(Runnable action) { return onClick(1, action); }

    private UiNode setPointerClick(int button, Runnable action) {
        checkMutation();
        Objects.requireNonNull(action, "action must not be null");
        if (pointerClicks == null) pointerClicks = new HashMap<>();
        pointerClicks.put(button, action);
        notifyAvailability();
        return this;
    }

    /** Reports enter and leave for the nearest hover listener under the pointer while the node is mounted. */
    public UiNode onHover(Consumer<Boolean> listener) {
        checkMutation();
        hoverListener = listener;
        return this;
    }

    /** Handles drag updates after a press for this button and suppresses clicking after a drag. Pass null to clear it. */
    public UiNode onDrag(int button, DragHandler handler) {
        checkMutation();
        dragButton = button;
        dragHandler = handler;
        notifyAvailability();
        return this;
    }

    @FunctionalInterface
    public interface DragHandler {
        /** Receives the pointer and deltas in the node's untransformed coordinate space. */
        void drag(double x, double y, double deltaX, double deltaY);

        /** The deepest hit in the receiving pointer layer, or null outside it. Coordinates are host-relative. */
        default void end(double hostX, double hostY, UiNode target) { }

        /** Called once when an active drag loses capture without a valid release. */
        default void cancel() { }

        /** Opt in to consuming Escape before focused controls and overlay dismissal. */
        default boolean cancelOnEscape() { return false; }
    }

    /** Toggles visibility ({@link Display#NONE} when hidden) without overwriting configured {@link Display}. */
    public UiNode visible(boolean visible) {
        checkMutation();
        if (this.visible == visible) return this;
        this.visible = visible;
        syncLayoutStyle();
        notifyAvailability();
        markDirty();
        return this;
    }

    public UiNode visible(ReadOnlyState<Boolean> state) {
        bindReplacing("visible", state, value -> visible(Boolean.TRUE.equals(value)));
        return this;
    }

    /**
     * Opts this node's background into the theme panel painter, for example a nine-slice frame
     * supplied through {@link UiTheme.Builder#panelPainter(CustomPainter)}.
     *
     * <p>Off by default. When enabled and the active theme provides a panel painter, that painter
     * replaces this node's style background and border painting, and the runtime clips it to the
     * node's visible bounds so the panel cannot bleed onto siblings. When the theme has no panel
     * painter, or this flag is off, the node keeps painting its style background and border.
     *
     * <p>Intended for surfaces that own a rectangular area, such as {@code Ui.column(...)},
     * {@code Ui.row(...)} or scroll views. Controls that override {@code paintSelf} without calling
     * {@code super} (for example {@code Ui.button(...)}) keep their own painting and ignore this flag.
     */
    public UiNode panelBackground(boolean enabled) {
        checkMutation();
        panelBackground = enabled;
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
        checkMutation();
        if (inputEnabled == enabled) return this;
        inputEnabled = enabled;
        notifyAvailability();
        return this;
    }

    /** Binds this subtree's input setting to a Boolean state. */
    public UiNode inputEnabled(ReadOnlyState<Boolean> state) {
        bindReplacing("inputEnabled", state, value -> inputEnabled(Boolean.TRUE.equals(value)));
        return this;
    }

    public <T> UiNode bindStyle(ReadOnlyState<T> state, BiConsumer<T, UiStyle.Builder> updater) {
        Objects.requireNonNull(updater, "updater must not be null");
        return bind(state, value -> {
            checkMutation();
            UiStyle.Builder b = style.toBuilder();
            updater.accept(value, b);
            applyStyle(b.build());
        });
    }

    /** Sets the node's base paint-only properties. Scaling uses {@link #transformOrigin(double, double)}. */
    public UiNode visual(Consumer<Visual.Builder> editor) {
        visuals().base = describeVisual(editor);
        return this;
    }

    /**
     * Sets the visual scale origin as fractions of the unclipped layout box, measured
     * from its top left. The default is the center {@code (0.5, 0.5)}. Use
     * {@code (0.5, 1)} to keep the bottom center fixed while scaling, before translation.
     * Changes apply without interpolation or relayout, even during a transition.
     *
     * @throws IllegalArgumentException if either coordinate is non-finite or outside [0, 1]
     */
    public UiNode transformOrigin(double x, double y) {
        checkMutation();
        if (!(x >= 0 && x <= 1 && y >= 0 && y <= 1)) {
            throw new IllegalArgumentException("Transform origin must be in [0, 1]: " + x + ", " + y);
        }
        if (visuals == null && x == 0.5 && y == 0.5) return this;
        NodeVisuals state = visuals == null ? visuals() : visuals;
        if (state.originX == x && state.originY == y) return this;
        state.originX = x;
        state.originY = y;
        if (runtime != null) runtime.markBoundsDirty();
        return this;
    }

    /** Sets a paint-only override for an interaction state. */
    public UiNode visualWhen(UiState state, Consumer<Visual.Builder> editor) {
        Objects.requireNonNull(state, "state must not be null");
        visuals().putState(state, describeVisual(editor));
        return this;
    }

    /** Binds a paint-only contribution. Translation adds, and scale and opacity multiply. */
    public <T> UiNode bindVisual(ReadOnlyState<T> state, BiConsumer<T, Visual.Builder> updater) {
        Objects.requireNonNull(updater, "updater must not be null");
        bindReplacing("visual", state, value -> {
            Visual.Builder b = Visual.builder();
            updater.accept(value, b);
            visuals().bound = b.build();
        });
        return this;
    }

    /** Sets how paint-only property changes interpolate. */
    public UiNode transition(Transition transition) {
        Objects.requireNonNull(transition, "transition must not be null");
        visuals().transition = transition;
        return this;
    }

    NodeVisuals visuals() {
        checkMutation();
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
        return bind(state, value -> replaceChildren(Objects.requireNonNull(builder.apply(value), "children builder returned null")));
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

    // ---- Shared control helpers ----

    final void checkMutation() { if (runtime != null) runtime.checkUserMutation(); }
    final void markDirty() { if (runtime != null) runtime.markLayoutDirty(); }
    final void notifyAvailability() { if (runtime != null) runtime.nodeAvailabilityChanged(this); }

    final void setDisabled(boolean disabled) {
        checkMutation();
        if (this.disabled == disabled) return;
        this.disabled = disabled;
        if (disabled) onDisabled();
        notifyAvailability();
    }

    final void bindDisabled(ReadOnlyState<Boolean> state) {
        bindReplacing("disabled", state, value -> setDisabled(Boolean.TRUE.equals(value)));
    }

    void onDisabled() { }

    static Size validateSize(Size size, String name) {
        if (size == null) throw new NullPointerException(name + " returned null");
        if (!Float.isFinite(size.width()) || size.width() < 0f || !Float.isFinite(size.height()) || size.height() < 0f) {
            throw new IllegalArgumentException(name + " must return a finite non-negative size");
        }
        return size;
    }

    /**
     * Opens a modal popup at an absolute host position, clamped to the viewport after layout.
     * A primary click outside or unhandled Escape closes it and disposes the content scope.
     * The caller owns the overlay even if this node is detached.
     */
    public UiOverlay showPopup(double hostX, double hostY, Element content) {
        Objects.requireNonNull(content, "content must not be null");
        UiRuntime owner = runtime;
        if (owner == null || unbinding) throw new IllegalStateException("Popup source must be mounted");
        if (!Double.isFinite(hostX) || !Double.isFinite(hostY)) {
            throw new IllegalArgumentException("Popup coordinates must be finite");
        }
        UiRect viewport = owner.viewport();
        UiOverlay popup = owner.showModal(Ui.column(), (int) Math.floor(hostX - viewport.left()),
            (int) Math.floor(hostY - viewport.top()));
        try {
            popup.clampToViewport = true;
            popup.dismissOnBackdropClick(true);
            popup.root().mount(content);
            return popup;
        } catch (RuntimeException | Error failure) {
            UiRuntime.cleanup(failure, popup::close);
            throw failure;
        }
    }

    // ---- Dynamic child mutation ----

    /**
     * Mounts {@code element} in a fresh scope and appends its root as a direct child.
     * Detaching the subtree or closing the runtime disposes the scope. If construction
     * or initial binding fails, the candidate is removed and its scope is disposed.
     * Other changes made by user callbacks are retained.
     *
     * @return the node returned by {@link Element#mount(UiScope)}
     * @throws IllegalStateException if this node is not a mounted container, mutation
     *         is forbidden, or the subtree is detached during mounting
     */
    public UiNode mount(Element element) {
        Objects.requireNonNull(element, "element must not be null");
        UiRuntime owner = runtime;
        if (owner == null || unbinding) throw new IllegalStateException("Parent must be mounted");
        owner.checkOverlayMutation();
        ensureAcceptsChildren();
        UiNode child = mountChild(owner, element);
        if (child == null) throw new IllegalStateException("Parent was detached during mount");
        return child;
    }

    private UiNode mountChild(UiRuntime owner, Element element) {
        RuntimeScope scope = owner.childScope();
        UiNode child = null;
        try {
            child = scope.mount(element);
            if (runtime != owner) {
                scope.dispose();
                return null;
            }
            child.elementScope = scope;
            add(child);
            if (child.elementScope != scope) throw new IllegalStateException("Child was detached during mount");
            return child;
        } catch (RuntimeException | Error failure) {
            // A binding may have removed the child and mounted it again in a new scope.
            if (child != null && (child.elementScope == scope || child.runtime == null)) {
                UiNode candidate = child;
                if (candidate.parent == this) UiRuntime.cleanup(failure, () -> remove(candidate));
                if (candidate.elementScope == scope) candidate.elementScope = null;
            }
            UiRuntime.cleanup(failure, scope::dispose);
            throw failure;
        }
    }

    void switchElement(Supplier<Element> select) {
        UiRuntime owner = runtime;
        owner.batch(() -> {
            Element element = select.get();
            if (runtime != owner) return;
            List<UiNode> previous = children();
            if (element != null && mountChild(owner, element) == null) return;
            Throwable failure = null;
            for (UiNode child : previous) {
                if (child.parent == this) failure = UiRuntime.cleanup(failure, () -> remove(child));
            }
            UiRuntime.rethrow(failure);
        });
    }

    public UiNode add(UiNode... nodes) {
        Objects.requireNonNull(nodes, "nodes must not be null");
        if (nodes.length == 0) return this;
        ensureAcceptsChildren();
        checkMutation();

        Node[] layoutNodes = validateChildList(Arrays.asList(nodes), false, null);
        childContainerLayout().add(layoutNodes);
        for (UiNode child : nodes) {
            child.parent = this;
            children.add(child);
            if (runtime != null) child.bind(runtime);
        }
        markDirty();
        return this;
    }

    /** Detaches a direct child and unsubscribes its active {@link State} bindings. */
    public UiNode remove(UiNode child) {
        Objects.requireNonNull(child, "child must not be null");
        ensureAcceptsChildren();
        checkMutation();
        if (child.parent != this) throw new IllegalArgumentException("Node is not a direct child of this parent");
        childContainerLayout().remove(child.layout);
        children.remove(child);
        child.parent = null;
        markDirty();
        if (runtime != null) child.unbind();
        return this;
    }

    public UiNode replaceChildren(UiNode... nodes) {
        return replaceChildren(Arrays.asList(Objects.requireNonNull(nodes, "nodes must not be null")));
    }

    public UiNode replaceChildren(List<? extends UiNode> nodes) {
        Objects.requireNonNull(nodes, "nodes must not be null");
        ensureAcceptsChildren();
        return replaceChildrenInternal(nodes);
    }

    UiNode replaceChildrenInternal(List<? extends UiNode> nodes) {
        Objects.requireNonNull(nodes, "nodes must not be null");
        checkMutation();

        Set<UiNode> nextSet = new HashSet<>(nodes.size() * 2);
        Node[] layoutNodes = validateChildList(nodes, true, nextSet);
        List<UiNode> removed = new ArrayList<>();
        for (UiNode old : children) {
            if (!nextSet.contains(old)) { old.parent = null; removed.add(old); }
        }
        childContainerLayout().setChildren(layoutNodes);
        children.clear();
        for (UiNode child : nodes) {
            boolean newlyAttached = child.parent != this;
            child.parent = this;
            children.add(child);
            if (runtime != null && (newlyAttached || child.runtime == null)) child.bind(runtime);
        }
        markDirty();
        Throwable failure = null;
        for (UiNode old : removed) failure = UiRuntime.cleanup(failure, old::unbind);
        UiRuntime.rethrow(failure);
        return this;
    }

    private Node[] validateChildList(List<? extends UiNode> nodes, boolean allowOwn, Set<UiNode> outSeen) {
        Set<UiNode> seen = outSeen != null ? outSeen : new HashSet<>(nodes.size() * 2);
        Node[] layoutNodes = new Node[nodes.size()];
        for (int i = 0; i < nodes.size(); i++) {
            UiNode child = Objects.requireNonNull(nodes.get(i), "child must not be null");
            if (!seen.add(child)) {
                throw new IllegalArgumentException(allowOwn ? "Duplicate child node in replaceChildren()" : "Duplicate child node in add()");
            }
            if (child == this) throw new IllegalArgumentException("A UiNode cannot be its own child");
            if (child.runtime != null && (child.runtime != runtime || child.parent != this)) {
                throw new IllegalArgumentException("UI node is already mounted");
            }
            if (child.parent != null && !(allowOwn && child.parent == this)) {
                throw new IllegalArgumentException("UiNode already has a parent");
            }
            for (UiNode cur = this.parent; cur != null; cur = cur.parent) {
                if (cur == child) throw new IllegalArgumentException("Cannot create a cycle in the UI tree");
            }
            layoutNodes[i] = child.layout;
        }
        if (runtime != null) {
            for (UiNode child : nodes) {
                if (!allowOwn || child.runtime == null) child.validateBindingsOwner(runtime);
            }
        }
        return layoutNodes;
    }

    public UiNode clearChildren() { return replaceChildren(List.of()); }

    // ---- Internal lifecycle & hooks ----

    Node childContainerLayout() { return layout; }

    boolean canAcceptChildren() { return acceptsChildren && childContainerLayout().measure() == null; }

    private void ensureAcceptsChildren() {
        if (!canAcceptChildren()) throw new IllegalStateException("This UiNode does not accept children");
    }

    void applyStyle(UiStyle next) {
        style = Objects.requireNonNull(next, "style must not be null");
        syncLayoutStyle();
        markDirty();
    }

    void syncLayoutStyle() {
        layout.style(visible ? style.layoutStyle() : style.layoutStyle().toBuilder().display(Display.NONE).build());
    }

    void validateBindingsOwner(UiRuntime owner) {
        for (StateBinding<?> binding : bindings) {
            if (!binding.state.belongsTo(owner)) {
                throw new IllegalArgumentException("State must belong to this UiRuntime's UiScope");
            }
        }
        for (UiNode child : children) child.validateBindingsOwner(owner);
    }

    void bind(UiRuntime owner) {
        if (runtime != null) throw new IllegalArgumentException("A UiNode tree can only be mounted once");
        validateBindingsOwner(owner);
        runtime = owner;
        if (visuals != null) owner.addVisualNode(this);
        onMount(owner);
        for (StateBinding<?> binding : List.copyOf(bindings)) {
            if (runtime != owner) return;
            if (bindings.contains(binding)) binding.attach();
        }
        for (UiNode child : List.copyOf(children)) {
            if (runtime != owner) return;
            if (child.parent == this && child.runtime == null) child.bind(owner);
        }
    }

    void unbind() {
        UiRuntime oldRuntime = runtime;
        if (oldRuntime == null) return;
        oldRuntime.unbind(this);
    }

    void unbindTree() {
        if (runtime == null) return;
        unbinding = true;
        for (StateBinding<?> binding : bindings) binding.detach();
        Throwable failure = null;
        for (UiNode child : List.copyOf(children)) failure = UiRuntime.cleanup(failure, child::unbindTree);
        failure = UiRuntime.cleanup(failure, this::onUnmount);
        if (visuals != null) visuals.reset();
        geometry = VisualGeometry.IDENTITY;
        localGeometry = VisualGeometry.IDENTITY;
        failure = UiRuntime.cleanup(failure, () -> runtime.nodeDetached(this));
        runtime = null;
        unbinding = false;
        RuntimeScope scope = elementScope;
        elementScope = null;
        if (scope != null) failure = UiRuntime.cleanup(failure, scope::dispose);
        UiRuntime.rethrow(failure);
    }

    void onMount(UiRuntime owner) { }
    /** Registered controls update internal layout styles only when effective metrics change. */
    void applyMetrics(UiMetrics metrics) { }
    void onUnmount() { }
    void onInvalidateTextMetrics() { }
    void onGeometryReady() { }

    boolean isEffectivelyVisible() { return visible && layout.style().display() != Display.NONE; }

    boolean isInputEnabledInTree() {
        for (UiNode node = this; node != null; node = node.parent) {
            if (!node.inputEnabled) return false;
        }
        return true;
    }
    boolean isFocusableNode() { return false; }
    boolean isEnabled() { return !disabled; }
    boolean isInteractiveHit() { return isFocusableNode(); }
    final boolean hasPointerAction() {
        return dragHandler != null || pointerClicks != null;
    }

    final boolean acceptsPointerButton(int button) {
        return (dragHandler != null && dragButton == button) || (pointerClicks != null && pointerClicks.containsKey(button));
    }

    final void pointerClick(int button) {
        Runnable action = pointerClicks == null ? null : pointerClicks.get(button);
        if (action != null) action.run();
    }

    final DragHandler dragHandler(int button) {
        return dragButton == button ? dragHandler : null;
    }

    boolean interceptsPointer(double x, double y) { return false; }
    boolean isScrollable() { return false; }
    int childOriginOffsetX() { return 0; }
    int childOriginOffsetY() { return 0; }
    boolean forcesChildClip() { return style.clips(); }

    UiRect clipChildrenTo(UiRect inheritedClip) {
        LayoutStyle ls = layout.style();
        Overflow x = ls.overflowX(), y = ls.overflowY();
        boolean forceClip = forcesChildClip();
        if (x == Overflow.VISIBLE && y == Overflow.VISIBLE) {
            return forceClip ? inheritedClip.intersect(bounds) : inheritedClip;
        }
        boolean clipBoth = forceClip || x == Overflow.HIDDEN || x == Overflow.SCROLL || y == Overflow.HIDDEN || y == Overflow.SCROLL;
        boolean clipX = clipBoth || x == Overflow.CLIP;
        boolean clipY = clipBoth || y == Overflow.CLIP;
        Layout l = layout.layout();
        return inheritedClip.intersect(new UiRect(
            clipX ? bounds.left() + (int) Math.floor(l.border().left()) : inheritedClip.left(),
            clipY ? bounds.top() + (int) Math.floor(l.border().top()) : inheritedClip.top(),
            clipX ? bounds.right() - (int) Math.floor(l.border().right()) : inheritedClip.right(),
            clipY ? bounds.bottom() - (int) Math.floor(l.border().bottom()) : inheritedClip.bottom()
        ));
    }

    void beforeChildBounds() { }
    void onAfterLayout() { }

    Integer backgroundColor(UiTheme theme, UiState state) { return style.backgroundColor(); }

    Integer textColor(UiTheme theme) { return style.textColor(); }

    int defaultTextColor(UiTheme theme) { return theme.textColor(); }

    Integer paintedBackground(PaintContext context) {
        return visuals == null ? backgroundColor(context.theme(), null) : visuals.displayed.backgroundColor();
    }

    void paintSelf(PaintContext context) {
        UiRect visible = context.visibleBounds();
        if (visible.isEmpty()) return;
        if (panelBackground) {
            CustomPainter panel = context.theme().panelPainter();
            if (panel != null) {
                PaintCanvas canvas = context.canvas();
                canvas.pushClip(visible.left(), visible.top(), visible.right(), visible.bottom());
                try {
                    panel.paint(context);
                } finally {
                    canvas.popClip();
                }
                return;
            }
        }
        Integer bg = paintedBackground(context);
        if (bg != null) context.canvas().fillRect(visible.left(), visible.top(), visible.right(), visible.bottom(), bg);
        if (style.borderColor() != null) {
            Layout l = layout.layout();
            drawBorderEdges(context.canvas(), context.bounds(), visible,
                Math.round(l.border().top()), Math.round(l.border().right()),
                Math.round(l.border().bottom()), Math.round(l.border().left()), style.borderColor());
        }
    }

    void paintOverlay(PaintContext context) { }

    final void paintFocusOutline(PaintContext context) {
        if (context.focused() && !context.disabled()) {
            int color = style.focusOutlineColor() != null ? style.focusOutlineColor() : context.theme().focusOutlineColor();
            drawOutline(context.canvas(), context.bounds(), context.visibleBounds(), color);
        }
    }

    boolean onMouseDown(double x, double y, int button) { return false; }
    boolean onMouseUp(double x, double y, int button, boolean inside) { return false; }
    boolean onMouseMove(double x, double y) { return false; }
    boolean onMouseDrag(double x, double y, int button, double deltaX, double deltaY) { return false; }
    boolean onMouseScroll(double x, double y, double deltaX, double deltaY) { return false; }
    boolean onKeyDown(UiKey key, int modifiers) { return false; }
    boolean capturesTextInput() { return false; }
    boolean onCharTyped(int codePoint) { return false; }

    UiRect contentBounds() {
        Layout l = layout.layout();
        return new UiRect(
            bounds.left() + Math.round(l.border().left() + l.padding().left()),
            bounds.top() + Math.round(l.border().top() + l.padding().top()),
            bounds.right() - Math.round(l.border().right() + l.padding().right()),
            bounds.bottom() - Math.round(l.border().bottom() + l.padding().bottom())
        );
    }

    static void drawOutline(PaintCanvas canvas, UiRect rect, UiRect visible, int color) {
        drawBorderEdges(canvas, rect, visible, 1, 1, 1, 1, color);
    }

    static void fillClipped(PaintCanvas canvas, UiRect clip, int left, int top, int right, int bottom, int color) {
        left = Math.max(left, clip.left());
        top = Math.max(top, clip.top());
        right = Math.min(right, clip.right());
        bottom = Math.min(bottom, clip.bottom());
        if (left < right && top < bottom) canvas.fillRect(left, top, right, bottom, color);
    }

    private static void drawBorderEdges(PaintCanvas canvas, UiRect rect, UiRect visible, int t, int r, int b, int l, int color) {
        if (rect.isEmpty()) return;
        if (t > 0) fillClipped(canvas, visible, rect.left(), rect.top(), rect.right(), rect.top() + t, color);
        if (b > 0) fillClipped(canvas, visible, rect.left(), rect.bottom() - b, rect.right(), rect.bottom(), color);
        if (l > 0) fillClipped(canvas, visible, rect.left(), rect.top(), rect.left() + l, rect.bottom(), color);
        if (r > 0) fillClipped(canvas, visible, rect.right() - r, rect.top(), rect.right(), rect.bottom(), color);
    }

    private static final class StateBinding<T> implements Consumer<T> {
        private final String slot;
        private final StateImpl<T> state;
        private final Consumer<T> consumer;
        private boolean attached;

        StateBinding(String slot, StateImpl<T> state, Consumer<T> consumer) {
            this.slot = slot;
            this.state = state;
            this.consumer = consumer;
        }

        @Override
        public void accept(T value) {
            if (attached) consumer.accept(value);
        }

        void attach() {
            if (attached) return;
            attached = true;
            state.addObserver(this);
            consumer.accept(state.get());
        }

        void detach() {
            if (!attached) return;
            attached = false;
            state.removeObserver(this);
        }
    }
}
