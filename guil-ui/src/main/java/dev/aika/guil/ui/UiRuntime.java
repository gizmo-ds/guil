package dev.aika.guil.ui;

import dev.aika.guil.Layout;
import dev.aika.guil.ui.animation.Presence;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;

/** Single-threaded retained UI runtime with cached layout, paint, focus, scroll, and pointer capture. */
public final class UiRuntime implements AutoCloseable {
    private static final long TOOLTIP_DELAY_NANOS = 500_000_000L;
    private static final int TOOLTIP_CURSOR_OFFSET_Y = 12;
    private enum Phase { IDLE, MEASURE, UPDATE, PAINT, INPUT }

    private final Thread ownerThread = Thread.currentThread();
    private final UiHost host;
    private final TextMeasurer textMeasurer;
    private final RuntimeScope scope;
    private final UiNode root;
    private final List<UiOverlay> overlays = new ArrayList<>();
    private final Set<UiNode> visualNodes = new LinkedHashSet<>();
    private final List<Runnable> geometryUpdates = new ArrayList<>();
    private UiTheme theme;
    private UiRect viewport;
    private boolean dirty = true;
    private boolean boundsDirty = true;
    private boolean closed;
    private Phase phase = Phase.IDLE;
    private UiNode focused;
    private UiNode capture;
    private int captureButton = -1;
    private boolean dismissingWithPointer;
    private UiNode hovered;
    private UiNode hoverDeepest;
    private double hoverX = Double.NaN;
    private double hoverY = Double.NaN;
    private boolean needsViewportClip;
    private boolean transforms;
    private UiNode tooltipAnchor;
    private Supplier<UiNode> tooltipContent;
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
        textMeasurer = Objects.requireNonNull(host.textMeasurer(), "UiHost.textMeasurer() must not return null");
        theme = Objects.requireNonNull(host.theme(), "UiHost.theme() must not return null");
        scope = new RuntimeScope(this);
        UiNode mounted;
        try {
            mounted = Objects.requireNonNull(element.mount(scope), "Element.mount() returned null");
            scope.finishMount();
            root = mounted;
            mounted.bind(this);
            ensureGeometryReady();
        } catch (RuntimeException | Error failure) {
            try {
                scope.dispose();
            } catch (RuntimeException | Error cleanupFailure) {
                failure.addSuppressed(cleanupFailure);
            }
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
        checkUserMutation();
        ensureOpen();
        scope.batch(Objects.requireNonNull(action, "action must not be null"));
    }

    /** Opens a viewport-relative layer that intercepts pointer input over its bounds. */
    public UiOverlay showOverlay(UiNode content, int x, int y) {
        return addOverlay(content, x, y, false, true);
    }

    /** Opens an input-transparent layer, for example a tooltip anchored to a hovered control. */
    public UiOverlay showTooltip(UiNode content, int x, int y) {
        return addOverlay(content, x, y, false, false);
    }

    /** Opens a layer which traps focus and blocks input to layers beneath it. */
    public UiOverlay showModal(UiNode content, int x, int y) {
        return addOverlay(content, x, y, true, true);
    }

    /** Creates a reusable modal with optional enter and exit animations. Initially closed. */
    public AnimatedOverlay animatedModal(Supplier<UiNode> content, int x, int y, Presence presence) {
        checkUserMutation();
        ensureOpen();
        return new AnimatedOverlay(this, content, x, y, presence);
    }

    void checkOverlayMutation() {
        checkUserMutation();
        ensureOpen();
    }

    void setOverlayExiting(UiOverlay overlay, boolean exiting) {
        if (exiting) {
            boolean restoreFocus = overlay == topModal();
            overlay.exiting = true;
            releaseOverlayInput(overlay, restoreFocus);
        } else {
            overlay.previousFocus = focused;
            overlay.exiting = false;
            overlays.remove(overlay);
            overlays.add(overlay);
            clearFocus();
        }
        invalidateHover();
    }

    private UiOverlay addOverlay(UiNode content, int x, int y, boolean modal, boolean interactive) {
        checkUserMutation();
        ensureOpen();
        Objects.requireNonNull(content, "overlay content must not be null");
        if (content.parent != null || content.runtime != null) {
            throw new IllegalArgumentException("Overlay content must be a detached UI tree");
        }
        UiOverlay overlay = new UiOverlay(this, content, x, y, modal, interactive, focused);
        try {
            content.bind(this);
        } catch (RuntimeException | Error failure) {
            content.unbind();
            throw failure;
        }
        overlays.add(overlay);
        if (modal) clearFocus();
        markLayoutDirty();
        return overlay;
    }

    void removeOverlay(UiOverlay overlay) {
        checkUserMutation();
        if (overlay.closed) return;
        boolean restoreFocus = overlay == topModal()
            || (focused != null && isSameOrDescendant(focused, overlay.root));
        overlay.closed = true;
        overlays.remove(overlay);
        if (!overlay.exiting) releaseOverlayInput(overlay, restoreFocus);
        overlay.root.unbind();
        markBoundsDirty();
        overlay.notifyClosed();
    }

    private void releaseOverlayInput(UiOverlay overlay, boolean restoreFocus) {
        for (UiOverlay other : overlays) {
            if (other.previousFocus != null && isSameOrDescendant(other.previousFocus, overlay.root)) {
                other.previousFocus = overlay.previousFocus;
            }
        }
        if (focused != null && isSameOrDescendant(focused, overlay.root)) focused = null;
        if (capture != null && isSameOrDescendant(capture, overlay.root)) {
            capture = null;
            captureButton = -1;
        }
        if (!closed && restoreFocus && overlay.previousFocus != null && overlay.previousFocus.runtime == this
            && canFocus(overlay.previousFocus)) {
            focused = overlay.previousFocus;
        }
        invalidateHover();
    }

    public UiTheme theme() {
        checkThread();
        return theme;
    }

    public void theme(UiTheme theme) {
        checkUserMutation();
        ensureOpen();
        this.theme = Objects.requireNonNull(theme, "theme must not be null");
    }

    public UiNode root() {
        checkThread();
        return root;
    }

    public UiNode focused() {
        checkThread();
        return focused;
    }

    /** Focuses a visible, enabled control in the active focus scope. Null only clears keyboard focus. */
    public boolean focus(UiNode node) {
        checkUserMutation();
        ensureOpen();
        if (node == null) {
            focused = null;
            return true;
        }
        if (phase == Phase.IDLE) ensureGeometryReady();
        // If we're mid-event (e.g., a button click that opened a modal), ensure geometry
        // so the new node's bounds are computed before checking if it's focusable.
        if (phase != Phase.IDLE) ensureGeometryReady();
        if (node.runtime != this || !canFocus(node)) return false;
        focused = node;
        return true;
    }

    public UiRect viewport() {
        checkThread();
        return viewport;
    }

    /** Updates the viewport constraint and cancels pointer capture against stale bounds. */
    public void resize(int width, int height) {
        setViewport(viewport.left(), viewport.top(), width, height);
    }

    /** Moves or resizes the viewport. Only a size change invalidates layout and cancels pointer capture. */
    public void setViewport(int x, int y, int width, int height) {
        checkUserMutation();
        ensureOpen();
        UiRect next = viewportRect(x, y, width, height);
        if (viewport.equals(next)) return;
        boolean resized = viewport.width() != width || viewport.height() != height;
        viewport = next;
        if (resized) {
            markLayoutDirty();
            capture = null;
            captureButton = -1;
        } else {
            markBoundsDirty();
        }
    }

    private static UiRect viewportRect(int x, int y, int width, int height) {
        if (width < 0 || height < 0) throw new IllegalArgumentException("viewport dimensions must be non-negative");
        return new UiRect(x, y, Math.addExact(x, width), Math.addExact(y, height));
    }

    /** Returns the deepest visible node at this position, including tooltips and skipping input-disabled subtrees. */
    public UiNode hitTest(double x, double y) {
        checkThread();
        if (closed || !Double.isFinite(x) || !Double.isFinite(y)) return null;
        if (phase == Phase.IDLE) ensureGeometryReady();
        for (int i = overlays.size() - 1; i >= 0; i--) {
            UiOverlay overlay = overlays.get(i);
            if (overlay.exiting) continue;
            UiNode hit = hitDeepest(overlay.root, x, y);
            if (hit != null) return hit;
        }
        return hitDeepest(root, x, y);
    }

    /** Reports whether an interactive control or layer blocks pointer input at this position. */
    public boolean capturesPointerAt(double x, double y) {
        checkThread();
        if (closed || !Double.isFinite(x) || !Double.isFinite(y)) return false;
        if (phase == Phase.IDLE) ensureGeometryReady();
        UiNode target = pointerRoot(x, y);
        return target != root || hitInteractive(root, x, y) != null;
    }

    /** Invalidates all retained text measurements after a host font or scale change. */
    public void invalidateTextMetrics() {
        checkUserMutation();
        ensureOpen();
        invalidateMetrics(root);
        for (UiOverlay overlay : overlays) invalidateMetrics(overlay.root);
        dirty = true;
        boundsDirty = true;
    }

    /** Paints the last committed tree, recomputing layout only when dirty. */
    public void render(PaintCanvas canvas) {
        render(canvas, Double.NaN, Double.NaN);
    }

    /** Paints the scene with a cursor in host logical coordinates. */
    public void render(PaintCanvas canvas, double mouseX, double mouseY) {
        checkThread();
        ensureIdleDispatch();
        Objects.requireNonNull(canvas, "canvas must not be null");
        if (closed) return;
        boolean supportsTransforms = canvas.supportsTransforms();
        if (transforms != supportsTransforms) {
            transforms = supportsTransforms;
            markBoundsDirty();
        }
        long frameTime = nanoTime();
        advanceAnimations(frameTime);
        if (closed) return;
        ensureGeometryReady();
        UiNode currentHover = hoverAt(mouseX, mouseY);
        for (UiNode node : visualNodes) {
            node.visuals.resolve(node, theme, currentHover == node, isPressed(node, mouseX, mouseY),
                focused == node, frameTime);
            publishVisual(node);
        }
        ensureGeometryReady();
        updateHoverTooltip(mouseX, mouseY);
        ensureGeometryReady();
        phase = Phase.PAINT;
        try {
            if (viewport.isEmpty()) return;
            if (needsViewportClip) canvas.pushClip(viewport.left(), viewport.top(), viewport.right(), viewport.bottom());
            try {
                currentHover = hoverAt(mouseX, mouseY);
                renderNode(root, canvas, viewport, theme.textColor(), null, theme.textShadow(), 1.0, frameTime,
                    currentHover, mouseX, mouseY);
                for (UiOverlay overlay : overlays) {
                    renderNode(overlay.root, canvas, viewport, theme.textColor(), null, theme.textShadow(), 1.0,
                        frameTime, currentHover, mouseX, mouseY);
                }
            } finally {
                if (needsViewportClip) canvas.popClip();
            }
        } finally {
            phase = Phase.IDLE;
        }
    }

    private void advanceAnimations(long frameTime) {
        phase = Phase.UPDATE;
        try {
            scope.advanceAnimations(frameTime);
            for (int i = overlays.size() - 1; i >= 0; i--) {
                UiOverlay overlay = overlays.get(i);
                if (overlay.animation != null) overlay.animation.advance(frameTime);
            }
            for (UiNode node : visualNodes) {
                node.visuals.advance(frameTime);
                publishVisual(node);
            }
        } finally {
            phase = Phase.IDLE;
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
        checkThread();
        ensureIdleDispatch();
        if (closed || !Double.isFinite(x) || !Double.isFinite(y)) return false;
        ensureGeometryReady();
        phase = Phase.INPUT;
        try {
            UiNode pointerRoot = pointerRoot(x, y);
            if (button == 0) dismissingWithPointer = false;
            UiOverlay modal = topModal();
            // The backdrop starts outside the modal's geometry, even if its content is inactive.
            if (button == 0 && modal != null && modal.dismissOnBackdropClick && pointerRoot == modal.root
                && findDeepest(pointerRoot, x, y, false) == null) {
                dismissingWithPointer = true;
                modal.close();
                return true;
            }
            UiNode target = hitInteractive(pointerRoot, x, y);
            for (UiNode node = target; node != null && node.runtime == this && topModal() == modal; node = node.parent) {
                if (node.isEnabled() && node.isInputEnabledInTree()
                    && node.onMouseDown(node.geometry.localX(x), node.geometry.localY(y), button)) {
                    if (node.runtime == this && node.isInputEnabledInTree() && inFocusScope(node)) {
                        capture = node;
                        captureButton = button;
                        if (canFocus(node)) focused = node;
                    }
                    return true;
                }
            }
            if (button == 0 && topModal() == modal) {
                focused = null;
                capture = null;
                captureButton = -1;
            }
            return pointerRoot != root || topModal() != null;
        } finally {
            phase = Phase.IDLE;
        }
    }

    /** Releases a pointer capture; controls decide activation based on whether release occurred in bounds. */
    public boolean mouseUp(double x, double y, int button) {
        checkThread();
        ensureIdleDispatch();
        if (closed) return false;
        if (button == 0 && dismissingWithPointer) {
            dismissingWithPointer = false;
            return true;
        }
        ensureGeometryReady();
        if (capture == null || button != captureButton) return pointerRoot(x, y) != root;
        phase = Phase.INPUT;
        try {
            UiNode target = capture;
            capture = null;
            captureButton = -1;
            target.onMouseUp(target.geometry.localX(x), target.geometry.localY(y), button, target.containsPointer(x, y));
            return true;
        } finally {
            phase = Phase.IDLE;
        }
    }

    /** Updates hover tracking and forwards pointer movement to the captured or hovered node. */
    public boolean mouseMove(double x, double y) {
        checkThread();
        ensureIdleDispatch();
        if (closed || !Double.isFinite(x) || !Double.isFinite(y)) return false;
        ensureGeometryReady();
        phase = Phase.INPUT;
        try {
            UiNode pointerRoot = pointerRoot(x, y);
            UiNode currentHover = hoverAt(x, y);
            if (capture != null && capture.isEnabled()) {
                boolean blockedByOverlay = pointerRoot != root || !isSameOrDescendant(capture, root);
                return capture.onMouseMove(capture.geometry.localX(x), capture.geometry.localY(y)) || blockedByOverlay;
            }
            return (currentHover != null && currentHover.onMouseMove(currentHover.geometry.localX(x), currentHover.geometry.localY(y)))
                || pointerRoot != root || topModal() != null;
        } finally {
            phase = Phase.IDLE;
        }
    }

    /** Forwards pointer drag deltas to the currently captured node. */
    public boolean mouseDrag(double x, double y, int button, double deltaX, double deltaY) {
        checkThread();
        ensureIdleDispatch();
        if (closed || !Double.isFinite(x) || !Double.isFinite(y)
            || !Double.isFinite(deltaX) || !Double.isFinite(deltaY)) {
            return false;
        }
        if (button == 0 && dismissingWithPointer) return true;
        ensureGeometryReady();
        if (capture == null || button != captureButton) return pointerRoot(x, y) != root;
        phase = Phase.INPUT;
        try {
            boolean blockedByOverlay = !isSameOrDescendant(capture, root) || pointerRoot(x, y) != root;
            VisualGeometry geometry = capture.geometry;
            return (capture.isEnabled() && capture.onMouseDrag(geometry.localX(x), geometry.localY(y), button,
                deltaX / geometry.scale(), deltaY / geometry.scale()))
                || blockedByOverlay;
        } finally {
            phase = Phase.IDLE;
        }
    }

    /** Dispatches wheel scroll deltas to the deepest hit node under {@code (x, y)}, bubbling up ancestors. */
    public boolean mouseScroll(double x, double y, double deltaX, double deltaY) {
        checkThread();
        ensureIdleDispatch();
        if (closed || !Double.isFinite(x) || !Double.isFinite(y)
            || !Double.isFinite(deltaX) || !Double.isFinite(deltaY)) {
            return false;
        }
        ensureGeometryReady();
        phase = Phase.INPUT;
        try {
            UiNode pointerRoot = pointerRoot(x, y);
            UiNode cur = hitDeepest(pointerRoot, x, y);
            while (cur != null) {
                if (cur.isEnabled() && cur.isScrollable() && cur.isInputEnabledInTree()
                    && cur.onMouseScroll(cur.geometry.localX(x), cur.geometry.localY(y), deltaX, deltaY)) {
                    return true;
                }
                cur = cur.parent;
            }
            return pointerRoot != root;
        } finally {
            phase = Phase.IDLE;
        }
    }

    /** Handles Tab focus traversal and forwards semantic key events to the focused control. */
    public boolean keyDown(UiKey key, boolean shift) {
        return keyDown(key, shift ? KeyModifiers.SHIFT : 0);
    }

    /** Dispatches a semantic key with a {@link KeyModifiers} bitmask. */
    public boolean keyDown(UiKey key, int modifiers) {
        checkThread();
        ensureIdleDispatch();
        Objects.requireNonNull(key, "key must not be null");
        if (closed) return false;
        ensureGeometryReady();
        phase = Phase.INPUT;
        try {
            if (key == UiKey.TAB) return moveFocus((modifiers & KeyModifiers.SHIFT) != 0) || topModal() != null;
            UiOverlay modal = topModal();
            if (focused != null && canFocus(focused) && focused.onKeyDown(key, modifiers)) return true;
            if (modal != null && modal == topModal() && key == UiKey.ESCAPE && modal.dismissOnEscape) modal.close();
            return modal != null || topModal() != null;
        } finally {
            phase = Phase.IDLE;
        }
    }

    /** Forwards typed character input to the currently focused control. */
    public boolean charTyped(char codePoint) {
        return charTyped((int) codePoint);
    }

    /** Forwards a Unicode code point to the focused control. */
    public boolean charTyped(int codePoint) {
        checkThread();
        ensureIdleDispatch();
        if (closed || !Character.isValidCodePoint(codePoint)
            || (codePoint >= Character.MIN_SURROGATE && codePoint <= Character.MAX_SURROGATE)) return false;
        ensureGeometryReady();
        phase = Phase.INPUT;
        try {
            return (focused != null && canFocus(focused) && focused.onCharTyped(codePoint)) || topModal() != null;
        } finally {
            phase = Phase.IDLE;
        }
    }

    /** Clears keyboard focus and pointer capture. */
    public void clearFocus() {
        checkUserMutation();
        ensureOpen();
        focused = null;
        capture = null;
        captureButton = -1;
    }

    /** Releases retained listeners and executes registered cleanup callbacks once. */
    @Override
    public void close() {
        checkThread();
        if (closed) return;
        checkUserMutation();
        closed = true;
        focused = null;
        capture = null;
        captureButton = -1;
        hovered = null;
        Throwable failure = null;
        while (!overlays.isEmpty()) {
            try {
                removeOverlay(overlays.get(overlays.size() - 1));
            } catch (RuntimeException | Error error) {
                if (failure == null) failure = error;
                else failure.addSuppressed(error);
            }
        }
        try {
            scope.dispose();
        } catch (RuntimeException | Error error) {
            if (failure == null) failure = error;
            else failure.addSuppressed(error);
        }
        visualNodes.clear();
        if (failure instanceof RuntimeException runtimeException) throw runtimeException;
        if (failure instanceof Error error) throw error;
    }

    void checkThread() {
        if (Thread.currentThread() != ownerThread) {
            throw new IllegalStateException("UiRuntime must only be used from its mounting thread");
        }
    }

    void checkStateAccess() { checkThread(); }

    void checkUserMutation() {
        checkThread();
        if (phase == Phase.MEASURE || phase == Phase.PAINT) {
            throw new IllegalStateException("UI mutation is not allowed during measure or render");
        }
    }

    void markLayoutDirty() {
        checkThread();
        dirty = true;
        boundsDirty = true;
    }

    void markBoundsDirty() {
        checkThread();
        boundsDirty = true;
    }

    /** Runs an internal viewport update after layout has published usable bounds. */
    void afterGeometry(Runnable update) {
        if (phase != Phase.MEASURE) throw new IllegalStateException("A geometry update must be scheduled during layout");
        geometryUpdates.add(update);
    }

    void nodeAvailabilityChanged(UiNode node) {
        invalidateHover();
        if (focused != null && isSameOrDescendant(focused, node) && !isFocusable(focused)) {
            focused = null;
        }
        if (capture != null && isSameOrDescendant(capture, node) && !isInteractiveValid(capture)) {
            capture = null;
            captureButton = -1;
        }
        if (hovered != null && isSameOrDescendant(hovered, node) && !isInteractiveValid(hovered)) {
            hovered = null;
        }
    }

    void nodeDetached(UiNode node) {
        visualNodes.remove(node);
        invalidateHover();
        if (focused == node) focused = null;
        if (capture == node) {
            capture = null;
            captureButton = -1;
        }
        if (hovered == node) hovered = null;
    }

    void addVisualNode(UiNode node) {
        visualNodes.add(node);
    }

    private void ensureOpen() {
        if (closed) throw new IllegalStateException("UiRuntime is closed");
    }

    private void ensureIdleDispatch() {
        if (phase != Phase.IDLE) throw new IllegalStateException("UiRuntime entry points are not re-entrant");
    }

    private void ensureGeometryReady() {
        if (!dirty && !boundsDirty) return;
        Phase before = phase;
        try {
            for (int pass = 0; dirty || boundsDirty; pass++) {
                if (pass == 16) throw new IllegalStateException("Viewport updates did not converge");
                phase = Phase.MEASURE;
                int width = viewport.width();
                int height = viewport.height();
                boolean relayout = dirty;
                if (relayout) {
                    root.layout.computeLayout(width, height);
                    for (UiOverlay overlay : overlays) overlay.root.layout.computeLayout(width, height);
                }
                needsViewportClip = false;
                updateBounds(root, viewport.left(), viewport.top(), viewport, VisualGeometry.IDENTITY, relayout);
                for (UiOverlay overlay : overlays) {
                    int x = overlay.x;
                    int y = overlay.y;
                    if (overlay == hoverTooltip) {
                        Layout layout = overlay.root.layout.layout();
                        x = Math.max(0, Math.min(x, width - Math.round(layout.width())));
                        if (y + layout.height() > height) {
                            y = Math.max(0, y - 2 * TOOLTIP_CURSOR_OFFSET_Y - Math.round(layout.height()));
                        }
                    }
                    updateBounds(overlay.root, viewport.left() + x, viewport.top() + y, viewport,
                        VisualGeometry.IDENTITY, relayout);
                }
                dirty = false;
                boundsDirty = false;
                phase = Phase.UPDATE;
                for (Runnable update : geometryUpdates) update.run();
                geometryUpdates.clear();
            }
            if (focused != null && !canFocus(focused)) focused = null;
            if (capture != null && !isInteractiveValid(capture)) {
                capture = null;
                captureButton = -1;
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

    private void updateBounds(UiNode node, int parentX, int parentY, UiRect inheritedClip,
                              VisualGeometry parentGeometry, boolean relayout) {
        Layout layout = node.layout.layout();
        int left = parentX + Math.round(layout.x());
        int top = parentY + Math.round(layout.y());
        int right = left + Math.round(layout.width());
        int bottom = top + Math.round(layout.height());
        node.bounds = new UiRect(left, top, right, bottom);
        boolean hidden = !node.isEffectivelyVisible();
        node.localGeometry = transforms && node.visuals != null
            ? VisualGeometry.local(node.bounds, node.visuals.displayed) : VisualGeometry.IDENTITY;
        node.geometry = parentGeometry.append(node.localGeometry);
        node.screenClip = hidden ? UiRect.EMPTY : inheritedClip;
        UiRect localClip = node.geometry.localClip(node.screenClip);
        node.visibleBounds = hidden ? UiRect.EMPTY : node.bounds.intersect(localClip);
        if (!node.visibleBounds.isEmpty()
            && (node.geometry != VisualGeometry.IDENTITY || !viewport.contains(node.bounds))) {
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

    private void renderNode(
        UiNode node,
        PaintCanvas canvas,
        UiRect inheritedClip,
        int inheritedTextColor,
        Integer inheritedDisabledTextColor,
        boolean inheritedTextShadow,
        double inheritedOpacity,
        long frameTime,
        UiNode currentHover,
        double mouseX,
        double mouseY
    ) {
        double alpha = transforms && node.visuals != null ? node.visuals.displayed.alpha() : 1.0;
        if (alpha == 0.0) return;
        double opacity = inheritedOpacity * alpha;
        UiRect visible = node.visibleBounds;
        int textColor = node.style.textColor() == null ? inheritedTextColor : node.style.textColor();
        Integer disabledTextColor = inheritedDisabledTextColor;
        if (!node.isEnabled()) {
            disabledTextColor = node.style.disabledTextColor() != null
                ? node.style.disabledTextColor()
                : theme.disabledTextColor();
        }
        int effectiveTextColor = disabledTextColor != null ? disabledTextColor : textColor;
        Boolean shadow = node.style.textShadow();
        boolean textShadow = shadow == null ? inheritedTextShadow : shadow;

        boolean isHovered = currentHover == node && node.isEnabled();
        boolean isFocused = focused == node && node.isEnabled();
        boolean isPressed = isPressed(node, mouseX, mouseY);
        PaintContext context = new PaintContext(
            node.geometry == VisualGeometry.IDENTITY ? canvas : new TransformedPaintCanvas(canvas, node.geometry),
            node,
            node.bounds,
            visible,
            isHovered,
            isFocused,
            isPressed,
            !node.isEnabled(),
            node.geometry.localX(mouseX),
            node.geometry.localY(mouseY),
            effectiveTextColor,
            textShadow,
            frameTime,
            theme,
            opacity
        );

        VisualGeometry geometry = node.localGeometry;
        boolean transformed = transforms && (geometry != VisualGeometry.IDENTITY || alpha != 1.0);
        if (transformed) canvas.pushTransform(geometry.x(), geometry.y(), geometry.scale(), alpha);
        try {
            node.paintSelf(context);
            UiRect childClip = node.childClip;
            if (!childClip.isEmpty()) {
                boolean clipped = !childClip.equals(inheritedClip);
                if (clipped) canvas.pushClip(childClip.left(), childClip.top(), childClip.right(), childClip.bottom());
                try {
                    for (UiNode child : orderedChildren(node)) {
                        renderNode(child, canvas, childClip, textColor, disabledTextColor, textShadow, opacity, frameTime,
                            currentHover, mouseX, mouseY);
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

    private UiNode hitInteractive(UiNode node, double x, double y) {
        if (!node.isEffectivelyVisible() || !node.inputEnabled()) return null;
        if (node.isEnabled() && node.containsPointer(x, y)
            && node.interceptsPointer(node.geometry.localX(x), node.geometry.localY(y))) return node;
        if (node.childClip.contains(x, y)) {
            List<UiNode> children = orderedChildren(node);
            for (int i = children.size() - 1; i >= 0; i--) {
                UiNode childHit = hitInteractive(children.get(i), x, y);
                if (childHit != null) return childHit;
            }
        }
        return node.isInteractiveHit() && node.isEnabled() && node.containsPointer(x, y) ? node : null;
    }

    private UiNode hitDeepest(UiNode node, double x, double y) {
        return findDeepest(node, x, y, true);
    }

    private UiNode findDeepest(UiNode node, double x, double y, boolean forInput) {
        if (!node.isEffectivelyVisible() || (forInput && !node.inputEnabled())) return null;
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
        if (focusables.isEmpty()) {
            focused = null;
            return false;
        }
        int index = focusables.indexOf(focused);
        int next;
        if (index < 0) next = backwards ? focusables.size() - 1 : 0;
        else next = Math.floorMod(index + (backwards ? -1 : 1), focusables.size());
        focused = focusables.get(next);
        return true;
    }

    private void collectFocusables(UiNode node, List<UiNode> result) {
        if (!node.isEffectivelyVisible() || !node.inputEnabled()) return;
        if (isFocusable(node)) result.add(node);
        for (UiNode child : node.children) collectFocusables(child, result);
    }

    private boolean isFocusable(UiNode node) {
        return node.isFocusableNode()
            && isInteractiveValid(node);
    }

    private boolean canFocus(UiNode node) {
        return isFocusable(node) && inFocusScope(node);
    }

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

    private UiNode pointerRoot(double x, double y) {
        for (int i = overlays.size() - 1; i >= 0; i--) {
            UiOverlay overlay = overlays.get(i);
            if (overlay.exiting) continue;
            if (overlay.modal || (overlay.interactive && hitDeepest(overlay.root, x, y) != null)) return overlay.root;
        }
        return root;
    }

    private UiNode hoverAt(double x, double y) {
        if (!Double.isFinite(x) || !Double.isFinite(y)) {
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

    private void invalidateHover() {
        hovered = null;
        hoverDeepest = null;
        hoverX = Double.NaN;
        hoverY = Double.NaN;
    }

    private void updateHoverTooltip(double x, double y) {
        hoverAt(x, y);
        UiNode anchor = hoverDeepest;
        while (anchor != null && anchor.tooltip == null) anchor = anchor.parent;
        Supplier<UiNode> content = anchor == null ? null : anchor.tooltip;
        phase = Phase.UPDATE;
        try {
            if (anchor != tooltipAnchor || content != tooltipContent) {
                if (hoverTooltip != null) hoverTooltip.close();
                hoverTooltip = null;
                tooltipAnchor = anchor;
                tooltipContent = content;
                tooltipSince = nanoTime();
            }
            if (anchor == null) return;
            int tipX = (int) (x - viewport.left()) + 8;
            int tipY = (int) (y - viewport.top()) + TOOLTIP_CURSOR_OFFSET_Y;
            if (hoverTooltip != null) {
                hoverTooltip.moveTo(tipX, tipY);
            } else if (nanoTime() - tooltipSince >= TOOLTIP_DELAY_NANOS) {
                hoverTooltip = showTooltip(content.get(), tipX, tipY);
            }
        } finally {
            phase = Phase.IDLE;
        }
    }

    private boolean isInteractiveValid(UiNode node) {
        return node.isEnabled()
            && node.isEffectivelyVisible()
            && node.isInputEnabledInTree()
            && !node.visibleBounds().isEmpty();
    }

    private static boolean isSameOrDescendant(UiNode candidate, UiNode ancestor) {
        UiNode cur = candidate;
        while (cur != null) {
            if (cur == ancestor) return true;
            cur = cur.parent;
        }
        return false;
    }

    private static List<UiNode> orderedChildren(UiNode node) {
        return node.paintOrder == null ? node.children : node.paintOrder;
    }

    private static List<UiNode> sortedChildren(List<UiNode> children) {
        int previousOrder = Integer.MIN_VALUE;
        for (UiNode child : children) {
            int order = child.layout.layout().order();
            if (order < previousOrder) {
                List<UiNode> ordered = new ArrayList<>(children);
                ordered.sort(Comparator.comparingInt(item -> item.layout.layout().order()));
                return ordered;
            }
            previousOrder = order;
        }
        return null;
    }

    private static void invalidateMetrics(UiNode node) {
        node.onInvalidateTextMetrics();
        for (UiNode child : node.children) invalidateMetrics(child);
    }
}
