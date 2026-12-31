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
    CustomPainter surfacePainter;
    CustomPainter overlayPainter;
    private Map<String, CustomPainter> partPainters;
    private StylePart realPart;

    UiNode parent;
    UiStyle style = UiStyle.DEFAULT;
    UiStyle componentDefaults;
    GcssData gcss;
    private String styleType;
    private int interactionStates;
    String partName;
    UiNode partOwner;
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

    /** Read-only selector identity for an inline run; never inserted into the layout tree. */
    UiNode(UiNode owner, String inlineType) {
        layout = owner.layout;
        acceptsChildren = false;
        children = List.of();
        parent = owner;
        styleType = inlineType;
        runtime = owner.runtime;
    }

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
        this.style = UiStyle.fromNode(layout);
    }

    static UiNode container(boolean row, UiNode... children) {
        Node[] layoutChildren = validateDetachedChildren(children);
        return new UiNode(row ? Node.row(layoutChildren) : Node.column(layoutChildren), Arrays.asList(children), true)
            .styleType(row ? "row" : "column");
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

    /** Snapshot of resolved author values, before animation sampling and painter fallbacks. */
    public ComputedStyle computedStyle() {
        if (gcss == null || gcss.base == null) return new ComputedStyle(this, null);
        if (gcss.computed == null) gcss.computed = new ComputedStyle(this, null);
        return gcss.computed;
    }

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

    /** The owning runtime's motion preference, or {@link MotionPreference#FULL} while detached. */
    public MotionPreference motionPreference() {
        return runtime == null ? MotionPreference.FULL : runtime.motionPreference();
    }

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

    /**
     * Last computed ancestor-clipped visible bounds in viewport logical pixels, after visual transforms.
     * Do not compare them directly with {@link #bounds()} or {@link PaintContext#bounds()}, which use
     * untransformed layout coordinates. Convert with {@link #localX} and {@link #localY} first.
     */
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
        if (runtime != null && previous.layoutDiffers(runtime.themeFor(this))) runtime.themeChanged();
        return this;
    }

    final GcssData gcssData() {
        if (gcss == null) gcss = new GcssData();
        return gcss;
    }

    final String gcssType() {
        if (styleType != null) return styleType;
        if (this instanceof Button) return "button";
        if (this instanceof TextField) return "input";
        if (this instanceof TextArea) return "textarea";
        if (this instanceof TextNode || this instanceof HostTextNode) return "text";
        if (this instanceof Checkbox) return "checkbox";
        if (this instanceof Switch) return "switch";
        if (this instanceof Slider) return "slider";
        if (this instanceof ScrollView) return "scroll";
        if (this instanceof ProgressBar) return "progress";
        if (this instanceof NumberField) return "number";
        if (this instanceof Dropdown) return "dropdown";
        if (this instanceof CycleButton) return "cycle-button";
        if (this instanceof Tabs) return "tabs";
        if (this instanceof Collapsible) return "collapsible";
        if (this instanceof CustomNode) return "custom";
        return "node";
    }

    final String gcssId() { return gcss == null ? null : gcss.id; }
    final Set<String> gcssClasses() { return gcss == null ? Set.of() : gcss.classes; }
    final int gcssStates() {
        int states = interactionStates | (isEnabled() && isInputEnabledInTree() ? GcssData.ENABLED : GcssData.DISABLED);
        if (this instanceof TextEditor<?> editor && editor.placeholderShown()) states |= GcssData.PLACEHOLDER_SHOWN;
        if ((states & GcssData.DISABLED) != 0) states &= ~(GcssData.READ_WRITE | GcssData.VALID | GcssData.INVALID);
        if ((states & GcssData.READ_WRITE) == 0) states |= GcssData.READ_ONLY;
        return states;
    }

    final void gcssState(int bit, boolean on) {
        int previous = interactionStates;
        interactionStates = on ? previous | bit : previous & ~bit;
        if (previous != interactionStates) {
            if ((bit & GcssData.READ_WRITE) != 0) bit |= GcssData.READ_ONLY;
            GcssStyleResolver.stateChanged(this, bit);
        }
    }

    final void refreshGcss() { if (runtime != null) GcssStyleResolver.refresh(this); }
    final UiStyle baseStyle() { return gcss == null || gcss.base == null ? style : gcss.base; }

    static void requireIdentifier(String name) {
        if (name == null || !GcssSelector.isIdentifier(name)) throw new IllegalArgumentException("Invalid GCSS identifier: " + name);
    }

    /** Associates metadata with this node for attribute selectors. Null removes the attribute. */
    public UiNode attribute(String name, String value) {
        checkMutation();
        requireIdentifier(name);
        if (name.equals("id")) return id(value);
        if (name.equals("class")) {
            String[] tokens = value == null || value.isBlank() ? new String[0] : value.strip().split("\\s+");
            for (String token : tokens) requireIdentifier(token);
            gcssData().classes = new HashSet<>(Arrays.asList(tokens));
        } else {
            if (Objects.equals(attribute(name), value)) return this;
            GcssData data = gcssData();
            if (data.attributes.isEmpty()) data.attributes = new HashMap<>();
            if (value == null) data.attributes.remove(name);
            else data.attributes.put(name, value);
        }
        GcssStyleResolver.identityChanged(this);
        return this;
    }

    public String attribute(String name) {
        if (name.equals("id")) return gcssId();
        if (name.equals("class")) return gcssClasses().isEmpty() ? null : String.join(" ", gcssClasses());
        return gcss == null ? null : gcss.attributes.get(name);
    }

    /** Exposes this real node as the owner's {@code ::part(name)} without changing its layout parent. */
    public UiNode partOf(UiNode owner, String name) {
        checkMutation();
        requireIdentifier(name);
        Objects.requireNonNull(owner);
        for (UiNode p = owner; p != null; p = p.partOwner != null ? p.partOwner : p.parent) {
            if (p == this) throw new IllegalArgumentException("Circular part owner");
        }
        if (runtime != null) GcssStyleResolver.unlink(this);
        partOwner = owner;
        partName = name;
        realPart = null;
        owner.declareChildPart(name);
        if (runtime != null) {
            GcssStyleResolver.link(this);
            refreshGcss();
        }
        return this;
    }

    /** Registers virtual parts painted by this node. Repeated names do not create additional instances. */
    public UiNode registerParts(String... names) {
        checkMutation();
        for (String name : names) requireIdentifier(name);
        GcssData data = gcssData();
        if (data.parts.isEmpty()) data.parts = new HashSet<>();
        for (String name : names) data.parts.add(name);
        refreshGcss();
        return this;
    }

    /** Registers a distinct virtual part. Keep the returned handle for repeated names. */
    public StylePart createPart(String name) {
        checkMutation();
        requireIdentifier(name);
        GcssData data = gcssData();
        String key = data.parts.contains(name) ? name + ":" + data.parts.size() : name;
        if (data.parts.isEmpty()) data.parts = new HashSet<>();
        data.parts.add(key);
        if (data.handles.isEmpty()) data.handles = new java.util.HashMap<>();
        StylePart handle = new StylePart(this, name, key);
        data.handles.put(key, handle);
        refreshGcss();
        return handle;
    }

    /** Returns the first registered virtual part with this name. Throws if the name is unknown. */
    public StylePart partHandle(String name) {
        if (gcss == null || !gcss.parts.contains(name)) throw new IllegalArgumentException("Unknown part: " + name);
        if (gcss.handles.isEmpty()) gcss.handles = new java.util.HashMap<>();
        StylePart part = gcss.handles.get(name);
        if (part == null) {
            part = new StylePart(this, name, name);
            gcss.handles.put(name, part);
            part.variables = GcssStyleResolver.variables(gcss.variables, gcss.partRules.getOrDefault(name, Map.of()));
        }
        return part;
    }

    boolean activatesPart(StylePart part) { return part.hovered(); }
    void preparePartHosts() { }
    void updatePartPointer(boolean inside, double x, double y) {
        if (gcss == null || gcss.handles.isEmpty()) return;
        for (StylePart part : gcss.handles.values()) part.pointer(inside, x, y);
    }

    /** Reads a virtual part's style without creating a handle. Unknown or unstyled parts return {@link UiStyle#DEFAULT}. */
    public UiStyle partStyle(String name) {
        return gcss == null ? UiStyle.DEFAULT : gcss.partStyles.getOrDefault(name, UiStyle.DEFAULT);
    }

    final GcssEffects.Frames keyframes(String name) {
        for (GcssData.Scope scope = gcss == null ? null : gcss.scope; scope != null; scope = scope.outer) {
            GcssEffects.Frames frames = scope.sheet.keyframes(name, this);
            if (frames != null) return frames;
        }
        return null;
    }

    final void refreshViewportGcss() {
        if (gcss != null && gcss.usesViewport()) refreshGcss();
        else for (UiNode child : children) child.refreshViewportGcss();
    }

    final void refreshDirectionGcss() {
        if (gcss != null && gcss.base != null) {
            if (gcss.rtl != isRtl()) refreshGcss();
            return;
        }
        for (UiNode child : children) child.refreshDirectionGcss();
    }

    private void updateViewportDependency(boolean previous) {
        if (runtime != null && previous != gcss.usesViewport()) runtime.viewportGcssNodes += previous ? -1 : 1;
    }

    /** Returns the effective GCSS type, defaulting to the built-in type. */
    public String styleType() { return gcssType(); }

    /** Overrides the built-in GCSS type; null restores the built-in type. */
    public UiNode styleType(String type) {
        checkMutation();
        if (!Objects.equals(styleType, type)) {
            if (type != null) requireIdentifier(type);
            styleType = type;
            if (runtime != null && (this instanceof Dropdown || this instanceof CycleButton)) markDirty();
            if (parent != null && parent.gcss != null) parent.gcss.childIndex = null;
            GcssStyleResolver.identityChanged(this);
        }
        return this;
    }

    /** Returns the GCSS ID, or null if unset. */
    public String id() { return gcssId(); }

    /** Sets the GCSS ID; null clears it. */
    public UiNode id(String id) {
        checkMutation();
        if (!Objects.equals(gcssId(), id)) {
            if (id != null) requireIdentifier(id);
            gcssData().id = id;
            GcssStyleResolver.identityChanged(this);
        }
        return this;
    }

    /** Returns whether this node has the named GCSS class. */
    public boolean hasClass(String name) { return name != null && gcssClasses().contains(name); }

    /** Returns an immutable snapshot of this node's GCSS classes. */
    public Set<String> classes() { return Set.copyOf(gcssClasses()); }

    public UiNode addClass(String... names) {
        checkMutation();
        if (names.length == 0) return this;
        for (String name : names) requireIdentifier(name);
        GcssData data = gcssData();
        if (data.classes.isEmpty()) data.classes = new HashSet<>();
        boolean changed = false;
        for (String name : names) changed |= data.classes.add(name);
        if (changed) GcssStyleResolver.identityChanged(this);
        return this;
    }

    public UiNode removeClass(String name) {
        checkMutation();
        if (!gcssClasses().isEmpty() && gcss.classes.remove(name)) GcssStyleResolver.identityChanged(this);
        return this;
    }

    public UiNode toggleClass(String name, boolean present) {
        return present ? addClass(name) : removeClass(name);
    }

    public UiNode bindClass(String name, ReadOnlyState<Boolean> state) {
        requireIdentifier(name);
        bindReplacing("class:" + name, state, value -> toggleClass(name, Boolean.TRUE.equals(value)));
        return this;
    }

    /** Returns the stylesheet attached directly to this node, or null if unset. */
    public GcssStyleSheet styleSheet() { return gcss == null ? null : gcss.sheet; }

    /** Adds a stylesheet scoped to this node and its descendants. Pass null to remove it. */
    public UiNode styleSheet(GcssStyleSheet sheet) {
        checkMutation();
        if ((gcss == null ? null : gcss.sheet) != sheet) {
            GcssData data = gcssData();
            boolean previous = data.usesViewport();
            data.sheet = sheet;
            updateViewportDependency(previous);
            refreshGcss();
        }
        return this;
    }

    /** Replaces the inline GCSS declarations; an empty string clears them. */
    public UiNode style(String declarations) {
        checkMutation();
        return style(new GcssParser().parseDeclarations(declarations));
    }

    /** Replaces inline GCSS, retaining the parser's typed extension declarations. */
    public UiNode style(List<GcssDeclaration> declarations) {
        checkMutation();
        GcssData data = gcssData();
        var previous = data.inline;
        replaceInline(declarations);
        if (data.scope == null || hasExtensions(previous) || hasExtensions(data.inline)) refreshGcss();
        else GcssStyleResolver.inlineChanged(this);
        return this;
    }

    private void replaceInline(List<GcssDeclaration> declarations) {
        boolean previous = gcss.usesViewport();
        gcss.inline = List.copyOf(declarations);
        gcss.inlineViewport = GcssDeclaration.usesViewport(gcss.inline);
        updateViewportDependency(previous);
    }

    private static boolean hasExtensions(List<GcssDeclaration> declarations) {
        for (var declaration : declarations) if (declaration.property() != null) return true;
        return false;
    }

    /** Edits inline custom properties as a single cascade mutation. Null removes a local binding. */
    public UiNode variables(Consumer<VariableEditor> edit) {
        checkMutation();
        VariableEditor editor = new VariableEditor(gcss == null ? List.of() : gcss.inline);
        edit.accept(editor);
        if (editor.changed()) {
            GcssData data = gcssData();
            replaceInline(editor.declarations());
            if (data.base == null || data.scope == null && data.inline.isEmpty()) refreshGcss();
            else GcssStyleResolver.inlineChanged(this);
        }
        return this;
    }

    /** Sets component defaults before applying user styles. */
    public UiNode defaultStyle(Consumer<UiStyle.Builder> editor) {
        checkMutation();
        UiStyle base = baseStyle();
        UiStyle.Builder builder = (componentDefaults == null ? base : componentDefaults).toBuilder();
        editor.accept(builder);
        componentDefaults = builder.build();
        applyStyle(builder.restoreDeclarations(base).build());
        return this;
    }

    public UiNode style(Consumer<UiStyle.Builder> editor) {
        Objects.requireNonNull(editor, "editor must not be null");
        checkMutation();
        UiStyle.Builder builder = baseStyle().toBuilder();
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
        applyStyle(baseStyle().toBuilder().clip().build());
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
        /** Called once before the first drag update, with the press position in the same coordinates as {@link #drag}. */
        default void start(double x, double y) { }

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
     * Opts a container into the theme's "panel" surface when its GCSS type has no surface.
     *
     * <p>Off by default. When enabled and the active theme provides a panel painter, that painter
     * replaces this node's style background and border painting, and the runtime clips it to the
     * node's visible bounds so the panel cannot bleed onto siblings. When the theme has no panel
     * painter, or this flag is off, the node keeps painting its style background and border.
     *
     * <p>Intended for surfaces that own a rectangular area, such as {@code Ui.column(...)},
     * {@code Ui.row(...)} or scroll views. Buttons keep their own surface.
     */
    public UiNode panelBackground(boolean enabled) {
        checkMutation();
        panelBackground = enabled;
        return this;
    }

    /** Replaces the built-in surface, keeping content and children. Null restores normal painting. */
    public UiNode surfacePainter(CustomPainter painter) {
        checkMutation();
        surfacePainter = painter;
        return this;
    }

    /** Replaces one virtual or child part by its GCSS name. Null restores the theme painter. */
    public UiNode partPainter(String name, CustomPainter painter) {
        checkMutation();
        requireIdentifier(name);
        if (gcss == null || !gcss.parts.contains(name) && (gcss.childParts == null || !gcss.childParts.contains(name))) {
            throw new IllegalArgumentException("Unknown part " + styleType() + "::part(" + name + ")");
        }
        if (painter == null && partPainters == null) return this;
        if (partPainters == null) partPainters = new HashMap<>();
        CustomPainter previous = painter == null ? partPainters.remove(name) : partPainters.put(name, painter);
        if (partPainters.isEmpty()) partPainters = null;
        if ((previous == null) != (painter == null)) partPainterChanged(name);
        return this;
    }

    void partPainterChanged(String name) { }

    final void declareChildPart(String name) {
        GcssData data = gcssData();
        if (data.childParts == null) data.childParts = new HashSet<>();
        data.childParts.add(name);
    }

    final CustomPainter localPartPainter(String name) {
        return partPainters == null ? null : partPainters.get(name);
    }

    final boolean hasPartPainter(UiTheme theme, String name) {
        return localPartPainter(name) != null || theme.partPainter(styleType(), name) != null;
    }

    /** Draws above this node's children and control overlay. */
    public UiNode overlayPainter(CustomPainter painter) {
        checkMutation();
        overlayPainter = painter;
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
        refreshGcss();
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
            UiStyle.Builder b = baseStyle().toBuilder();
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

    /** Binds the default visual channel, replacing only its previous contribution. */
    public <T> UiNode bindVisual(ReadOnlyState<T> state, BiConsumer<T, Visual.Builder> updater) {
        bindReplacing("visual", state, new VisualBinding<>(updater));
        return this;
    }

    /**
     * Binds a paint-only contribution to a non-blank channel name. Rebinding a channel
     * replaces its subscription without changing its position. All channels, including
     * the default, combine in registration order: translations add, scale and opacity
     * multiply, and the last specified background wins. They share one transform origin.
     */
    public <T> UiNode bindVisual(String channel, ReadOnlyState<T> state, BiConsumer<T, Visual.Builder> updater) {
        bindReplacing(visualSlot(channel), state, new VisualBinding<>(updater));
        return this;
    }

    /** Removes a named visual contribution and its subscription, if present. */
    public UiNode unbindVisual(String channel) {
        checkMutation();
        int index = bindingIndex(visualSlot(channel));
        if (index >= 0) {
            bindings.remove(index).detach();
            if (visuals != null) visuals.invalidateBindings();
        }
        return this;
    }

    private static String visualSlot(String channel) {
        if (Objects.requireNonNull(channel, "channel must not be null").isBlank()) {
            throw new IllegalArgumentException("channel must not be blank");
        }
        return "visual:" + channel;
    }

    // The binding list already preserves registration order across replacements and remounts.
    Visual combinedVisualBindings() {
        Visual result = Visual.EMPTY;
        for (int i = 0; i < bindings.size(); i++) {
            if (bindings.get(i).consumer instanceof VisualBinding<?> binding && binding.contribution != null) {
                result = result == Visual.EMPTY ? binding.contribution : result.combine(binding.contribution);
            }
        }
        return result;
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

    private int bindingIndex(String slot) {
        for (int i = 0; i < bindings.size(); i++) {
            if (slot.equals(bindings.get(i).slot)) return i;
        }
        return -1;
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
        int index = slot == null ? -1 : bindingIndex(slot);
        if (index < 0) bindings.add(binding);
        else {
            StateBinding<?> previous = bindings.set(index, binding);
            previous.detach();
            if (previous.consumer instanceof VisualBinding<?> && visuals != null) visuals.invalidateBindings();
        }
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
        GcssStyleResolver.stateChanged(this, GcssData.ENABLED | GcssData.DISABLED | GcssData.VALID | GcssData.INVALID
            | GcssData.READ_ONLY | GcssData.READ_WRITE);
        if (disabled) {
            if (gcss != null) for (StylePart part : gcss.handles.values()) part.clear();
            onDisabled();
        }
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
        UiOverlay popup = owner.showModal(container(false), (int) Math.floor(hostX - viewport.left()),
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
        GcssStyleResolver.structureChanged(this);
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
        GcssStyleResolver.structureChanged(this);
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
        if (gcss != null) gcss.childIndex = null;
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
        GcssStyleResolver.structureChanged(this);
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
        if (gcss != null && gcss.base != null) {
            gcss.base = next;
            GcssStyleResolver.recompute(this);
        } else {
            useStyle(next);
            if (runtime != null) {
                for (UiNode child : children) {
                    if (child.gcss != null && child.gcss.base != null) GcssStyleResolver.recompute(child);
                }
            }
        }
    }

    final void useStyle(UiStyle next) {
        UiStyle previous = style;
        style = next;
        if (previous == next) return;
        if (gcss != null && gcss.base == null) {
            for (StylePart part : gcss.handles.values()) part.computed = null;
        }
        onStyleChanged(previous);
        if ((gcss == null || gcss.base == null) && hasInlineContent()) onComputedStyleChanged();
        if (GcssTypography.changed(previous, next)) {
            onInvalidateTextMetrics();
            markDirty();
        }
        if (runtime != null) {
            if (!Objects.equals(previous.property("z-index", Integer.class), next.property("z-index", Integer.class))) {
                runtime.markPaintOrderDirty();
            } else if (!Objects.equals(previous.property("visibility", String.class), next.property("visibility", String.class))
                    || !Objects.equals(previous.property("pointer-events", String.class), next.property("pointer-events", String.class))) {
                runtime.markBoundsDirty();
            }
        }
        if (!previous.layoutStyle().equals(next.layoutStyle())) {
            syncLayoutStyle();
            markDirty();
        } else if (runtime != null && previous.clips() != next.clips()) {
            runtime.markBoundsDirty();
        }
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
        if (gcss != null && gcss.usesViewport()) owner.viewportGcssNodes++;
        if (this instanceof ToggleControl<?> toggle && toggle.checked()) interactionStates |= GcssData.CHECKED;
        GcssStyleResolver.link(this);
        GcssStyleResolver.mount(this);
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
        GcssStyleResolver.unlink(this);
        if (gcss != null && gcss.usesViewport()) runtime.viewportGcssNodes--;
        runtime = null;
        interactionStates &= ~(GcssData.HOVER | GcssData.ACTIVE | GcssData.FOCUS | GcssData.FOCUS_WITHIN | GcssData.FOCUS_VISIBLE);
        if (gcss != null) for (StylePart part : gcss.handles.values()) part.clear();
        GcssStyleResolver.detach(this);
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
    void onStyleChanged(UiStyle previous) { }
    void onComputedStyleChanged() { }
    boolean hasInlineContent() { return false; }
    void onGeometryReady() { }

    // Node.style() snapshots the whole mutable layout style. The retained UI style plus
    // the visibility override already determine display, including scroll viewports.
    boolean isEffectivelyVisible() { return visible && style.layoutStyle().display() != Display.NONE; }

    boolean isInputEnabledInTree() {
        for (UiNode node = this; node != null; node = node.parent) {
            if (!node.inputEnabled) return false;
        }
        return true;
    }
    boolean isFocusableNode() { return false; }
    // A composite can share its Tab stop and navigation keys with a directly focused child.
    UiNode navigationTargetFor(UiNode child) { return child; }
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
    // Ancestors that can move their content reveal the target from the inside out.
    boolean revealDescendant(UiNode target, UiNode boundary) { return true; }
    int childOriginOffsetX() { return 0; }
    int childOriginOffsetY() { return 0; }

    UiRect clipChildrenTo(UiRect inheritedClip) {
        LayoutStyle ls = style.layoutStyle();
        Overflow x = ls.overflowX(), y = ls.overflowY();
        boolean forceClip = style.clips();
        if (x == Overflow.VISIBLE && y == Overflow.VISIBLE) {
            return forceClip ? inheritedClip.intersect(bounds) : inheritedClip;
        }
        boolean clipBoth = forceClip || x == Overflow.HIDDEN || x == Overflow.SCROLL || y == Overflow.HIDDEN || y == Overflow.SCROLL;
        return clipPaddingBox(inheritedClip, clipBoth || x == Overflow.CLIP, clipBoth || y == Overflow.CLIP);
    }

    final UiRect clipPaddingBox(UiRect inheritedClip, boolean clipX, boolean clipY) {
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

    // A real ::part replaces this node's own drawing, not its descendants or overlay.
    final void paintAsPart(PaintContext context) {
        if (partOwner != null) {
            CustomPainter local = partOwner.localPartPainter(partName);
            CustomPainter themed = context.theme().partPainter(partOwner.styleType(), partName);
            if (local != null || themed != null) {
                if (realPart == null) realPart = StylePart.child(partOwner, partName, this);
                PaintContext slot = childPartContext(context, realPart);
                slot.paintClipped(paintClip(), local, themed, ignored -> paintSelf(context));
                return;
            }
        }
        paintSelf(context);
    }

    PaintContext childPartContext(PaintContext context, StylePart part) {
        return context.withPart(part);
    }

    void paintSelf(PaintContext context) {
        if (context.visibleBounds().isEmpty()) return;
        CustomPainter themed = context.theme().surfacePainter(styleType());
        if (themed == null && panelBackground && !(this instanceof Button)) {
            themed = context.theme().surfacePainter("panel");
        }
        if (surfacePainter == null && themed == null) paintDefaultSurface(context);
        else context.paintClipped(paintClip(), surfacePainter, themed, this::paintDefaultSurface);
    }

    /** Contains custom drawing without cutting off this node's own outer GCSS shadows and outline. */
    final UiRect paintClip() {
        UiRect area = BoxPainter.overflow(style, bounds);
        return area == bounds ? visibleBounds : area.intersect(geometry.localClip(screenClip));
    }

    void paintDefaultSurface(PaintContext context) {
        context.paintGcssBox();
    }

    boolean paintChildren() { return true; }
    /** Paints above this node's surface, including a custom one, and beneath its children. */
    void paintUnderlay(PaintContext context) { }
    void paintOverlay(PaintContext context) { }

    final void paintFocusOutline(PaintContext context) {
        if (context.focused() && !context.disabled()) {
            int color = style.focusOutlineColor() != null ? style.focusOutlineColor() : context.theme().focusOutlineColor();
            if ((color >>> 24) != 0) drawOutline(context.canvas(), context.bounds(), context.visibleBounds(), color);
        }
    }

    boolean onMouseDown(double x, double y, int button) { return false; }
    void onMouseCapture(int button) { }
    void onMouseCancel(int button) { }
    boolean onMouseUp(double x, double y, int button, boolean inside) { return false; }
    boolean onMouseMove(double x, double y) { return false; }
    boolean onMouseDrag(double x, double y, int button, double deltaX, double deltaY) { return false; }
    boolean onMouseScroll(double x, double y, double deltaX, double deltaY) { return false; }
    // Built-in controls treat both Enter keys alike; event handlers can distinguish them.
    boolean onKeyDown(UiKeyEvent event) {
        return onKeyDown(event.key() == UiKey.KP_ENTER ? UiKey.ENTER : event.key(), event.modifiers());
    }
    boolean onKeyDown(UiKey key, int modifiers) { return false; }
    boolean onKeyUp(UiKeyEvent event) { return false; }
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

    private final class VisualBinding<T> implements Consumer<T> {
        private final BiConsumer<T, Visual.Builder> updater;
        // An initially empty replacement must still invalidate the previous channel value.
        private Visual contribution;

        VisualBinding(BiConsumer<T, Visual.Builder> updater) {
            this.updater = Objects.requireNonNull(updater, "updater must not be null");
        }

        @Override
        public void accept(T value) {
            Visual.Builder builder = Visual.builder();
            updater.accept(value, builder);
            Visual next = builder.build();
            if (next.equals(contribution)) return;
            visuals().invalidateBindings();
            contribution = next;
        }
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
