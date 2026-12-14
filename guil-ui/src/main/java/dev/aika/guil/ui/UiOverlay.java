package dev.aika.guil.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** A viewport-relative layer above the runtime's main UI tree. */
public final class UiOverlay implements AutoCloseable {
    final UiRuntime runtime;
    final UiNode root;
    final boolean modal;
    final boolean interactive;
    UiNode previousFocus;
    boolean previousFocusVisible;
    UiNode anchor;
    UiNode themeOwner;
    int x;
    int y;
    boolean closed;
    boolean exiting;
    AnimatedOverlay animation;
    boolean dismissOnEscape;
    boolean dismissOnBackdropClick;
    boolean clampToViewport;
    int backdrop;
    private List<Runnable> closeListeners;

    UiOverlay(UiRuntime runtime, UiNode root, int x, int y, boolean modal, boolean interactive) {
        this.runtime = runtime;
        this.root = root;
        this.x = x;
        this.y = y;
        this.modal = modal;
        this.interactive = interactive;
        this.dismissOnEscape = modal;
    }

    public UiNode root() { return root; }

    public boolean isClosed() {
        runtime.checkThread();
        return closed;
    }

    /** Registers a listener for closure by any route. Register while the overlay is open. */
    public UiOverlay onClose(Runnable listener) {
        runtime.checkUserMutation();
        if (closed) throw new IllegalStateException("Overlay is closed");
        Objects.requireNonNull(listener, "listener must not be null");
        if (closeListeners == null) closeListeners = new ArrayList<>();
        closeListeners.add(listener);
        return this;
    }

    void notifyClosed() {
        if (closeListeners == null) return;
        List<Runnable> listeners = closeListeners;
        closeListeners = null;
        for (Runnable listener : listeners) listener.run();
    }

    /** Configures whether an unhandled Escape key dismisses this interactive layer. Modals default to enabled. */
    public UiOverlay dismissOnEscape(boolean enabled) {
        checkDismissal();
        dismissOnEscape = enabled;
        return this;
    }

    /** Configures whether a primary click outside this interactive layer dismisses it. Disabled by default. */
    public UiOverlay dismissOnBackdropClick(boolean enabled) {
        checkDismissal();
        dismissOnBackdropClick = enabled;
        return this;
    }

    /** Fills the viewport below this modal's content, dimming lower layers. A zero alpha, the default, paints nothing. */
    public UiOverlay backdrop(int argb) {
        runtime.checkUserMutation();
        if (closed || !modal) throw new IllegalStateException("A backdrop requires an open modal");
        backdrop = argb;
        return this;
    }

    private void checkDismissal() {
        runtime.checkUserMutation();
        if (closed || !interactive) throw new IllegalStateException("Dismissal options require an open interactive layer");
    }

    /**
     * Anchors this layer to a node, replacing fixed viewport placement until {@link #moveTo(int, int)} is called.
     * Placement follows the anchor's visible (transformed and clipped) bounds and closes when it leaves the tree
     * or becomes invisible. The layer also inherits the anchor's theme and inline direction.
     */
    public UiOverlay anchorTo(UiNode anchor) {
        runtime.checkUserMutation();
        if (closed) throw new IllegalStateException("Overlay is closed");
        Objects.requireNonNull(anchor, "anchor must not be null");
        runtime.validateAnchor(anchor, root);
        runtime.validateAnchorLayerOrder(this, anchor);
        this.anchor = anchor;
        runtime.themeChanged();
        runtime.markLayoutDirty();
        return this;
    }

    /** Moves this layer in viewport coordinates and stops following the anchor's position and theme. */
    public void moveTo(int x, int y) {
        runtime.checkUserMutation();
        if (closed) throw new IllegalStateException("Overlay is closed");
        boolean anchored = anchor != null;
        anchor = null;
        if (!anchored && this.x == x && this.y == y) return;
        this.x = x;
        this.y = y;
        if (anchored) {
            runtime.themeChanged();
            runtime.markLayoutDirty();
        } else runtime.markBoundsDirty();
    }

    static boolean placeBelow(UiRect anchor, int contentHeight, UiRect viewport) {
        int below = viewport.bottom() - anchor.bottom();
        int above = anchor.top() - viewport.top();
        return contentHeight <= below || below >= above;
    }

    static int positionX(UiRect anchor, int width, UiRect viewport) {
        return positionX(anchor, width, viewport, false);
    }

    static int positionX(UiRect anchor, int width, UiRect viewport, boolean rtl) {
        int x = (rtl ? anchor.right() - width : anchor.left()) - viewport.left();
        return Math.max(0, Math.min(x, viewport.width() - width));
    }

    static int positionY(UiRect anchor, int height, UiRect viewport, boolean below) {
        int y = (below ? anchor.bottom() : anchor.top() - height) - viewport.top();
        return Math.max(0, Math.min(y, viewport.height() - height));
    }

    /** Detaches the layer and restores eligible focus when dismissing a modal layer. */
    @Override
    public void close() {
        if (animation == null) runtime.removeOverlay(this);
        else animation.open(false);
    }
}
