package dev.aika.guil.ui;

import dev.aika.guil.AvailableSpace;
import dev.aika.guil.Direction;
import dev.aika.guil.Layout;
import dev.aika.guil.LayoutOptions;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Single-threaded retained UI runtime with cached layout, paint, focus, scroll, and pointer capture. */
public final class UiRuntime implements AutoCloseable {
    private static final int TOOLTIP_CURSOR_OFFSET_Y = 12;
    private static final int PHASE_IDLE = 0, PHASE_MEASURE = 1, PHASE_UPDATE = 2, PHASE_PAINT = 3, PHASE_INPUT = 4;
    private static final int PHASE_GEOMETRY_UPDATE = 5;

    private final Thread ownerThread = Thread.currentThread();
    private final UiHost host;
    private final TextMeasurer textMeasurer;
    private final RuntimeScope scope;
    private final UiNode root;
    private final List<UiOverlay> overlays = new ArrayList<>();
    private final Set<UiNode> themedLayouts = new LinkedHashSet<>();
    private boolean themeDirty;
    private final Set<UiNode> visualNodes = new LinkedHashSet<>();
    private Set<MotionTrack> partMotions;
    private final List<UiNode> geometryUpdates = new ArrayList<>();
    private Direction defaultDirection;
    private MotionPreference motionPreference;
    private boolean motionOverridden;
    private UiTheme theme;
    GcssStyleSheet styleSheet;
    UiNode rebinding;
    // Mounted local sources only; the global sheet applies to every layer separately.
    int viewportGcssNodes;
    private final GcssPath hoverPath = new GcssPath(GcssData.HOVER);
    private final GcssPath focusPath = new GcssPath(GcssData.FOCUS_WITHIN);
    private UiNode active;
    private boolean hoverDirty;
    private UiRect viewport;
    private boolean dirty = true;
    private boolean boundsDirty = true;
    private boolean paintOrderDirty;
    private boolean closed;
    private int phase = PHASE_IDLE;
    private UiNode focused;
    private boolean showFocus;
    private UiNode capture;
    private int captureButton = -1;
    private double pressX, pressY;
    private UiNode.DragHandler activeDrag;
    private boolean dragging;
    private boolean dismissingWithPointer;
    private UiNode hovered;
    private UiNode hoverDeepest;
    private UiNode pointerHover;
    private Consumer<Boolean> pointerHoverListener;
    private double hoverX = Double.NaN;
    private double hoverY = Double.NaN;
    private boolean needsViewportClip;
    // Cameras can publish before the host supplies its first PaintCanvas.
    private boolean transforms = true;
    private UiNode tooltipAnchor;
    private Object tooltipContent;
    private UiOverlay hoverTooltip;
    private long tooltipSince;
    private String localClipboard = "";

    /** Mounts and lays out {@code element} at the given logical viewport size. */
    public UiRuntime(Element element, UiHost host, int width, int height) {
        this(element, host, 0, 0, width, height);
    }

    /** Mounts and lays out {@code element} in a viewport in host logical coordinates. */
    public UiRuntime(Element element, UiHost host, int x, int y, int width, int height) {
        Objects.requireNonNull(element, "root element must not be null");
        Objects.requireNonNull(host, "host must not be null");
        viewport = viewportRect(x, y, width, height);
        this.host = host;
        defaultDirection = readDefaultDirection();
        motionPreference = readMotionPreference();
        textMeasurer = Objects.requireNonNull(host.textMeasurer(), "UiHost.textMeasurer() must not return null");
        theme = Objects.requireNonNull(host.theme(), "UiHost.theme() must not return null");
        scope = new RuntimeScope(this);
        try {
            root = scope.mount(element);
            root.bind(this);
            ensureGeometryReady();
        } catch (RuntimeException | Error failure) {
            closed = true;
            cleanup(failure, () -> scope.batch(this::dispose));
            throw failure;
        }
    }

    TextMeasurer textMeasurer() { return textMeasurer; }
    String clipboardText() {
        String text = host.clipboardText();
        return text != null ? text : localClipboard;
    }
    void clipboardText(String text) {
        host.clipboardText(text);
        localClipboard = text;
    }
    long nanoTime() { return host.nanoTime(); }
    void feedback(UiHost.Feedback feedback, UiNode source) { host.onFeedback(feedback, source); }

    /** Defers notifications until the outermost batch completes. State values update immediately. */
    public void batch(Runnable action) {
        checkOverlayMutation();
        scope.batch(Objects.requireNonNull(action, "action must not be null"));
    }

    RuntimeScope childScope() { return new RuntimeScope(scope); }

    void unbind(UiNode node) {
        scope.batch(() -> {
            // Cancel while the subtree still has its state and before any unmount hooks run.
            if (focused != null && isSameOrDescendant(focused, node)) setFocus(null, false);
            if (hoverPath.passesThrough(node)) hoverPath.set(null);
            Throwable failure = capture != null && isSameOrDescendant(capture, node)
                ? cleanup(null, this::clearCapture) : null;
            rethrow(cleanup(failure, node::unbindTree));
        });
    }

    // Only virtual windows ask, when selecting a new set of children. A modal may be
    // temporarily holding focus on behalf of a control in the underlying tree.
    boolean keepsMounted(UiNode subtree) {
        if (isSameOrDescendant(focused, subtree) || isSameOrDescendant(capture, subtree)) return true;
        for (int i = 0; i < overlays.size(); i++) {
            UiOverlay layer = overlays.get(i);
            if (isSameOrDescendant(layer.previousFocus, subtree) || isSameOrDescendant(layer.anchor, subtree)
                    || isSameOrDescendant(layer.themeOwner, subtree)) return true;
        }
        return false;
    }

    boolean isRebinding(UiNode node) {
        return rebinding != null && isSameOrDescendant(node, rebinding);
    }

    // These owners can leave the tree, but their hover/tooltip state must not follow a reused root.
    boolean hasPointerState(UiNode subtree) {
        return hoverPath.passesThrough(subtree) || isSameOrDescendant(pointerHover, subtree)
            || isSameOrDescendant(tooltipAnchor, subtree);
    }

    /** Opens a viewport-relative layer that intercepts pointer input over its bounds. */
    public UiOverlay showOverlay(UiNode content, int x, int y) { return addOverlay(content, x, y, false, true); }

    /** Opens an input-transparent layer, for example a tooltip anchored to a hovered control. */
    public UiOverlay showTooltip(UiNode content, int x, int y) { return addOverlay(content, x, y, false, false); }

    /** Opens a layer which traps focus and blocks input to layers beneath it. */
    public UiOverlay showModal(UiNode content, int x, int y) { return addOverlay(content, x, y, true, true); }

    /** Creates a reusable modal with optional enter and exit animations. Initially closed. */
    public AnimatedOverlay animatedModal(Supplier<UiNode> content, int x, int y, Presence presence) {
        checkOverlayMutation();
        return new AnimatedOverlay(this, content, x, y, presence);
    }

    void checkOverlayMutation() {
        checkUserMutation();
        if (closed) throw new IllegalStateException("UiRuntime is closed");
    }

    void setOverlayExiting(UiOverlay overlay, boolean exiting) {
        if (exiting) {
            boolean restoreFocus = overlay == topModal();
            overlay.exiting = true;
            releaseOverlayInput(overlay, restoreFocus);
        } else {
            rememberFocus(overlay);
            overlay.exiting = false;
            overlays.remove(overlay);
            overlays.add(overlay);
            clearFocus();
        }
        invalidateHover();
    }

    private UiOverlay addOverlay(UiNode content, int x, int y, boolean modal, boolean interactive) {
        checkOverlayMutation();
        Objects.requireNonNull(content, "overlay content must not be null");
        if (content.parent != null || content.runtime != null) {
            throw new IllegalArgumentException("Overlay content must be a detached UI tree");
        }
        UiOverlay overlay = new UiOverlay(this, content, x, y, modal, interactive);
        rememberFocus(overlay);
        try {
            content.bind(this);
        } catch (RuntimeException | Error failure) {
            cleanup(failure, content::unbind);
            throw failure;
        }
        overlays.add(overlay);
        markLayoutDirty();
        if (modal) {
            try { clearFocus(); }
            catch (RuntimeException | Error failure) {
                cleanup(failure, () -> removeOverlay(overlay));
                throw failure;
            }
        }
        return overlay;
    }

    private void rememberFocus(UiOverlay overlay) {
        // An unfocused modal can close before its successor. Preserve its fallback across the gap.
        UiOverlay prior = overlay.modal && focused == null ? topModal() : null;
        overlay.previousFocus = prior == null ? focused : prior.previousFocus;
        overlay.previousFocusVisible = prior == null ? focusVisible() : prior.previousFocusVisible;
    }

    void removeOverlay(UiOverlay overlay) {
        checkUserMutation();
        if (overlay.closed) return;
        boolean restoreFocus = overlay == topModal() || (focused != null && isSameOrDescendant(focused, overlay.root));
        overlay.closed = true;
        overlays.remove(overlay);
        overlay.themeOwner = null;
        themeChanged();
        Throwable failure = overlay.exiting ? null : cleanup(null, () -> releaseOverlayInput(overlay, restoreFocus));
        overlay.root.layout.direction(overlay.root.style.layoutStyle().direction());
        failure = cleanup(failure, overlay.root::unbind);
        rethrow(cleanup(failure, overlay::notifyClosed));
    }

    void validateAnchor(UiNode anchor, UiNode root) {
        if (anchor.runtime != this) throw new IllegalArgumentException("Anchor must be mounted in the same runtime");
        if (isSameOrDescendant(anchor, root)) {
            throw new IllegalArgumentException("An overlay cannot be anchored to its own content");
        }
    }

    void validateAnchorLayerOrder(UiOverlay overlay, UiNode anchor) {
        int index = overlays.indexOf(overlay);
        if (index < 0) return;
        for (int i = index + 1; i < overlays.size(); i++) {
            if (isSameOrDescendant(anchor, overlays.get(i).root)) {
                throw new IllegalArgumentException("An overlay cannot be anchored to a later overlay layer");
            }
        }
    }

    private void releaseOverlayInput(UiOverlay overlay, boolean restoreFocus) {
        for (UiOverlay other : overlays) {
            if (other.previousFocus != null && isSameOrDescendant(other.previousFocus, overlay.root)) {
                other.previousFocus = overlay.previousFocus;
                other.previousFocusVisible = overlay.previousFocusVisible;
            }
        }
        if (focused != null && isSameOrDescendant(focused, overlay.root)) setFocus(null, false);
        if (!closed && restoreFocus && overlay.previousFocus != null && overlay.previousFocus.runtime == this
            && canFocus(overlay.previousFocus)) {
            setFocus(overlay.previousFocus, overlay.previousFocusVisible);
        }
        invalidateHover();
        if (capture != null && isSameOrDescendant(capture, overlay.root)) clearCapture();
    }

    /** Returns the global stylesheet or {@code null} if unset, excluding node-scoped stylesheets. */
    public GcssStyleSheet styleSheet() { checkThread(); return styleSheet; }

    /** Replaces the global stylesheet on the main tree and every overlay. Null removes it. */
    public void styleSheet(GcssStyleSheet sheet) {
        checkOverlayMutation();
        if (styleSheet == sheet) return;
        styleSheet = sheet;
        refreshAllGcss();
    }

    private void refreshAllGcss() {
        GcssStyleResolver.refresh(root, false);
        for (int i = 0; i < overlays.size(); i++) GcssStyleResolver.refresh(overlays.get(i).root, false);
    }

    /** Applies both inputs before the next layout, retaining the mounted trees and bindings. */
    public void applyTheme(UiTheme theme, GcssStyleSheet sheet) {
        theme(theme);
        styleSheet(sheet);
    }

    public UiTheme theme() { checkThread(); return theme; }

    public void theme(UiTheme theme) {
        checkOverlayMutation();
        UiTheme previous = this.theme;
        this.theme = Objects.requireNonNull(theme, "theme must not be null");
        if (previous.layoutDiffers(theme)) themeChanged();
    }

    void trackThemeLayout(UiNode node) { themedLayouts.add(node); }

    void themeChanged() {
        themeDirty = true;
        // Theme metrics such as the tab arrow width affect child clipping and hit testing.
        markBoundsDirty();
        invalidateHover();
    }

    private UiNode themeOwner(UiOverlay overlay) {
        UiNode owner = overlay.anchor != null ? overlay.anchor : overlay.themeOwner;
        return owner != null && owner.runtime == this ? owner : null;
    }

    private UiNode overlayOwner(UiNode layerRoot) {
        for (UiOverlay overlay : overlays) {
            if (overlay.root == layerRoot) return themeOwner(overlay);
        }
        return null;
    }

    Direction inheritedDirection(UiNode layerRoot) {
        // Bound the walk in case an anchor was reparented into a dependent overlay.
        for (int remaining = overlays.size(); layerRoot != root && remaining > 0; remaining--) {
            UiNode owner = overlayOwner(layerRoot);
            if (owner == null) break;
            for (UiNode node = owner; node != null; node = node.parent) {
                Direction direction = node.style.layoutStyle().direction();
                if (direction != Direction.INHERIT) return direction;
                layerRoot = node;
            }
        }
        if (root == null) return defaultDirection;
        Direction direction = root.style.layoutStyle().direction();
        return direction == Direction.INHERIT ? defaultDirection : direction;
    }

    UiTheme themeFor(UiNode node) {
        // Reparenting an anchor can create a cycle between overlay trees.
        int remainingLayers = overlays.size();
        while (node != null) {
            if (node.themeOverride != null) return node.themeOverride;
            if (node.parent != null) {
                node = node.parent;
            } else {
                if (node == root || remainingLayers-- == 0) break;
                node = overlayOwner(node);
            }
        }
        return theme;
    }

    public UiNode root() { checkThread(); return root; }
    /** Whether this runtime owns the node, including hidden nodes and mounted overlay content. */
    public boolean isMounted(UiNode node) {
        checkThread();
        return !closed && node != null && node.runtime == this;
    }

    public UiNode focused() { checkThread(); return focused; }

    /** Focuses a visible, enabled control in the active focus scope. Null only clears keyboard focus. */
    public boolean focus(UiNode node) { return focus(node, false); }

    /** Whether the focused control should show a keyboard navigation indicator. */
    public boolean focusVisible() { checkThread(); return focused != null && showFocus; }

    /** Focuses a control with an explicit navigation indicator preference. */
    public boolean focus(UiNode node, boolean focusVisible) {
        checkOverlayMutation();
        if (node != null) {
            ensureGeometryReady();
            if (node.runtime != this || !canFocus(node)) return false;
        }
        setFocus(node, focusVisible);
        return true;
    }

    private void setFocus(UiNode next, boolean visible) {
        UiNode previous = focused;
        boolean wasVisible = showFocus;
        focused = next;
        showFocus = next != null && visible;
        if (previous != next) {
            if (previous != null) {
                if (wasVisible) previous.gcssState(GcssData.FOCUS_VISIBLE, false);
                previous.gcssState(GcssData.FOCUS, false);
                if (previous instanceof RangeSlider range) range.focusThumb(false, false);
            }
            focusPath.set(next);
            if (next != null) next.gcssState(GcssData.FOCUS, true);
        }
        if (next != null && (previous != next || wasVisible != visible)) {
            next.gcssState(GcssData.FOCUS_VISIBLE, visible);
        }
        if (next instanceof RangeSlider range) range.focusThumb(true, visible);
    }

    /**
     * Reveals and focuses the control without showing a keyboard navigation indicator.
     * Equivalent to {@link #focusAndReveal(UiNode, boolean) focusAndReveal(node, false)}.
     */
    public boolean focusAndReveal(UiNode node) {
        return focusAndReveal(node, false);
    }

    /**
     * Scrolls enclosing views from the inside out, then requests focus.
     * Hidden pages, unmounted nodes and controls outside the current focus scope are not revealed.
     *
     * @param node the control to reveal and focus
     * @param focusVisible whether to show the keyboard navigation indicator on success
     * @return true if the control was revealed and focused
     */
    public boolean focusAndReveal(UiNode node, boolean focusVisible) {
        return reveal(node, null) && focus(node, focusVisible);
    }

    // A null boundary means a focus request through all ancestors, including the outermost view.
    boolean reveal(UiNode node, UiNode boundary) {
        checkUserMutation();
        // Virtual row builders run before the current geometry pass has committed its window.
        if (phase == PHASE_GEOMETRY_UPDATE || !isMounted(node)) return false;
        ensureGeometryReady();
        if (!isMounted(node) || node.bounds.isEmpty() || gcssHidden(node)) return false;
        if (boundary == null) {
            if (!node.isFocusableNode() || !node.isEnabled() || !node.isInputEnabledInTree() || !inFocusScope(node)) {
                return false;
            }
        } else if (node == boundary || !isSameOrDescendant(node, boundary)) {
            return false;
        }
        for (UiNode current = node; current != null; current = current.parent) {
            if (!current.isEffectivelyVisible()) return false;
        }
        for (UiNode parent = node.parent; parent != null; parent = parent.parent) {
            if (!parent.revealDescendant(node, boundary)) return false;
            if (parent == boundary) return true;
        }
        return boundary == null && !node.visibleBounds().isEmpty();
    }

    public UiRect viewport() { checkThread(); return viewport; }

    /** Updates the viewport constraint and cancels pointer capture against stale bounds. */
    public void resize(int width, int height) {
        viewport(viewport.left(), viewport.top(), width, height);
    }

    /** Moves or resizes the viewport. Only a size change invalidates layout and cancels pointer capture. */
    public void viewport(int x, int y, int width, int height) {
        checkOverlayMutation();
        UiRect next = viewportRect(x, y, width, height);
        if (viewport.equals(next)) return;
        boolean resized = viewport.width() != width || viewport.height() != height;
        viewport = next;
        if (resized) {
            markLayoutDirty();
            if (styleSheet != null && styleSheet.usesViewport()) refreshAllGcss();
            else if (viewportGcssNodes != 0) {
                root.refreshViewportGcss();
                for (UiOverlay overlay : overlays) overlay.root.refreshViewportGcss();
            }
            clearCapture();
        } else markBoundsDirty();
    }

    private static UiRect viewportRect(int x, int y, int width, int height) {
        if (width < 0 || height < 0) throw new IllegalArgumentException("viewport dimensions must be non-negative");
        return new UiRect(x, y, Math.addExact(x, width), Math.addExact(y, height));
    }

    /** Returns the deepest visible node at this position, including tooltips and skipping input-disabled subtrees. */
    public UiNode hitTest(double x, double y) {
        checkThread();
        if (closed || !isFinite(x, y)) return null;
        if (phase == PHASE_IDLE) ensureGeometryReady();
        for (int i = overlays.size() - 1; i >= 0; i--) {
            UiOverlay overlay = overlays.get(i);
            if (overlay.exiting) continue;
            UiNode hit = hitDeepest(overlay.root, x, y);
            if (hit != null) return hit;
        }
        return hitDeepest(root, x, y);
    }

    /** Resolves a host pointer hint with the input layer, clips and transforms used for dispatch. */
    public CursorShape cursorAt(double x, double y) {
        checkThread();
        if (closed || !isFinite(x, y)) return CursorShape.DEFAULT;
        if (phase == PHASE_IDLE) ensureGeometryReady();
        if (dragging && capture != null && capture.dragCursor != null) return capture.dragCursor;
        return resolveCursor(hitDeepest(pointerRoot(x, y), x, y), x, y);
    }

    /** Reports whether an interactive control or layer blocks pointer input at this position. */
    public boolean capturesPointerAt(double x, double y) {
        checkThread();
        if (closed || !isFinite(x, y)) return false;
        if (phase == PHASE_IDLE) ensureGeometryReady();
        return pointerRoot(x, y) != root || interactiveTarget(hitDeepest(root, x, y), x, y) != null;
    }

    /** Reports whether a modal blocks otherwise unhandled keyboard input. */
    public boolean capturesKeyboard() {
        checkThread();
        return !closed && topModal() != null;
    }

    /**
     * Reports whether the focused control requests text input, independently of {@link #capturesKeyboard()}.
     * Hosts can suppress shortcuts while typing. This query does not dispatch or consume characters.
     */
    public boolean capturesTextInput() {
        checkThread();
        if (closed || focused == null) return false;
        if (phase == PHASE_IDLE) ensureGeometryReady();
        return focused != null && canFocus(focused) && focused.capturesTextInput();
    }

    private MotionPreference readMotionPreference() {
        return Objects.requireNonNull(host.motionPreference(), "UiHost.motionPreference() must not return null");
    }

    /** Effective motion preference for the whole tree, including overlays. */
    public MotionPreference motionPreference() { checkThread(); return motionPreference; }

    /** Overrides the host preference without remounting. Pass {@code null} to follow the host again. */
    public void motionPreference(MotionPreference preference) {
        checkOverlayMutation();
        MotionPreference next = preference == null ? readMotionPreference() : preference;
        motionOverridden = preference != null;
        if (next == motionPreference) return;
        motionPreference = next;
        long now = nanoTime();
        if (next != MotionPreference.FULL) {
            scope.finishAnimations();
            if (partMotions != null) {
                for (MotionTrack track : partMotions) track.finish();
                partMotions.clear();
            }
            // Finishing an exit can detach this layer and other scoped overlays.
            for (UiOverlay overlay : List.copyOf(overlays)) {
                if (!overlay.closed && overlay.animation != null) overlay.animation.retarget(now);
            }
        }
        refreshAllGcss();
        for (UiNode node : visualNodes) {
            node.visuals.motionPreferenceChanged(next, now);
            publishVisual(node);
        }
        invalidateHover();
    }

    /** Re-reads the host preference unless this runtime has an explicit override. */
    public void invalidateMotionPreference() {
        checkOverlayMutation();
        if (!motionOverridden) motionPreference(null);
    }

    private Direction readDefaultDirection() {
        Direction direction = host.defaultDirection();
        if (direction != Direction.LTR && direction != Direction.RTL) {
            throw new IllegalArgumentException("UiHost.defaultDirection() must return LTR or RTL");
        }
        return direction;
    }

    /** Refreshes the host direction and schedules layout without remounting the tree if it changed. */
    public void invalidateDirection() {
        checkOverlayMutation();
        Direction next = readDefaultDirection();
        if (next == defaultDirection) return;
        defaultDirection = next;
        root.refreshDirectionGcss();
        for (UiOverlay overlay : overlays) overlay.root.refreshDirectionGcss();
        invalidateTextMetrics();
    }

    /** Invalidates all retained text measurements after a host font or scale change. */
    public void invalidateTextMetrics() {
        checkOverlayMutation();
        invalidateMetrics(root);
        for (UiOverlay overlay : overlays) invalidateMetrics(overlay.root);
        dirty = true;
        boundsDirty = true;
    }

    /** Resolves pending geometry when idle, without painting or advancing animations. */
    public void layout() {
        checkThread();
        if (!closed && phase == PHASE_IDLE) ensureGeometryReady();
    }

    /** Paints the last committed tree, recomputing layout only when dirty. */
    public void render(PaintCanvas canvas) { render(canvas, Double.NaN, Double.NaN); }

    /** Paints the scene with a cursor in host logical coordinates. */
    public void render(PaintCanvas canvas, double mouseX, double mouseY) {
        render(canvas, mouseX, mouseY, null);
    }

    /** Paints the scene. The optional host drawing runs between the root and overlays, outside the viewport clip. */
    public void render(PaintCanvas canvas, double mouseX, double mouseY, Runnable paintBehindOverlays) {
        checkDispatch();
        Objects.requireNonNull(canvas, "canvas must not be null");
        if (closed) return;
        boolean supportsTransforms = canvas.supportsTransforms();
        if (transforms != supportsTransforms) { transforms = supportsTransforms; markBoundsDirty(); }
        long frameTime = nanoTime();
        advanceAnimations(frameTime);
        if (closed) return;
        updatePointer(mouseX, mouseY);
        updatePointerHover(mouseX, mouseY);
        if (closed) return;
        ensureGeometryReady();
        UiNode currentHover = hovered;
        for (UiNode node : visualNodes) {
            node.visuals.resolve(node, themeFor(node), currentHover == node, isPressed(node, mouseX, mouseY),
                focused == node, frameTime);
            publishVisual(node);
        }
        ensureGeometryReady();
        TooltipPainter tooltipPainter = updateHoverTooltip(mouseX, mouseY, frameTime);
        ensureGeometryReady();
        phase = PHASE_PAINT;
        try {
            if (viewport.isEmpty()) return;
            pushViewportClip(canvas);
            try {
                currentHover = hovered;
                renderTree(root, canvas, theme, frameTime, currentHover, mouseX, mouseY);
                if (paintBehindOverlays != null) {
                    if (needsViewportClip) canvas.popClip();
                    try {
                        paintBehindOverlays.run();
                    } finally {
                        pushViewportClip(canvas);
                    }
                }
                int count = overlays.size() + (tooltipPainter == null ? 0 : 1);
                for (int i = 0; i < overlays.size(); i++) {
                    UiOverlay overlay = overlays.get(i);
                    canvas.pushLayer(i + 1, count);
                    try {
                        double alpha = (overlay.backdrop >>> 24) * opacityOf(overlay.root);
                        if (alpha >= 0.5) {
                            canvas.fillRect(viewport.left(), viewport.top(), viewport.right(), viewport.bottom(),
                                (int) Math.round(alpha) << 24 | overlay.backdrop & 0xFFFFFF);
                        }
                        renderTree(overlay.root, canvas, themeFor(themeOwner(overlay)), frameTime, currentHover, mouseX, mouseY);
                    } finally {
                        canvas.popLayer();
                    }
                }
            } finally {
                if (needsViewportClip) canvas.popClip();
            }
            if (tooltipPainter != null) {
                int layer = overlays.size() + 1;
                canvas.pushLayer(layer, layer);
                try {
                    tooltipPainter.paint(canvas, (int) mouseX, (int) mouseY);
                } finally {
                    canvas.popLayer();
                }
            }
        } finally {
            phase = PHASE_IDLE;
        }
    }

    private void pushViewportClip(PaintCanvas canvas) {
        if (needsViewportClip) canvas.pushClip(viewport.left(), viewport.top(), viewport.right(), viewport.bottom());
    }

    // Painted parts can move under a stationary pointer without changing layout.
    void trackPartMotion(MotionTrack track) {
        if (track.active()) {
            if (partMotions == null) partMotions = new LinkedHashSet<>();
            partMotions.add(track);
        } else if (partMotions != null) {
            partMotions.remove(track);
        }
    }

    private void advanceAnimations(long frameTime) {
        phase = PHASE_UPDATE;
        try {
            scope.advanceAnimations(frameTime);
            if (partMotions != null && !partMotions.isEmpty()) {
                for (var it = partMotions.iterator(); it.hasNext();) {
                    MotionTrack track = it.next();
                    track.advance(frameTime);
                    if (!track.active()) it.remove();
                }
                if (isFinite(hoverX, hoverY)) invalidateHover();
            }
            for (int i = overlays.size() - 1; i >= 0; i = Math.min(i - 1, overlays.size() - 1)) {
                UiOverlay overlay = overlays.get(i);
                if (overlay.animation != null) overlay.animation.advance(frameTime);
            }
            for (UiNode node : visualNodes) {
                node.visuals.advance(frameTime);
                publishVisual(node);
            }
        } finally {
            phase = PHASE_IDLE;
        }
    }

    void publishCamera(UiNode world) {
        world.visuals.resolve(world, themeFor(world), hovered == world, isPressed(world, hoverX, hoverY),
            focused == world, nanoTime());
        publishVisual(world);
    }

    VisualGeometry currentLocalGeometry(UiNode node) {
        return boundsDirty && transforms && node.visuals != null
            ? VisualGeometry.local(node.bounds, node.visuals) : node.localGeometry;
    }

    // Projection queries may run in an input callback. Compose just the published
    // path, without laying out the tree or mounting a new window mid-dispatch.
    VisualGeometry currentGeometry(UiNode node) {
        if (!boundsDirty || !transforms) return node.geometry;
        VisualGeometry result = VisualGeometry.IDENTITY;
        for (UiNode cur = node; cur != null; cur = cur.parent) {
            if (cur.visuals != null) result = VisualGeometry.local(cur.bounds, cur.visuals).append(result);
        }
        return result;
    }

    private void publishVisual(UiNode node) {
        if (node.visuals.publish(node) && transforms) markBoundsDirty();
    }

    private boolean isPressed(UiNode node, double x, double y) {
        return capture == node && node.isEnabled() && node.containsPointer(x, y);
    }

    /** Dispatches a pointer press. Button {@code 0} is the primary button. */
    public boolean mouseDown(double x, double y, int button) {
        checkDispatch();
        if (closed || !isFinite(x, y)) return false;
        updatePointer(x, y);
        phase = PHASE_INPUT;
        try {
            UiNode pointerRoot = pointerRoot(x, y);
            if (button == 0) dismissingWithPointer = false;
            UiOverlay modal = topModal();
            // The backdrop starts outside the top interactive layer's geometry, even if its content is inactive.
            UiOverlay dismissLayer = button == 0 ? topInteractiveLayer() : null;
            if (dismissLayer != null && dismissLayer.dismissOnBackdropClick
                && findDeepest(dismissLayer.root, x, y, false) == null) {
                dismissingWithPointer = true;
                clearCapture();
                dismissLayer.close();
                return true;
            }
            for (UiNode node = hovered; node != null && node.runtime == this && topModal() == modal; node = node.parent) {
                if (node.isEnabled() && node.isInputEnabledInTree() && acceptsPointer(node)
                    && (node.onMouseDown(node.geometry.localX(x), node.geometry.localY(y), button)
                        || node.acceptsPointerButton(button))) {
                    if (node.runtime == this && node.isInputEnabledInTree() && acceptsPointer(node) && inFocusScope(node)) {
                        if (capture != null) {
                            clearCapture();
                            if (closed || node.runtime != this || !isCaptureValid(node) || !inFocusScope(node)) return true;
                        }
                        capture = node;
                        dragging = false;
                        captureButton = button;
                        pressX = x;
                        pressY = y;
                        updateActive();
                        try {
                            node.onMouseCapture(button);
                            if (capture == node && node.gcss != null) {
                                for (StylePart part : node.gcss.handles.values()) part.captured(true);
                            }
                        } catch (RuntimeException | Error failure) {
                            cleanup(failure, this::clearCapture);
                            throw failure;
                        }
                        if (capture == node && canFocus(node)) setFocus(node, false);
                    }
                    return true;
                }
            }
            if (button == 0 && topModal() == modal) clearFocus();
            return pointerRoot != root || topModal() != null;
        } finally {
            phase = PHASE_IDLE;
        }
    }

    /** Cancels the pointer gesture and clears hover without changing keyboard focus. */
    public void cancelPointerCapture() {
        checkDispatch();
        if (closed) return;
        phase = PHASE_INPUT;
        try {
            dismissingWithPointer = false;
            Throwable failure = cleanup(null, this::clearCapture);
            if (!closed) failure = cleanup(failure, this::clearPointerHover);
            rethrow(failure);
        } finally {
            phase = PHASE_IDLE;
        }
    }

    private void clearPointerHover() {
        updatePointer(Double.NaN, Double.NaN);
        updatePointerHover(hoverX, hoverY);
        if (!closed) trackTooltip(nanoTime());
    }

    /** Releases the matching capture, or cancels it if either coordinate is non-finite. */
    public boolean mouseUp(double x, double y, int button) {
        checkDispatch();
        if (closed) return false;
        if (button == 0 && dismissingWithPointer) {
            dismissingWithPointer = false;
            if (!isFinite(x, y) && capture == null) cancelPointerCapture();
            return true;
        }
        if (!isFinite(x, y)) {
            if (capture == null || button != captureButton) return false;
            cancelPointerCapture();
            return true;
        }
        updatePointer(x, y);
        if (capture == null || button != captureButton) return pointerRoot(x, y) != root;
        phase = PHASE_INPUT;
        try {
            UiNode target = capture;
            UiNode.DragHandler drag = activeDrag;
            boolean inside = drag == null && target.containsPointer(x, y);
            double localX = target.geometry.localX(x), localY = target.geometry.localY(y);
            UiNode drop = hoverDeepest;
            resetCapture();
            boolean handled;
            try {
                handled = target.onMouseUp(localX, localY, button, inside);
            } catch (RuntimeException | Error failure) {
                if (drag != null) cleanup(failure, drag::cancel);
                throw failure;
            }
            if (drag != null) drag.end(x, y, drop);
            if (!handled && inside && target.runtime == this && target.isEnabled() && target.isInputEnabledInTree()
                    && acceptsPointer(target)) {
                target.pointerClick(button);
            }
            return true;
        } finally {
            phase = PHASE_IDLE;
        }
    }

    /** Updates hover tracking and forwards pointer movement to the captured or hovered node. */
    public boolean mouseMove(double x, double y) {
        checkDispatch();
        if (closed || !isFinite(x, y)) return false;
        updatePointer(x, y);
        phase = PHASE_INPUT;
        try {
            updatePointerHover(x, y);
            if (closed) return false;
            ensureGeometryReady();
            UiNode currentHover = hovered;
            trackTooltip(nanoTime());
            UiNode pointerRoot = pointerRoot(x, y);
            if (capture != null && capture.isEnabled()) {
                boolean blocked = pointerRoot != root || !isSameOrDescendant(capture, root);
                return capture.onMouseMove(capture.geometry.localX(x), capture.geometry.localY(y)) || blocked;
            }
            return (currentHover != null && currentHover.onMouseMove(currentHover.geometry.localX(x), currentHover.geometry.localY(y)))
                || pointerRoot != root || topModal() != null;
        } finally {
            phase = PHASE_IDLE;
        }
    }

    /** Forwards pointer drag deltas to the currently captured node. */
    public boolean mouseDrag(double x, double y, int button, double deltaX, double deltaY) {
        checkDispatch();
        if (closed) return false;
        if (!isFinite(x, y) || !isFinite(deltaX, deltaY)) {
            if (button == captureButton && dragging) clearCapture();
            return false;
        }
        if (button == 0 && dismissingWithPointer) return true;
        updatePointer(x, y);
        if (capture == null || button != captureButton) return pointerRoot(x, y) != root;
        phase = PHASE_INPUT;
        try {
            UiNode target = capture;
            boolean blocked = !isSameOrDescendant(target, root) || pointerRoot(x, y) != root;
            if (!target.isEnabled()) return blocked;
            VisualGeometry g = target.geometry;
            double localX = g.localX(x), localY = g.localY(y), dx = deltaX / g.scale, dy = deltaY / g.scale;
            if (target.onMouseDrag(localX, localY, button, dx, dy)) {
                if (capture == target) dragging = true;
                return true;
            }
            if (target != capture) return blocked;
            UiNode.DragHandler handler = activeDrag != null ? activeDrag : target.dragHandler(button);
            if (handler != null) {
                boolean starting = activeDrag == null;
                activeDrag = handler;
                dragging = true;
                try {
                    if (starting) {
                        handler.start(g.localX(pressX), g.localY(pressY));
                        if (activeDrag != handler) return true; // start() ended the capture.
                    }
                    handler.drag(localX, localY, dx, dy);
                } catch (RuntimeException | Error failure) {
                    cleanup(failure, this::clearCapture);
                    throw failure;
                }
                return true;
            }
            return target.acceptsPointerButton(button) || blocked;
        } finally {
            phase = PHASE_IDLE;
        }
    }

    /** Dispatches wheel scroll deltas to the deepest hit node under {@code (x, y)}, bubbling up ancestors. */
    public boolean mouseScroll(double x, double y, double deltaX, double deltaY) {
        checkDispatch();
        if (closed || !isFinite(x, y) || !isFinite(deltaX, deltaY)) return false;
        updatePointer(x, y);
        phase = PHASE_INPUT;
        try {
            UiNode pointerRoot = pointerRoot(x, y);
            for (UiNode cur = hoverDeepest; cur != null; cur = cur.parent) {
                if (cur.isEnabled() && cur.isScrollable() && cur.isInputEnabledInTree() && acceptsPointer(cur)
                    && cur.onMouseScroll(cur.geometry.localX(x), cur.geometry.localY(y), deltaX, deltaY)) {
                    return true;
                }
            }
            return pointerRoot != root;
        } finally {
            phase = PHASE_IDLE;
        }
    }

    /** Dispatches a key without modifiers. */
    public boolean keyDown(UiKey key) { return keyDown(key, 0); }

    /** Handles Tab traversal and dispatches semantic keys with a {@link KeyModifiers} bitmask (0 for none). */
    public boolean keyDown(UiKey key, int modifiers) {
        return keyDown(new UiKeyEvent(key, modifiers));
    }

    /** Dispatches a press or repeat, retaining host codes even for {@link UiKey#UNKNOWN}. */
    public boolean keyDown(UiKeyEvent event) {
        checkDispatch();
        Objects.requireNonNull(event, "event must not be null");
        if (closed) return false;
        ensureGeometryReady();
        phase = PHASE_INPUT;
        try {
            UiKey key = event.key();
            if (key == UiKey.ESCAPE && activeDrag != null && activeDrag.cancelOnEscape()) {
                clearCapture();
                return true;
            }
            if (key == UiKey.TAB) {
                return moveFocus(KeyModifiers.has(event.modifiers(), KeyModifiers.SHIFT)) || topModal() != null;
            }
            boolean wasModal = topModal() != null;
            UiOverlay layerBefore = key == UiKey.ESCAPE ? topInteractiveLayer() : null;
            boolean navigation = switch (key) {
                case LEFT, RIGHT, UP, DOWN, HOME, END, PAGE_UP, PAGE_DOWN -> true;
                default -> false;
            };
            UiNode target = navigation ? navigationTarget(focused) : focused;
            if (target != null && canFocus(target) && target.onKeyDown(event)) {
                // A modal may swallow unhandled keys or restore another control during dispatch.
                if (navigation && focused == target) setFocus(target, true);
                return true;
            }
            if (layerBefore != null && layerBefore.dismissOnEscape && layerBefore == topInteractiveLayer()) {
                layerBefore.close();
                return true;
            }
            return wasModal || topModal() != null;
        } finally {
            phase = PHASE_IDLE;
        }
    }

    /** Dispatches a key release without modifiers. */
    public boolean keyUp(UiKey key) { return keyUp(key, 0); }

    /** Forwards a release to the currently focused control without performing key-down actions. */
    public boolean keyUp(UiKey key, int modifiers) {
        return keyUp(new UiKeyEvent(key, modifiers));
    }

    /** Dispatches a release to the current focus. A release cannot be a repeated press. */
    public boolean keyUp(UiKeyEvent event) {
        checkDispatch();
        Objects.requireNonNull(event, "event must not be null");
        if (event.repeat()) throw new IllegalArgumentException("A key release cannot repeat");
        if (closed) return false;
        ensureGeometryReady();
        phase = PHASE_INPUT;
        try {
            boolean wasModal = topModal() != null;
            if (focused != null && canFocus(focused) && focused.onKeyUp(event)) return true;
            return wasModal || topModal() != null;
        } finally {
            phase = PHASE_IDLE;
        }
    }

    /** Forwards a Unicode code point to the focused control. */
    public boolean charTyped(int codePoint) {
        checkDispatch();
        if (closed || !Character.isValidCodePoint(codePoint)
            || (codePoint >= Character.MIN_SURROGATE && codePoint <= Character.MAX_SURROGATE)) return false;
        ensureGeometryReady();
        phase = PHASE_INPUT;
        try {
            return (focused != null && canFocus(focused) && focused.onCharTyped(codePoint)) || topModal() != null;
        } finally {
            phase = PHASE_IDLE;
        }
    }

    /** Clears keyboard focus and pointer capture. */
    public void clearFocus() {
        checkOverlayMutation();
        setFocus(null, false);
        clearCapture();
    }

    /** Releases retained listeners and executes registered cleanup callbacks once. */
    @Override
    public void close() {
        checkThread();
        if (closed) return;
        checkUserMutation();
        closed = true;
        setFocus(null, false);
        hoverPath.set(null);
        Throwable failure = cleanup(null, this::clearCapture);
        invalidateHover();
        pointerHover = null;
        pointerHoverListener = null;
        tooltipAnchor = null;
        tooltipContent = null;
        hoverTooltip = null;
        rethrow(cleanup(failure, () -> scope.batch(this::dispose)));
    }

    private void dispose() {
        Throwable failure = null;
        while (!overlays.isEmpty()) {
            UiOverlay overlay = overlays.get(overlays.size() - 1);
            failure = cleanup(failure, () -> removeOverlay(overlay));
        }
        if (root != null) {
            failure = cleanup(failure, () -> root.layout.direction(root.style.layoutStyle().direction()));
            failure = cleanup(failure, root::unbind);
        }
        failure = cleanup(failure, scope::dispose);
        visualNodes.clear();
        rethrow(failure);
    }

    static Throwable cleanup(Throwable failure, Runnable action) {
        try { action.run(); }
        catch (RuntimeException | Error ex) {
            if (failure == null) return ex;
            if (failure != ex) failure.addSuppressed(ex);
        }
        return failure;
    }

    static void rethrow(Throwable failure) {
        if (failure instanceof RuntimeException ex) throw ex;
        if (failure instanceof Error ex) throw ex;
    }

    void checkThread() {
        if (Thread.currentThread() != ownerThread) {
            throw new IllegalStateException("UiRuntime must only be used from its mounting thread");
        }
    }

    void checkStateAccess() { checkThread(); }

    void checkUserMutation() {
        checkThread();
        if (phase == PHASE_MEASURE || phase == PHASE_PAINT) {
            throw new IllegalStateException("UI mutation is not allowed during measure or render");
        }
    }

    void markLayoutDirty() { checkThread(); dirty = true; boundsDirty = true; }
    void markBoundsDirty() { checkThread(); boundsDirty = true; }
    void markPaintOrderDirty() { markBoundsDirty(); paintOrderDirty = true; }

    /** Schedules {@link UiNode#onGeometryReady()} after layout publishes usable bounds. */
    void afterGeometry(UiNode node) {
        if (phase != PHASE_MEASURE) throw new IllegalStateException("A geometry update must be scheduled during layout");
        geometryUpdates.add(node);
    }

    void nodeAvailabilityChanged(UiNode node) {
        invalidateHover();
        if (focused != null && isSameOrDescendant(focused, node) && !isFocusable(focused)) setFocus(null, false);
        if ((!node.isEffectivelyVisible() || !node.inputEnabled()) && hoverPath.passesThrough(node)) hoverPath.set(null);
        if (capture != null && isSameOrDescendant(capture, node)
            && (!isCaptureValid(capture) || (activeDrag != null && capture.dragHandler(captureButton) != activeDrag))) clearCapture();
    }

    void nodeDetached(UiNode node) {
        themedLayouts.remove(node);
        visualNodes.remove(node);
        invalidateHover();
        if (focused == node) setFocus(null, false);
        if (pointerHover == node) {
            pointerHover = null;
            pointerHoverListener = null;
        }
        if (capture == node) clearCapture();
    }

    void addVisualNode(UiNode node) { visualNodes.add(node); }

    private void resetCapture() {
        UiNode previous = capture;
        capture = null;
        if (previous != null && previous.gcss != null) for (StylePart part : previous.gcss.handles.values()) part.captured(false);
        captureButton = -1;
        activeDrag = null;
        dragging = false;
        updateActive();
    }

    private void updateActive() {
        UiNode next = capture != null && isPressed(capture, hoverX, hoverY) ? capture : null;
        if (next == active) return;
        if (active != null) active.gcssState(GcssData.ACTIVE, false);
        active = next;
        if (active != null) active.gcssState(GcssData.ACTIVE, true);
    }

    private void clearCapture() {
        UiNode target = capture;
        int button = captureButton;
        UiNode.DragHandler drag = activeDrag;
        resetCapture();
        try {
            if (drag != null) drag.cancel();
        } finally {
            if (target != null) target.onMouseCancel(button);
        }
    }

    private void checkDispatch() {
        checkThread();
        if (phase != PHASE_IDLE) throw new IllegalStateException("UiRuntime entry points are not re-entrant");
    }

    private static boolean isFinite(double a, double b) {
        return Double.isFinite(a) && Double.isFinite(b);
    }

    private void updatePointer(double x, double y) {
        if (isFinite(x, y)) {
            if (hoverX != x || hoverY != y) invalidateHover();
            hoverX = x;
            hoverY = y;
        } else if (isFinite(hoverX, hoverY)) {
            hoverX = hoverY = Double.NaN;
            invalidateHover();
        }
        ensureGeometryReady();
    }

    void ensureGeometryReady() {
        if (!dirty && !boundsDirty && !hoverDirty) return;
        for (int pass = 0; ; pass++) {
            if (dirty || boundsDirty) resolveGeometry();
            if (!hoverDirty) return;
            hoverDirty = false;
            if (isFinite(hoverX, hoverY)) {
                UiNode target = pointerRoot(hoverX, hoverY);
                hoverDeepest = hitDeepest(target, hoverX, hoverY);
                hovered = interactiveTarget(hoverDeepest, hoverX, hoverY);
            }
            // A :hover rule can move its own target away and back. Allow one correction,
            // then keep the committed style until the pointer or geometry changes again.
            if (pass == 2) return;
            hoverPath.set(hoverDeepest);
            for (UiNode node : hoverPath.nodes) {
                node.updatePartPointer(true, node.geometry.localX(hoverX), node.geometry.localY(hoverY));
            }
            updateActive();
            if (!dirty && !boundsDirty && !hoverDirty) return;
        }
    }

    private void resolveGeometry() {
        int before = phase;
        try {
            for (int pass = 0; dirty || boundsDirty; pass++) {
                if (pass == 16) throw new IllegalStateException("Viewport updates did not converge");
                phase = PHASE_MEASURE;
                int width = viewport.width();
                int height = viewport.height();
                // Resolve after binding and overlay placement changes, before measuring any tree.
                if (dirty || themeDirty) {
                    for (UiNode node : themedLayouts) node.applyMetrics(themeFor(node).metrics());
                    themeDirty = false;
                }
                boolean relayout = dirty;
                if (relayout) {
                    root.layout.direction(root.direction());
                    computeLayout(root);
                    for (UiOverlay overlay : overlays) {
                        // Each overlay is a separate layout tree. Preserve the authored INHERIT style.
                        UiNode content = overlay.root;
                        content.layout.direction(content.direction());
                        computeLayout(content);
                    }
                }
                needsViewportClip = false;
                updateBounds(root, viewport.left(), viewport.top(), viewport, viewport, VisualGeometry.IDENTITY, relayout);
                List<UiOverlay> staleAnchors = null;
                List<UiNode> staleAnchorNodes = null;
                for (UiOverlay overlay : overlays) {
                    int x = overlay.x, y = overlay.y;
                    if (overlay.anchor != null) {
                        UiNode anchor = overlay.anchor;
                        UiRect anchorBounds = anchor.runtime == this && anchor.isEffectivelyVisible()
                            ? anchor.visibleBounds().intersect(viewport) : UiRect.EMPTY;
                        if (anchorBounds.isEmpty()) {
                            if (staleAnchors == null) {
                                staleAnchors = new ArrayList<>();
                                staleAnchorNodes = new ArrayList<>();
                            }
                            staleAnchors.add(overlay);
                            staleAnchorNodes.add(anchor);
                        } else {
                            Layout layout = overlay.root.layout.layout();
                            int contentWidth = Math.round(layout.width());
                            int contentHeight = Math.round(layout.height());
                            boolean below = UiOverlay.placeBelow(anchorBounds, contentHeight, viewport);
                            x = UiOverlay.positionX(anchorBounds, contentWidth, viewport, anchor.isRtl());
                            y = UiOverlay.positionY(anchorBounds, contentHeight, viewport, below);
                            overlay.x = x;
                            overlay.y = y;
                        }
                    } else if (overlay.clampToViewport) {
                        Layout layout = overlay.root.layout.layout();
                        x = Math.max(0, Math.min(x, width - Math.round(layout.width())));
                        y = Math.max(0, Math.min(y, height - Math.round(layout.height())));
                    } else if (overlay == hoverTooltip) {
                        Layout layout = overlay.root.layout.layout();
                        x = Math.max(0, Math.min(x, width - Math.round(layout.width())));
                        if (y + layout.height() > height) {
                            y = Math.max(0, y - 2 * TOOLTIP_CURSOR_OFFSET_Y - Math.round(layout.height()));
                        }
                    }
                    // Overlay x is physical. Cancel the layout engine's right alignment of RTL roots.
                    if (overlay.root.isRtl()) x -= Math.round(overlay.root.layout.layout().x());
                    updateBounds(overlay.root, viewport.left() + x, viewport.top() + y, viewport, viewport, VisualGeometry.IDENTITY, relayout);
                }
                paintOrderDirty = false;
                dirty = false;
                boundsDirty = false;
                phase = PHASE_GEOMETRY_UPDATE;
                for (int i = 0; i < geometryUpdates.size(); i++) geometryUpdates.get(i).onGeometryReady();
                geometryUpdates.clear();
                if (staleAnchors != null) {
                    for (int i = 0; i < staleAnchors.size(); i++) {
                        UiOverlay overlay = staleAnchors.get(i);
                        if (!overlay.closed && !overlay.exiting && overlay.anchor == staleAnchorNodes.get(i)) {
                            overlay.close();
                        }
                    }
                }
                if (!dirty && !boundsDirty) {
                    if (focused != null && !canFocus(focused)) setFocus(null, false);
                    if (capture != null && !isCaptureValid(capture)) clearCapture();
                }
            }
            invalidateHover();
        } catch (RuntimeException | Error failure) {
            dirty = true;
            boundsDirty = true;
            throw failure;
        } finally {
            geometryUpdates.clear();
            phase = before;
        }
    }

    private void computeLayout(UiNode node) {
        node.layout.computeLayout(AvailableSpace.available(viewport.width()), AvailableSpace.available(viewport.height()),
            LayoutOptions.SNAPPED);
    }

    private void updateBounds(UiNode node, int parentX, int parentY, UiRect inheritedClip, UiRect parentLocalClip,
                              VisualGeometry parentGeometry, boolean relayout) {
        Layout layout = node.layout.layout();
        int left = parentX + Math.round(layout.x());
        int top = parentY + Math.round(layout.y());
        int right = left + Math.round(layout.width()), bottom = top + Math.round(layout.height());
        UiRect old = node.bounds;
        if (old.left() != left || old.top() != top || old.right() != right || old.bottom() != bottom) {
            node.bounds = new UiRect(left, top, right, bottom);
        }
        boolean hidden = !node.isEffectivelyVisible();
        node.localGeometry = transforms && node.visuals != null
            ? VisualGeometry.local(node.bounds, node.visuals) : VisualGeometry.IDENTITY;
        node.geometry = parentGeometry.append(node.localGeometry);
        // Unlike display:none, visibility:hidden may be overridden by a descendant.
        node.screenClip = hidden || gcssHidden(node) ? UiRect.EMPTY : inheritedClip;
        UiRect localClip = node.geometry == parentGeometry ? parentLocalClip : node.geometry.localClip(inheritedClip);
        node.visibleBounds = node.screenClip.isEmpty() ? UiRect.EMPTY : node.bounds.intersect(localClip);
        if (!node.visibleBounds.isEmpty() && (node.geometry != VisualGeometry.IDENTITY || !viewport.contains(node.bounds))) {
            needsViewportClip = true;
        }
        // Panning and scrolling change geometry but cannot change sibling order.
        if (relayout || paintOrderDirty) updatePaintOrder(node, relayout);
        node.beforeChildBounds();
        UiRect clip = hidden ? UiRect.EMPTY : node.clipChildrenTo(localClip);
        node.childClip = hidden ? UiRect.EMPTY : clip == localClip ? inheritedClip
            : inheritedClip.intersect(node.geometry.screenRect(clip));
        if (!node.children.isEmpty()) {
            // Share the inverse projection until the clip or transform actually changes.
            UiRect childLocalClip = node.childClip == inheritedClip ? localClip : node.geometry.localClip(node.childClip);
            int childOriginX = left + node.childOriginOffsetX();
            int childOriginY = top + node.childOriginOffsetY();
            for (UiNode child : orderedChildren(node)) {
                updateBounds(child, childOriginX, childOriginY, node.childClip, childLocalClip, node.geometry, relayout);
            }
        }
        node.onAfterLayout();
    }

    private void renderTree(UiNode node, PaintCanvas canvas, UiTheme theme,
                            long frameTime, UiNode currentHover, double mouseX, double mouseY) {
        renderNode(node, canvas, viewport, theme, null, null, false, 1.0, frameTime, currentHover, mouseX, mouseY);
    }

    private void renderNode(
        UiNode node, PaintCanvas canvas, UiRect inheritedClip, UiTheme inheritedTheme,
        Integer inheritedTextColor, Boolean inheritedTextShadow, boolean disabledAncestor,
        double inheritedOpacity, long frameTime, UiNode currentHover, double mouseX, double mouseY
    ) {
        double alpha = opacityOf(node);
        if (alpha == 0.0 || (node.visibleBounds.isEmpty() && node.childClip.isEmpty())) return;
        double opacity = inheritedOpacity * alpha;
        boolean layered = alpha != 1.0 && canvas.supportsOpacityLayers();
        VisualGeometry g = node.localGeometry;
        boolean transformed = transforms && (g != VisualGeometry.IDENTITY || (!layered && alpha != 1.0));
        if (transformed) canvas.pushTransform(g.x, g.y, g.scale, layered ? 1.0 : alpha);
        try {
            if (layered) canvas.pushOpacityLayer(alpha);
            try {
                paintNode(node, canvas, inheritedClip, inheritedTheme, inheritedTextColor, inheritedTextShadow,
                    disabledAncestor, opacity, frameTime, currentHover, mouseX, mouseY);
            } finally {
                if (layered) canvas.popOpacityLayer();
            }
        } finally {
            if (transformed) canvas.popTransform();
        }
    }

    private static double opacityOf(UiNode node) {
        return node.visuals == null ? 1.0 : node.visuals.displayed.alpha();
    }

    private void paintNode(
        UiNode node, PaintCanvas canvas, UiRect inheritedClip, UiTheme inheritedTheme,
        Integer inheritedTextColor, Boolean inheritedTextShadow, boolean disabledAncestor,
        double opacity, long frameTime, UiNode currentHover, double mouseX, double mouseY
    ) {
        UiTheme theme = node.themeOverride != null ? node.themeOverride : inheritedTheme;
        boolean computed = node.gcss != null && node.gcss.base != null;
        Integer localTextColor = node.textColor(theme);
        Integer textColor = localTextColor != null || (computed && node.style.declares("color"))
            ? localTextColor : inheritedTextColor;
        boolean enabled = node.isEnabled();
        boolean disabledInTree = disabledAncestor || !enabled;
        int effectiveTextColor = textColor != null ? textColor
            : disabledInTree ? theme.disabledTextColor() : node.defaultTextColor(theme);
        Boolean localShadow = node.style.textShadow();
        Boolean shadow = localShadow != null || (computed && node.style.declares("text-shadow"))
            ? localShadow : inheritedTextShadow;
        boolean textShadow = shadow == null ? theme.textShadow() : shadow;

        PaintContext context = null;
        if (!node.visibleBounds.isEmpty()) {
            double tint = !transforms && opacity != 1.0 && !canvas.supportsOpacityLayers() ? opacity : 1.0;
            PaintCanvas local = node.geometry == VisualGeometry.IDENTITY && tint == 1.0
                ? canvas : new TransformedPaintCanvas(canvas, node.geometry, tint);
            context = new PaintContext(local, node, node.bounds, node.visibleBounds,
                currentHover == node && enabled, focused == node && enabled, isPressed(node, mouseX, mouseY),
                !enabled, node.geometry.localX(mouseX), node.geometry.localY(mouseY),
                effectiveTextColor, textShadow, frameTime, theme, opacity, focused == node && enabled && showFocus);
            node.paintAsPart(context);
            node.paintUnderlay(context);
        }
        UiRect childClip = node.childClip;
        if (!childClip.isEmpty() && node.paintChildren()) {
            boolean clipped = !childClip.equals(inheritedClip);
            if (clipped) canvas.pushClip(childClip.left(), childClip.top(), childClip.right(), childClip.bottom());
            try {
                for (UiNode child : orderedChildren(node)) {
                    if (canvas.interceptsSubtree(child)) {
                        canvas.paintSubtree(child, () -> renderNode(child, canvas, childClip, theme, textColor,
                            shadow, disabledInTree, opacity, frameTime, currentHover, mouseX, mouseY));
                    } else {
                        renderNode(child, canvas, childClip, theme, textColor, shadow, disabledInTree,
                            opacity, frameTime, currentHover, mouseX, mouseY);
                    }
                }
            } finally {
                if (clipped) canvas.popClip();
            }
        }
        if (context != null) {
            node.paintOverlay(context);
            CustomPainter overlay = theme.overlayPainter(node.styleType());
            if (node.overlayPainter != null || overlay != null) {
                context.paintClipped(node.visibleBounds, node.overlayPainter, overlay, null);
            }
        }
    }

    private static boolean interceptsHit(UiNode node, double x, double y) {
        return node.isEnabled() && node.containsPointer(x, y)
            && node.interceptsPointer(node.geometry.localX(x), node.geometry.localY(y));
    }

    private static boolean gcssHidden(UiNode node) {
        return "hidden".equals(node.style.property("visibility", String.class));
    }

    private static boolean acceptsPointer(UiNode node) {
        return !gcssHidden(node) && !"none".equals(node.style.property("pointer-events", String.class));
    }

    private static CursorShape resolveCursor(UiNode target, double x, double y) {
        for (UiNode node = target; node != null; node = node.parent) {
            if (!node.containsPointer(x, y) || !acceptsPointer(node)) continue;
            boolean interactive = node.isInteractiveHit() || node.hasPointerAction() || interceptsHit(node, x, y);
            CursorShape gcss = node.style.property("cursor", CursorShape.class);
            if (!node.isEnabled()) {
                if (gcss != null) return gcss;
                if (interactive || node.cursor != null || (node.cursorResolver != null
                        && node.cursorResolver.resolve(node.localX(x), node.localY(y)) != null)) return CursorShape.DISABLED;
                continue;
            }
            if (node.cursorResolver != null) {
                CursorShape dynamic = node.cursorResolver.resolve(node.localX(x), node.localY(y));
                if (dynamic != null) return dynamic;
            }
            if (node.cursor != null) return node.cursor;
            if (gcss != null) return gcss;
            if (interactive) return node.defaultCursor(node.localX(x), node.localY(y));
            if (node.style.declares("cursor")) return CursorShape.DEFAULT;
        }
        return CursorShape.DEFAULT;
    }

    // Dispatch, hover, cursor and public hit tests follow the same topmost branch. A
    // passive sibling only lets hits through when its pointer-events disables targeting.
    private static UiNode interactiveTarget(UiNode target, double x, double y) {
        for (UiNode node = target; node != null; node = node.parent) {
            if (node.isEnabled() && node.containsPointer(x, y) && acceptsPointer(node)
                    && (node.isInteractiveHit() || node.hasPointerAction() || interceptsHit(node, x, y))) return node;
        }
        return null;
    }

    private UiNode hitDeepest(UiNode node, double x, double y) {
        return findDeepest(node, x, y, true);
    }

    private UiNode findDeepest(UiNode node, double x, double y, boolean forInput) {
        if (!node.isEffectivelyVisible() || (forInput && !node.inputEnabled())) return null;
        boolean eligible = !forInput || acceptsPointer(node);
        if (forInput && eligible && interceptsHit(node, x, y)) return node;
        if ((!forInput || node.allowsChildInput()) && node.childClip.contains(x, y)) {
            List<UiNode> children = orderedChildren(node);
            for (int i = children.size() - 1; i >= 0; i--) {
                UiNode childHit = findDeepest(children.get(i), x, y, forInput);
                if (childHit != null) return childHit;
            }
        }
        return eligible && node.containsPointer(x, y) ? node : null;
    }

    private List<UiNode> focusOrder(UiOverlay modal) {
        List<UiNode> focusables = new ArrayList<>();
        if (modal == null) collectFocusables(root, focusables);
        boolean inFocusScope = modal == null;
        for (UiOverlay overlay : overlays) {
            if (overlay == modal) inFocusScope = true;
            if (inFocusScope && overlay.interactive && !overlay.exiting) collectFocusables(overlay.root, focusables);
        }
        return focusables;
    }

    boolean moveRadioFocus(Radio<?> current, int step) {
        List<UiNode> order = focusOrder(topModal());
        int start = order.indexOf(current);
        if (start < 0) return false;
        for (int i = 1; i <= order.size(); i++) {
            UiNode node = order.get(Math.floorMod(start + step * i, order.size()));
            if (node instanceof Radio<?> radio && radio.selection() == current.selection()) {
                setFocus(radio, true);
                radio.selectFromUser();
                return true;
            }
        }
        return false;
    }

    private boolean moveFocus(boolean backwards) {
        UiOverlay modal = topModal();
        List<UiNode> focusables = focusOrder(modal);
        if (focusables.isEmpty()) { setFocus(null, false); return false; }
        // A shared selection contributes one Tab stop, even across different containers.
        var stops = new IdentityHashMap<State<?>, Radio<?>>(2);
        for (UiNode node : focusables) {
            if (node instanceof Radio<?> radio) {
                if (radio.checked()) stops.put(radio.selection(), radio);
                else stops.putIfAbsent(radio.selection(), radio);
            }
        }
        if (!stops.isEmpty()) {
            focusables.removeIf(node -> node instanceof Radio<?> radio && stops.get(radio.selection()) != radio);
        }
        UiNode current = navigationTarget(focused);
        if (current instanceof Radio<?> radio) current = stops.get(radio.selection());
        int index = focusables.indexOf(current);
        // Both handles are Tab stops, but share one layout node and one pointer capture.
        if (index >= 0 && current instanceof RangeSlider range && range.tabWithin(backwards)) {
            setFocus(current, true);
            return true;
        }
        int next = index + (backwards ? -1 : 1);
        if (index < 0 || next < 0 || next == focusables.size()) {
            if (index >= 0 && modal == null && !host.wrapTabFocus()) return false;
            next = backwards ? focusables.size() - 1 : 0;
        }
        UiNode target = focusables.get(next);
        if (target instanceof RangeSlider range) range.enterFromTab(backwards);
        setFocus(target, true);
        return true;
    }

    private void collectFocusables(UiNode node, List<UiNode> result) {
        if (!node.isEffectivelyVisible() || !node.inputEnabled()) return;
        if (isFocusable(node) && navigationTarget(node) == node) result.add(node);
        if (!node.allowsChildInput()) return;
        for (UiNode child : node.children) collectFocusables(child, result);
    }

    private static UiNode navigationTarget(UiNode node) {
        return node == null || node.parent == null ? node : node.parent.navigationTargetFor(node);
    }

    boolean isFocusable(UiNode node) { return node.isFocusableNode() && isInteractiveValid(node); }
    private boolean canFocus(UiNode node) { return isFocusable(node) && inFocusScope(node); }

    private boolean inFocusScope(UiNode node) {
        UiOverlay modal = topModal();
        for (int i = overlays.size() - 1; i >= 0; i--) {
            UiOverlay overlay = overlays.get(i);
            if (overlay.interactive && !overlay.exiting && isSameOrDescendant(node, overlay.root)) return true;
            if (overlay == modal) break;
        }
        return modal == null && isSameOrDescendant(node, root);
    }

    private UiOverlay topModal() {
        for (int i = overlays.size() - 1; i >= 0; i--) {
            UiOverlay overlay = overlays.get(i);
            if (overlay.modal && !overlay.exiting) return overlay;
        }
        return null;
    }

    private UiOverlay topInteractiveLayer() {
        for (int i = overlays.size() - 1; i >= 0; i--) {
            UiOverlay overlay = overlays.get(i);
            if (overlay.interactive && !overlay.exiting) return overlay;
        }
        return null;
    }

    private UiNode pointerRoot(double x, double y) {
        for (int i = overlays.size() - 1; i >= 0; i--) {
            UiOverlay overlay = overlays.get(i);
            if (overlay.exiting) continue;
            if (overlay.modal || (overlay.interactive && hitDeepest(overlay.root, x, y) != null)) return overlay.root;
        }
        return root;
    }

    UiNode hoveredChild(UiNode parent) {
        for (int i = hoverPath.nodes.size() - 1; i >= 0; i--) {
            UiNode node = hoverPath.nodes.get(i);
            if (node.parent == parent) return node;
            if (node == parent) break;
        }
        return null;
    }

    // Parent links are already severed when a child is unbound. Retain each path so
    // that the old ancestors can be cleared without scanning the rest of the tree.
    private static final class GcssPath {
        private final int bit;
        private final List<UiNode> nodes = new ArrayList<>();

        GcssPath(int bit) { this.bit = bit; }

        private UiNode leaf() { return nodes.isEmpty() ? null : nodes.get(nodes.size() - 1); }

        boolean passesThrough(UiNode root) {
            return isSameOrDescendant(leaf(), root);
        }

        void set(UiNode target) {
            if (leaf() != target) truncate(install(target));
        }

        private int install(UiNode node) {
            if (node == null) return 0;
            int depth = install(node.parent);
            if (depth == nodes.size() || nodes.get(depth) != node) {
                truncate(depth);
                nodes.add(node);
                node.gcssState(bit, true);
            }
            return depth + 1;
        }

        private void truncate(int size) {
            while (nodes.size() > size) {
                UiNode removed = nodes.remove(nodes.size() - 1);
                if (bit == GcssData.HOVER) removed.updatePartPointer(false, 0, 0);
                removed.gcssState(bit, false);
            }
        }
    }

    void invalidateHover() {
        hovered = null;
        hoverDeepest = null;
        hoverDirty = true;
    }

    private UiNode pointerHoverAt(double x, double y) {
        UiNode node = hoverDeepest;
        while (node != null && (node.hoverListener == null || !node.isEnabled() || !acceptsPointer(node)
                || !node.containsPointer(x, y))) {
            node = node.parent;
        }
        return node;
    }

    private void updatePointerHover(double x, double y) {
        UiNode next = pointerHoverAt(x, y);
        Consumer<Boolean> listener = next == null ? null : next.hoverListener;
        if (next == pointerHover && listener == pointerHoverListener) return;
        int before = phase;
        if (phase == PHASE_IDLE) phase = PHASE_UPDATE;
        try {
            if (pointerHoverListener != null) {
                Consumer<Boolean> previous = pointerHoverListener;
                pointerHover = null;
                pointerHoverListener = null;
                previous.accept(false);
                if (closed) return;
                ensureGeometryReady();
                next = pointerHoverAt(x, y);
                listener = next == null ? null : next.hoverListener;
            }
            pointerHover = next;
            pointerHoverListener = listener;
            if (listener != null) listener.accept(true);
        } finally {
            phase = before;
        }
    }

    private void trackTooltip(long now) {
        UiNode anchor = hoverDeepest;
        while (anchor != null && ((anchor.tooltip == null && anchor.tooltipPainter == null) || !acceptsPointer(anchor))) {
            anchor = anchor.parent;
        }
        Object content = anchor == null ? null : anchor.tooltip != null ? anchor.tooltip : anchor.tooltipPainter;
        if (anchor == tooltipAnchor && content == tooltipContent) return;
        if (hoverTooltip != null) hoverTooltip.close();
        hoverTooltip = null;
        tooltipAnchor = anchor;
        tooltipContent = content;
        tooltipSince = now;
    }

    private TooltipPainter updateHoverTooltip(double x, double y, long now) {
        phase = PHASE_UPDATE;
        try {
            trackTooltip(now);
            if (tooltipAnchor == null || now - tooltipSince < tooltipAnchor.tooltipDelayNanos) {
                if (hoverTooltip != null) {
                    hoverTooltip.close();
                    hoverTooltip = null;
                }
                return null;
            }
            if (tooltipAnchor.tooltipPainter != null) return tooltipAnchor.tooltipPainter;
            int tipX = (int) (x - viewport.left()) + 8;
            int tipY = (int) (y - viewport.top()) + TOOLTIP_CURSOR_OFFSET_Y;
            if (hoverTooltip != null) hoverTooltip.moveTo(tipX, tipY);
            else {
                hoverTooltip = showTooltip(tooltipAnchor.tooltip.get(), tipX, tipY);
                hoverTooltip.themeOwner = tooltipAnchor;
            }
            return null;
        } finally {
            phase = PHASE_IDLE;
        }
    }

    private boolean isCaptureValid(UiNode node) {
        return acceptsPointer(node) && isInteractiveValid(node);
    }

    private boolean isInteractiveValid(UiNode node) {
        return node.isEnabled() && node.isEffectivelyVisible() && node.isInputEnabledInTree()
            && !node.visibleBounds().isEmpty();
    }

    static boolean isSameOrDescendant(UiNode candidate, UiNode ancestor) {
        for (UiNode cur = candidate; cur != null; cur = cur.parent) {
            if (cur == ancestor) return true;
        }
        return false;
    }

    private static List<UiNode> orderedChildren(UiNode node) {
        return node.paintOrder == null ? node.children : node.paintOrder;
    }

    // Each retained subtree is a stacking context. Layout order breaks z-index ties;
    // only allocate a separate list when the natural order actually needs to change.
    private static void updatePaintOrder(UiNode node, boolean relayout) {
        if (relayout) node.paintOrder = null;
        List<UiNode> children = orderedChildren(node);
        for (int i = 1; i < children.size(); i++) {
            if (comparePaintOrder(children.get(i - 1), children.get(i)) > 0) {
                if (node.paintOrder == null) node.paintOrder = new ArrayList<>(children);
                node.paintOrder.sort(UiRuntime::comparePaintOrder);
                return;
            }
        }
    }

    private static int comparePaintOrder(UiNode a, UiNode b) {
        Integer left = a.style.property("z-index", Integer.class);
        Integer right = b.style.property("z-index", Integer.class);
        int byZ = Integer.compare(left == null ? 0 : left, right == null ? 0 : right);
        return byZ != 0 ? byZ : Integer.compare(a.layout.layout().order(), b.layout.layout().order());
    }

    private static void invalidateMetrics(UiNode node) {
        node.onInvalidateTextMetrics();
        for (UiNode child : node.children) invalidateMetrics(child);
    }
}
