package dev.aika.guil.ui;

import dev.aika.guil.Layout;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** Single-threaded retained UI runtime with cached layout, paint, focus, scroll, and pointer capture. */
public final class UiRuntime implements AutoCloseable {
    private enum Phase { IDLE, MEASURE, PAINT, INPUT }

    private final Thread ownerThread = Thread.currentThread();
    private final TextMeasurer textMeasurer;
    private final RuntimeScope scope;
    private final UiNode root;
    private UiTheme theme;
    private int width;
    private int height;
    private boolean dirty = true;
    private boolean boundsDirty = true;
    private boolean closed;
    private Phase phase = Phase.IDLE;
    private UiNode focused;
    private UiNode capture;
    private int captureButton = -1;
    private UiNode hovered;

    /** Mounts and lays out {@code element} at the given logical viewport size. */
    public UiRuntime(Element element, UiHost host, int width, int height) {
        Objects.requireNonNull(element, "root element must not be null");
        Objects.requireNonNull(host, "host must not be null");
        if (width < 0 || height < 0) throw new IllegalArgumentException("viewport dimensions must be non-negative");
        textMeasurer = Objects.requireNonNull(host.textMeasurer(), "UiHost.textMeasurer() must not return null");
        theme = Objects.requireNonNull(host.theme(), "UiHost.theme() must not return null");
        this.width = width;
        this.height = height;
        scope = new RuntimeScope(this);
        UiNode mounted;
        try {
            mounted = Objects.requireNonNull(element.mount(scope), "Element.mount() returned null");
            scope.finishMount();
            mounted.bind(this);
            root = mounted;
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

    /** Returns the active {@link UiTheme}. */
    public UiTheme theme() {
        checkThread();
        return theme;
    }

    /** Replaces the active {@link UiTheme}. */
    public void theme(UiTheme theme) {
        checkThread();
        ensureOpen();
        checkUserMutation();
        this.theme = Objects.requireNonNull(theme, "theme must not be null");
    }

    /** Returns the mounted root {@link UiNode}. */
    public UiNode root() {
        checkThread();
        return root;
    }

    /** Returns the currently focused {@link UiNode}, or {@code null} if none is focused. */
    public UiNode focused() {
        checkThread();
        return focused;
    }

    /** Updates the viewport constraint and cancels pointer capture against stale bounds. */
    public void resize(int width, int height) {
        checkThread();
        ensureOpen();
        checkUserMutation();
        if (width < 0 || height < 0) throw new IllegalArgumentException("viewport dimensions must be non-negative");
        if (this.width == width && this.height == height) return;
        this.width = width;
        this.height = height;
        dirty = true;
        boundsDirty = true;
        capture = null;
        captureButton = -1;
    }

    /** Invalidates all retained text measurements after a host font or scale change. */
    public void invalidateTextMetrics() {
        checkThread();
        ensureOpen();
        checkUserMutation();
        walk(root, UiNode::onInvalidateTextMetrics);
        dirty = true;
        boundsDirty = true;
    }

    /** Paints the last committed tree, recomputing layout only when dirty. */
    public void render(PaintCanvas canvas, double mouseX, double mouseY) {
        checkThread();
        ensureIdleDispatch();
        Objects.requireNonNull(canvas, "canvas must not be null");
        if (closed) return;
        ensureGeometryReady();
        phase = Phase.PAINT;
        try {
            UiRect viewport = new UiRect(0, 0, width, height);
            if (!viewport.isEmpty()) {
                canvas.pushClip(viewport.left(), viewport.top(), viewport.right(), viewport.bottom());
                try {
                    UiNode currentHover = Double.isFinite(mouseX) && Double.isFinite(mouseY)
                        ? hitInteractive(root, mouseX, mouseY)
                        : null;
                    hovered = currentHover;
                    renderNode(root, canvas, viewport, theme.textColor(), null, currentHover, mouseX, mouseY);
                } finally {
                    canvas.popClip();
                }
            }
        } finally {
            phase = Phase.IDLE;
        }
    }

    /** Dispatches a pointer press. Button {@code 0} is the primary button. */
    public boolean mouseDown(double x, double y, int button) {
        checkThread();
        ensureIdleDispatch();
        if (closed || !Double.isFinite(x) || !Double.isFinite(y)) return false;
        ensureGeometryReady();
        phase = Phase.INPUT;
        try {
            UiNode target = hitInteractive(root, x, y);
            if (target == null) {
                if (button == 0) {
                    focused = null;
                    capture = null;
                    captureButton = -1;
                }
                return false;
            }
            boolean handled = target.onMouseDown(x, y, button);
            if (handled) {
                capture = target;
                captureButton = button;
                if (target.isFocusableNode() && isFocusable(target)) {
                    focused = target;
                }
            } else if (button == 0) {
                focused = null;
                capture = null;
                captureButton = -1;
            }
            return handled;
        } finally {
            phase = Phase.IDLE;
        }
    }

    /** Releases a pointer capture; controls decide activation based on whether release occurred in bounds. */
    public boolean mouseUp(double x, double y, int button) {
        checkThread();
        ensureIdleDispatch();
        if (closed || capture == null || button != captureButton) return false;
        phase = Phase.INPUT;
        try {
            UiNode target = capture;
            capture = null;
            captureButton = -1;
            boolean inside = Double.isFinite(x) && Double.isFinite(y) && target.visibleBounds.contains(x, y);
            target.onMouseUp(x, y, button, inside);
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
            hovered = hitInteractive(root, x, y);
            if (capture != null && capture.isEnabled()) {
                return capture.onMouseMove(x, y);
            }
            if (hovered != null && hovered.isEnabled()) {
                return hovered.onMouseMove(x, y);
            }
            return false;
        } finally {
            phase = Phase.IDLE;
        }
    }

    /** Forwards pointer drag deltas to the currently captured node (e.g. {@link Slider} or {@link CustomNode}). */
    public boolean mouseDrag(double x, double y, int button, double deltaX, double deltaY) {
        checkThread();
        ensureIdleDispatch();
        if (closed || capture == null || button != captureButton
            || !Double.isFinite(x) || !Double.isFinite(y)
            || !Double.isFinite(deltaX) || !Double.isFinite(deltaY)) {
            return false;
        }
        ensureGeometryReady();
        phase = Phase.INPUT;
        try {
            if (!capture.isEnabled()) return false;
            return capture.onMouseDrag(x, y, button, deltaX, deltaY);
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
            UiNode cur = hitDeepest(root, x, y);
            while (cur != null) {
                if (cur.isEnabled() && cur.isScrollable() && cur.onMouseScroll(x, y, deltaX, deltaY)) {
                    return true;
                }
                cur = cur.parent;
            }
            return false;
        } finally {
            phase = Phase.IDLE;
        }
    }

    /** Handles Tab focus traversal and forwards semantic key events to the focused control. */
    public boolean keyDown(UiKey key, boolean shift) {
        checkThread();
        ensureIdleDispatch();
        Objects.requireNonNull(key, "key must not be null");
        if (closed) return false;
        ensureGeometryReady();
        phase = Phase.INPUT;
        try {
            if (key == UiKey.TAB) return moveFocus(shift);
            if (focused == null || !isFocusable(focused)) return false;
            return focused.onKeyDown(key, shift);
        } finally {
            phase = Phase.IDLE;
        }
    }

    /** Forwards typed character input to the currently focused control (e.g. {@link TextField}). */
    public boolean charTyped(char codePoint) {
        checkThread();
        ensureIdleDispatch();
        if (closed) return false;
        ensureGeometryReady();
        phase = Phase.INPUT;
        try {
            if (focused == null || !isFocusable(focused)) return false;
            return focused.onCharTyped(codePoint);
        } finally {
            phase = Phase.IDLE;
        }
    }

    /** Clears keyboard focus and pointer capture. */
    public void clearFocus() {
        checkThread();
        ensureOpen();
        checkUserMutation();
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
        scope.dispose();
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

    void nodeAvailabilityChanged(UiNode node) {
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
        if (focused == node) focused = null;
        if (capture == node) {
            capture = null;
            captureButton = -1;
        }
        if (hovered == node) hovered = null;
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
        phase = Phase.MEASURE;
        try {
            if (dirty) {
                root.layout.computeLayout(width, height);
            }
            updateBounds(root, 0, 0, new UiRect(0, 0, width, height));
            if (focused != null && !isFocusable(focused)) focused = null;
            if (capture != null && !isInteractiveValid(capture)) {
                capture = null;
                captureButton = -1;
            }
            if (hovered != null && !isInteractiveValid(hovered)) hovered = null;
            dirty = false;
            boundsDirty = false;
        } finally {
            phase = before;
        }
    }

    private void updateBounds(UiNode node, int parentX, int parentY, UiRect inheritedClip) {
        Layout layout = node.layout.layout();
        int left = parentX + Math.round(layout.x());
        int top = parentY + Math.round(layout.y());
        int right = left + Math.round(layout.width());
        int bottom = top + Math.round(layout.height());
        node.bounds = new UiRect(left, top, right, bottom);
        boolean hidden = !node.isEffectivelyVisible();
        node.visibleBounds = hidden ? UiRect.EMPTY : node.bounds.intersect(inheritedClip);
        node.beforeChildBounds();
        UiRect childClip = hidden ? UiRect.EMPTY
            : node.clipsChildren() ? inheritedClip.intersect(node.bounds) : inheritedClip;
        int childOriginX = left + node.childOriginOffsetX();
        int childOriginY = top + node.childOriginOffsetY();
        for (UiNode child : orderedChildren(node)) {
            updateBounds(child, childOriginX, childOriginY, childClip);
        }
        node.onAfterLayout();
    }

    private void renderNode(
        UiNode node,
        PaintCanvas canvas,
        UiRect inheritedClip,
        int inheritedTextColor,
        Integer inheritedDisabledTextColor,
        UiNode currentHover,
        double mouseX,
        double mouseY
    ) {
        boolean hidden = !node.isEffectivelyVisible();
        UiRect visible = hidden ? UiRect.EMPTY : node.bounds.intersect(inheritedClip);
        int textColor = node.style.textColor() == null ? inheritedTextColor : node.style.textColor();
        Integer disabledTextColor = inheritedDisabledTextColor;
        if (!node.isEnabled()) {
            disabledTextColor = node.style.disabledTextColor() != null
                ? node.style.disabledTextColor()
                : theme.disabledTextColor();
        }
        int effectiveTextColor = disabledTextColor != null ? disabledTextColor : textColor;

        boolean isHovered = currentHover == node && node.isEnabled();
        boolean isFocused = focused == node && node.isEnabled();
        boolean isPressed = capture == node && node.isEnabled() && node.visibleBounds.contains(mouseX, mouseY);
        PaintContext context = new PaintContext(
            canvas,
            node,
            node.bounds,
            visible,
            isHovered,
            isFocused,
            isPressed,
            !node.isEnabled(),
            mouseX,
            mouseY,
            effectiveTextColor,
            theme
        );

        node.paintSelf(context);

        UiRect childClip = hidden ? UiRect.EMPTY
            : node.clipsChildren() ? inheritedClip.intersect(node.bounds) : inheritedClip;
        if (!childClip.isEmpty()) {
            if (node.clipsChildren()) {
                canvas.pushClip(childClip.left(), childClip.top(), childClip.right(), childClip.bottom());
                try {
                    for (UiNode child : orderedChildren(node)) {
                        renderNode(child, canvas, childClip, textColor, disabledTextColor, currentHover, mouseX, mouseY);
                    }
                } finally {
                    canvas.popClip();
                }
            } else {
                for (UiNode child : orderedChildren(node)) {
                    renderNode(child, canvas, childClip, textColor, disabledTextColor, currentHover, mouseX, mouseY);
                }
            }
        }

        node.paintOverlay(context);
    }

    private UiNode hitInteractive(UiNode node, double x, double y) {
        if (!node.isEffectivelyVisible()) return null;
        if (node.clipsChildren() && !node.visibleBounds.contains(x, y)) return null;
        List<UiNode> children = orderedChildren(node);
        for (int i = children.size() - 1; i >= 0; i--) {
            UiNode childHit = hitInteractive(children.get(i), x, y);
            if (childHit != null) return childHit;
        }
        return node.isInteractiveHit() && isInteractiveValid(node) && node.visibleBounds.contains(x, y) ? node : null;
    }

    private UiNode hitDeepest(UiNode node, double x, double y) {
        if (!node.isEffectivelyVisible()) return null;
        if (node.clipsChildren() && !node.visibleBounds.contains(x, y)) return null;
        List<UiNode> children = orderedChildren(node);
        for (int i = children.size() - 1; i >= 0; i--) {
            UiNode childHit = hitDeepest(children.get(i), x, y);
            if (childHit != null) return childHit;
        }
        return node.visibleBounds.contains(x, y) ? node : null;
    }

    private boolean moveFocus(boolean backwards) {
        List<UiNode> focusables = new ArrayList<>();
        collectFocusables(root, focusables);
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
        if (!node.isEffectivelyVisible()) return;
        if (isFocusable(node)) result.add(node);
        for (UiNode child : node.children) collectFocusables(child, result);
    }

    private boolean isFocusable(UiNode node) {
        return node.isFocusableNode()
            && isInteractiveValid(node);
    }

    private boolean isInteractiveValid(UiNode node) {
        return node.isEnabled()
            && node.isEffectivelyVisible()
            && !node.visibleBounds.isEmpty();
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
        if (node.children.size() < 2) return node.children;
        List<UiNode> ordered = new ArrayList<>(node.children);
        ordered.sort(Comparator.comparingInt(child -> child.layout.layout().order()));
        return ordered;
    }

    private static void walk(UiNode node, ConsumerNode action) {
        action.accept(node);
        for (UiNode child : node.children) walk(child, action);
    }

    @FunctionalInterface
    private interface ConsumerNode { void accept(UiNode node); }
}
