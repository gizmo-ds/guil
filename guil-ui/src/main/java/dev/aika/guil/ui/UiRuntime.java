package dev.aika.guil.ui;

import dev.aika.guil.Direction;
import dev.aika.guil.Layout;

import java.util.ArrayList;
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
    private final List<UiNode> geometryUpdates = new ArrayList<>();
    private Direction defaultDirection;
    private UiTheme theme;
    private UiRect viewport;
    private boolean dirty = true;
    private boolean boundsDirty = true;
    private boolean closed;
    private int phase = PHASE_IDLE;
    private UiNode focused;
    private boolean showFocus;
    private UiNode capture;
    private int captureButton = -1;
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
    private boolean transforms;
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
            Throwable failure = capture != null && isSameOrDescendant(capture, node)
                ? cleanup(null, this::clearCapture) : null;
            rethrow(cleanup(failure, node::unbindTree));
        });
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
        if (focused != null && isSameOrDescendant(focused, overlay.root)) focused = null;
        if (!closed && restoreFocus && overlay.previousFocus != null && overlay.previousFocus.runtime == this
            && canFocus(overlay.previousFocus)) {
            focused = overlay.previousFocus;
            showFocus = overlay.previousFocusVisible;
        }
        invalidateHover();
        if (capture != null && isSameOrDescendant(capture, overlay.root)) clearCapture();
    }

    public UiTheme theme() { checkThread(); return theme; }

    public void theme(UiTheme theme) {
        checkOverlayMutation();
        UiTheme previous = this.theme;
        this.theme = Objects.requireNonNull(theme, "theme must not be null");
        if (!previous.metrics().equals(theme.metrics())) themeChanged();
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
        if (node == null) { focused = null; return true; }
        ensureGeometryReady();
        if (node.runtime != this || !canFocus(node)) return false;
        focused = node;
        showFocus = focusVisible;
        return true;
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
    boolean reveal(UiNode node, ScrollView boundary) {
        checkUserMutation();
        // Virtual row builders run before the current geometry pass has committed its window.
        if (phase == PHASE_GEOMETRY_UPDATE || !isMounted(node)) return false;
        ensureGeometryReady();
        if (!isMounted(node) || node.bounds.isEmpty()) return false;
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
            if (!(parent instanceof ScrollView view)) continue;
            if (!view.revealChild(node, boundary)) return false;
            ensureGeometryReady();
            // Geometry callbacks may recycle a virtual row or close an anchored layer.
            if (node.runtime != this || !isSameOrDescendant(node, view)) return false;
            if (view == boundary) return view.containsVisiblePart(node);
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
        if (resized) { markLayoutDirty(); clearCapture(); }
        else markBoundsDirty();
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
        CursorShape shape = resolveCursor(pointerRoot(x, y), x, y);
        return shape != null ? shape : CursorShape.DEFAULT;
    }

    /** Reports whether an interactive control or layer blocks pointer input at this position. */
    public boolean capturesPointerAt(double x, double y) {
        checkThread();
        if (closed || !isFinite(x, y)) return false;
        if (phase == PHASE_IDLE) ensureGeometryReady();
        return pointerRoot(x, y) != root || hitInteractive(root, x, y) != null;
    }

    /** Reports whether a modal blocks keyboard input that the host cannot map to a {@link UiKey}. */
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
        ensureGeometryReady();
        updatePointerHover(mouseX, mouseY);
        if (closed) return;
        ensureGeometryReady();
        UiNode currentHover = hoverAt(mouseX, mouseY);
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
                currentHover = hoverAt(mouseX, mouseY);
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
                        double alpha = (overlay.backdrop >>> 24) * (transforms && overlay.root.visuals != null
                            ? overlay.root.visuals.displayed.alpha() : 1.0);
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

    private void advanceAnimations(long frameTime) {
        phase = PHASE_UPDATE;
        try {
            scope.advanceAnimations(frameTime);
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

    private void publishVisual(UiNode node) {
        if (node.visuals.publish() && transforms) markBoundsDirty();
    }

    private boolean isPressed(UiNode node, double x, double y) {
        return capture == node && node.isEnabled() && node.containsPointer(x, y);
    }

    /** Dispatches a pointer press. Button {@code 0} is the primary button. */
    public boolean mouseDown(double x, double y, int button) {
        checkDispatch();
        if (closed || !isFinite(x, y)) return false;
        ensureGeometryReady();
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
            for (UiNode node = hitInteractive(pointerRoot, x, y); node != null && node.runtime == this && topModal() == modal; node = node.parent) {
                if (node.isEnabled() && node.isInputEnabledInTree()
                    && (node.onMouseDown(node.geometry.localX(x), node.geometry.localY(y), button)
                        || node.acceptsPointerButton(button))) {
                    if (node.runtime == this && node.isInputEnabledInTree() && inFocusScope(node)) {
                        if (activeDrag != null) {
                            clearCapture();
                            if (closed || node.runtime != this || !isInteractiveValid(node) || !inFocusScope(node)) return true;
                        }
                        capture = node;
                        dragging = false;
                        captureButton = button;
                        if (canFocus(node)) {
                            focused = node;
                            showFocus = false;
                        }
                    }
                    return true;
                }
            }
            if (button == 0 && topModal() == modal) { focused = null; clearCapture(); }
            return pointerRoot != root || topModal() != null;
        } finally {
            phase = PHASE_IDLE;
        }
    }

    /** Releases a pointer capture; controls decide activation based on whether release occurred in bounds. */
    public boolean mouseUp(double x, double y, int button) {
        checkDispatch();
        if (closed) return false;
        if (button == 0 && dismissingWithPointer) { dismissingWithPointer = false; return true; }
        ensureGeometryReady();
        if (capture == null || button != captureButton) return pointerRoot(x, y) != root;
        phase = PHASE_INPUT;
        try {
            UiNode target = capture;
            UiNode.DragHandler drag = activeDrag;
            boolean inside = drag == null && target.containsPointer(x, y);
            double localX = target.geometry.localX(x), localY = target.geometry.localY(y);
            boolean validDrop = drag != null && isFinite(x, y);
            UiNode drop = validDrop ? hitDeepest(pointerRoot(x, y), x, y) : null;
            resetCapture();
            boolean handled;
            try {
                handled = target.onMouseUp(localX, localY, button, inside);
            } catch (RuntimeException | Error failure) {
                if (drag != null) cleanup(failure, drag::cancel);
                throw failure;
            }
            if (validDrop) drag.end(x, y, drop);
            else if (drag != null) drag.cancel();
            if (!handled && inside && target.runtime == this && target.isEnabled() && target.isInputEnabledInTree()) {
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
        ensureGeometryReady();
        phase = PHASE_INPUT;
        try {
            updatePointerHover(x, y);
            if (closed) return false;
            ensureGeometryReady();
            trackTooltip(x, y, nanoTime());
            UiNode pointerRoot = pointerRoot(x, y);
            UiNode currentHover = hoverAt(x, y);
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
        ensureGeometryReady();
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
                activeDrag = handler;
                dragging = true;
                try { handler.drag(localX, localY, dx, dy); }
                catch (RuntimeException | Error failure) {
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
        ensureGeometryReady();
        phase = PHASE_INPUT;
        try {
            UiNode pointerRoot = pointerRoot(x, y);
            for (UiNode cur = hitDeepest(pointerRoot, x, y); cur != null; cur = cur.parent) {
                if (cur.isEnabled() && cur.isScrollable() && cur.isInputEnabledInTree()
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

    /** Dispatches a key when Shift is the only modifier tracked by the host. */
    public boolean keyDown(UiKey key, boolean shift) { return keyDown(key, shift ? KeyModifiers.SHIFT : 0); }

    /** Handles Tab traversal and dispatches semantic keys with a {@link KeyModifiers} bitmask (0 for none). */
    public boolean keyDown(UiKey key, int modifiers) {
        checkDispatch();
        Objects.requireNonNull(key, "key must not be null");
        if (closed) return false;
        ensureGeometryReady();
        phase = PHASE_INPUT;
        try {
            if (key == UiKey.ESCAPE && activeDrag != null && activeDrag.cancelOnEscape()) {
                clearCapture();
                return true;
            }
            if (key == UiKey.TAB) return moveFocus((modifiers & KeyModifiers.SHIFT) != 0) || topModal() != null;
            boolean wasModal = topModal() != null;
            UiOverlay layerBefore = key == UiKey.ESCAPE ? topInteractiveLayer() : null;
            UiNode target = focused;
            if (target != null && canFocus(target) && target.onKeyDown(key, modifiers)) {
                // A modal may swallow unhandled keys or restore another control during dispatch.
                if (focused == target) {
                    switch (key) {
                        case LEFT, RIGHT, UP, DOWN, HOME, END, PAGE_UP, PAGE_DOWN -> showFocus = true;
                        default -> { }
                    }
                }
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
        focused = null;
        clearCapture();
    }

    /** Releases retained listeners and executes registered cleanup callbacks once. */
    @Override
    public void close() {
        checkThread();
        if (closed) return;
        checkUserMutation();
        closed = true;
        focused = null;
        Throwable failure = cleanup(null, this::clearCapture);
        hovered = null;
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

    /** Schedules {@link UiNode#onGeometryReady()} after layout publishes usable bounds. */
    void afterGeometry(UiNode node) {
        if (phase != PHASE_MEASURE) throw new IllegalStateException("A geometry update must be scheduled during layout");
        geometryUpdates.add(node);
    }

    void nodeAvailabilityChanged(UiNode node) {
        invalidateHover();
        if (focused != null && isSameOrDescendant(focused, node) && !isFocusable(focused)) focused = null;
        if (capture != null && isSameOrDescendant(capture, node)
            && (!isInteractiveValid(capture) || (activeDrag != null && capture.dragHandler(captureButton) != activeDrag))) clearCapture();
        if (hovered != null && isSameOrDescendant(hovered, node) && !isInteractiveValid(hovered)) hovered = null;
    }

    void nodeDetached(UiNode node) {
        themedLayouts.remove(node);
        visualNodes.remove(node);
        invalidateHover();
        if (focused == node) focused = null;
        if (hovered == node) hovered = null;
        if (pointerHover == node) {
            pointerHover = null;
            pointerHoverListener = null;
        }
        if (capture == node) clearCapture();
    }

    void addVisualNode(UiNode node) { visualNodes.add(node); }

    private void resetCapture() { capture = null; captureButton = -1; activeDrag = null; dragging = false; }

    private void clearCapture() {
        UiNode.DragHandler drag = activeDrag;
        resetCapture();
        if (drag != null) drag.cancel();
    }

    private void checkDispatch() {
        checkThread();
        if (phase != PHASE_IDLE) throw new IllegalStateException("UiRuntime entry points are not re-entrant");
    }

    private static boolean isFinite(double a, double b) {
        return Double.isFinite(a) && Double.isFinite(b);
    }

    private void ensureGeometryReady() {
        if (!dirty && !boundsDirty) return;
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
                    root.layout.computeLayout(width, height);
                    for (UiOverlay overlay : overlays) {
                        // Each overlay is a separate layout tree. Preserve the authored INHERIT style.
                        UiNode content = overlay.root;
                        content.layout.direction(content.direction());
                        content.layout.computeLayout(width, height);
                    }
                }
                needsViewportClip = false;
                updateBounds(root, viewport.left(), viewport.top(), viewport, VisualGeometry.IDENTITY, relayout);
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
                    updateBounds(overlay.root, viewport.left() + x, viewport.top() + y, viewport, VisualGeometry.IDENTITY, relayout);
                }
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
            }
            if (focused != null && !canFocus(focused)) focused = null;
            if (capture != null && !isInteractiveValid(capture)) clearCapture();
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

    private void updateBounds(UiNode node, int parentX, int parentY, UiRect inheritedClip,
                              VisualGeometry parentGeometry, boolean relayout) {
        Layout layout = node.layout.layout();
        int left = parentX + Math.round(layout.x());
        int top = parentY + Math.round(layout.y());
        node.bounds = new UiRect(left, top, left + Math.round(layout.width()), top + Math.round(layout.height()));
        boolean hidden = !node.isEffectivelyVisible();
        node.localGeometry = transforms && node.visuals != null
            ? VisualGeometry.local(node.bounds, node.visuals) : VisualGeometry.IDENTITY;
        node.geometry = parentGeometry.append(node.localGeometry);
        node.screenClip = hidden ? UiRect.EMPTY : inheritedClip;
        UiRect localClip = node.geometry.localClip(node.screenClip);
        node.visibleBounds = hidden ? UiRect.EMPTY : node.bounds.intersect(localClip);
        if (!node.visibleBounds.isEmpty() && (node.geometry != VisualGeometry.IDENTITY || !viewport.contains(node.bounds))) {
            needsViewportClip = true;
        }
        if (relayout) node.paintOrder = sortedChildren(node.children);
        node.beforeChildBounds();
        node.childClip = hidden ? UiRect.EMPTY
            : node.screenClip.intersect(node.geometry.screenRect(node.clipChildrenTo(localClip)));
        int childOriginX = left + node.childOriginOffsetX();
        int childOriginY = top + node.childOriginOffsetY();
        for (UiNode child : orderedChildren(node)) {
            updateBounds(child, childOriginX, childOriginY, node.childClip, node.geometry, relayout);
        }
        node.onAfterLayout();
    }

    private void renderTree(UiNode node, PaintCanvas canvas, UiTheme theme,
                            long frameTime, UiNode currentHover, double mouseX, double mouseY) {
        renderNode(node, canvas, viewport, theme, null, null, null, false, 1.0, frameTime, currentHover, mouseX, mouseY);
    }

    private void renderNode(
        UiNode node, PaintCanvas canvas, UiRect inheritedClip, UiTheme inheritedTheme,
        Integer inheritedTextColor, Integer inheritedDisabledTextColor, Boolean inheritedTextShadow, boolean disabledAncestor,
        double inheritedOpacity, long frameTime, UiNode currentHover, double mouseX, double mouseY
    ) {
        double alpha = transforms && node.visuals != null ? node.visuals.displayed.alpha() : 1.0;
        if (alpha == 0.0) return;
        double opacity = inheritedOpacity * alpha;
        UiTheme theme = node.themeOverride != null ? node.themeOverride : inheritedTheme;
        Integer localTextColor = node.textColor(theme);
        Integer textColor = localTextColor != null ? localTextColor : inheritedTextColor;
        boolean enabled = node.isEnabled();
        boolean disabledInTree = disabledAncestor || !enabled;
        Integer disabledTextColor = enabled ? inheritedDisabledTextColor : node.style.disabledTextColor();
        int effectiveTextColor = disabledInTree
            ? (disabledTextColor != null ? disabledTextColor : theme.disabledTextColor())
            : (textColor != null ? textColor : node.defaultTextColor(theme));
        Boolean localShadow = node.style.textShadow();
        Boolean shadow = localShadow != null ? localShadow : inheritedTextShadow;
        boolean textShadow = shadow == null ? theme.textShadow() : shadow;

        PaintContext context = new PaintContext(
            node.geometry == VisualGeometry.IDENTITY ? canvas : new TransformedPaintCanvas(canvas, node.geometry),
            node, node.bounds, node.visibleBounds,
            currentHover == node && enabled,
            focused == node && enabled,
            isPressed(node, mouseX, mouseY),
            !enabled,
            node.geometry.localX(mouseX), node.geometry.localY(mouseY),
            effectiveTextColor, textShadow, frameTime, theme, opacity,
            focused == node && enabled && showFocus
        );

        VisualGeometry g = node.localGeometry;
        boolean transformed = transforms && (g != VisualGeometry.IDENTITY || alpha != 1.0);
        if (transformed) canvas.pushTransform(g.x, g.y, g.scale, alpha);
        try {
            node.paintSelf(context);
            UiRect childClip = node.childClip;
            if (!childClip.isEmpty()) {
                boolean clipped = !childClip.equals(inheritedClip);
                if (clipped) canvas.pushClip(childClip.left(), childClip.top(), childClip.right(), childClip.bottom());
                try {
                    for (UiNode child : orderedChildren(node)) {
                        if (canvas.interceptsSubtree(child)) {
                            canvas.paintSubtree(child, () -> renderNode(child, canvas, childClip, theme, textColor,
                                disabledTextColor, shadow, disabledInTree, opacity, frameTime, currentHover, mouseX, mouseY));
                        } else {
                            renderNode(child, canvas, childClip, theme, textColor, disabledTextColor, shadow, disabledInTree,
                                opacity, frameTime, currentHover, mouseX, mouseY);
                        }
                    }
                } finally {
                    if (clipped) canvas.popClip();
                }
            }
            node.paintOverlay(context);
        } finally {
            if (transformed) canvas.popTransform();
        }
    }

    private static boolean interceptsHit(UiNode node, double x, double y) {
        return node.isEnabled() && node.containsPointer(x, y)
            && node.interceptsPointer(node.geometry.localX(x), node.geometry.localY(y));
    }

    private CursorShape resolveCursor(UiNode node, double x, double y) {
        if (!node.isEffectivelyVisible() || !node.inputEnabled()) return null;
        if (interceptsHit(node, x, y)) {
            CursorShape shape = nodeCursor(node, x, y, true);
            return shape != null ? shape : CursorShape.DEFAULT;
        }
        if (node.childClip.contains(x, y)) {
            List<UiNode> children = orderedChildren(node);
            for (int i = children.size() - 1; i >= 0; i--) {
                CursorShape child = resolveCursor(children.get(i), x, y);
                if (child != null) return child;
            }
        }
        if (!node.containsPointer(x, y)) return null;
        boolean interactive = node.isInteractiveHit() || node.hasPointerAction();
        if (!interactive && node.cursor == null && node.cursorResolver == null) return null;
        if (!node.isEnabled()) {
            if (interactive || node.cursor != null) return CursorShape.DISABLED;
            return nodeCursor(node, x, y, false) == null ? null : CursorShape.DISABLED;
        }
        CursorShape shape = nodeCursor(node, x, y, interactive);
        return shape != null ? shape : (interactive ? CursorShape.DEFAULT : null);
    }

    private static CursorShape nodeCursor(UiNode node, double x, double y, boolean interactive) {
        if (node.cursorResolver != null) {
            CursorShape dynamic = node.cursorResolver.resolve(node.localX(x), node.localY(y));
            if (dynamic != null) return dynamic;
        }
        if (node.cursor != null) return node.cursor;
        return interactive ? node.defaultCursor(node.localX(x), node.localY(y)) : null;
    }

    private UiNode hitInteractive(UiNode node, double x, double y) {
        if (!node.isEffectivelyVisible() || !node.inputEnabled()) return null;
        if (interceptsHit(node, x, y)) return node;
        if (node.childClip.contains(x, y)) {
            List<UiNode> children = orderedChildren(node);
            for (int i = children.size() - 1; i >= 0; i--) {
                UiNode childHit = hitInteractive(children.get(i), x, y);
                if (childHit != null) return childHit;
            }
        }
        boolean candidate = node.isInteractiveHit() || node.hasPointerAction();
        return candidate && node.isEnabled() && node.containsPointer(x, y) ? node : null;
    }

    private UiNode hitDeepest(UiNode node, double x, double y) {
        return findDeepest(node, x, y, true);
    }

    private UiNode findDeepest(UiNode node, double x, double y, boolean forInput) {
        if (!node.isEffectivelyVisible() || (forInput && !node.inputEnabled())) return null;
        if (forInput && interceptsHit(node, x, y)) return node;
        if (node.childClip.contains(x, y)) {
            List<UiNode> children = orderedChildren(node);
            for (int i = children.size() - 1; i >= 0; i--) {
                UiNode childHit = findDeepest(children.get(i), x, y, forInput);
                if (childHit != null) return childHit;
            }
        }
        return node.containsPointer(x, y) ? node : null;
    }

    private boolean moveFocus(boolean backwards) {
        List<UiNode> focusables = new ArrayList<>();
        UiOverlay modal = topModal();
        if (modal == null) collectFocusables(root, focusables);
        boolean inFocusScope = modal == null;
        for (UiOverlay overlay : overlays) {
            if (overlay == modal) inFocusScope = true;
            if (inFocusScope && overlay.interactive && !overlay.exiting) collectFocusables(overlay.root, focusables);
        }
        if (focusables.isEmpty()) { focused = null; return false; }
        showFocus = true;
        int index = focusables.indexOf(focused);
        focused = focusables.get(index < 0 ? (backwards ? focusables.size() - 1 : 0) : Math.floorMod(index + (backwards ? -1 : 1), focusables.size()));
        return true;
    }

    private void collectFocusables(UiNode node, List<UiNode> result) {
        if (!node.isEffectivelyVisible() || !node.inputEnabled()) return;
        if (isFocusable(node)) result.add(node);
        for (UiNode child : node.children) collectFocusables(child, result);
    }

    private boolean isFocusable(UiNode node) { return node.isFocusableNode() && isInteractiveValid(node); }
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

    private UiNode hoverAt(double x, double y) {
        if (!isFinite(x, y)) {
            invalidateHover();
        } else if (x != hoverX || y != hoverY) {
            UiNode targetRoot = pointerRoot(x, y);
            hovered = hitInteractive(targetRoot, x, y);
            hoverDeepest = hitDeepest(targetRoot, x, y);
            hoverX = x;
            hoverY = y;
        }
        return hovered;
    }

    void invalidateHover() {
        hovered = null;
        hoverDeepest = null;
        hoverX = Double.NaN;
        hoverY = Double.NaN;
    }

    private UiNode pointerHoverAt(double x, double y) {
        hoverAt(x, y);
        UiNode node = hoverDeepest;
        while (node != null && (node.hoverListener == null || !node.isEnabled() || !node.containsPointer(x, y))) {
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

    private void trackTooltip(double x, double y, long now) {
        hoverAt(x, y);
        UiNode anchor = hoverDeepest;
        while (anchor != null && anchor.tooltip == null && anchor.tooltipPainter == null) anchor = anchor.parent;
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
            trackTooltip(x, y, now);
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

    private boolean isInteractiveValid(UiNode node) {
        return node.isEnabled() && node.isEffectivelyVisible() && node.isInputEnabledInTree()
            && !node.visibleBounds().isEmpty();
    }

    private static boolean isSameOrDescendant(UiNode candidate, UiNode ancestor) {
        for (UiNode cur = candidate; cur != null; cur = cur.parent) {
            if (cur == ancestor) return true;
        }
        return false;
    }

    private static List<UiNode> orderedChildren(UiNode node) {
        return node.paintOrder == null ? node.children : node.paintOrder;
    }

    private static List<UiNode> sortedChildren(List<UiNode> children) {
        int prev = Integer.MIN_VALUE;
        for (int i = 0; i < children.size(); i++) {
            int order = children.get(i).layout.layout().order();
            if (order < prev) {
                List<UiNode> ordered = new ArrayList<>(children);
                for (int a = 1; a < ordered.size(); a++) {
                    UiNode key = ordered.get(a);
                    int keyOrd = key.layout.layout().order();
                    int b = a - 1;
                    while (b >= 0 && ordered.get(b).layout.layout().order() > keyOrd) {
                        ordered.set(b + 1, ordered.get(b));
                        b--;
                    }
                    ordered.set(b + 1, key);
                }
                return ordered;
            }
            prev = order;
        }
        return null;
    }

    private static void invalidateMetrics(UiNode node) {
        node.onInvalidateTextMetrics();
        for (UiNode child : node.children) invalidateMetrics(child);
    }
}
