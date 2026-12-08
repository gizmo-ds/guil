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
    int x;
    int y;
    boolean closed;
    boolean dismissOnEscape = true;
    boolean dismissOnBackdropClick;
    private List<Runnable> closeListeners;

    UiOverlay(UiRuntime runtime, UiNode root, int x, int y, boolean modal, boolean interactive, UiNode previousFocus) {
        this.runtime = runtime;
        this.root = root;
        this.x = x;
        this.y = y;
        this.modal = modal;
        this.interactive = interactive;
        this.previousFocus = previousFocus;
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
        Throwable failure = null;
        for (Runnable listener : listeners) {
            try {
                listener.run();
            } catch (RuntimeException | Error error) {
                failure = RuntimeScope.combine(failure, error);
            }
        }
        RuntimeScope.rethrow(failure);
    }

    /** Configures whether an unhandled Escape key dismisses this modal. Enabled by default. */
    public UiOverlay dismissOnEscape(boolean enabled) {
        checkModal();
        dismissOnEscape = enabled;
        return this;
    }

    /** Configures whether a primary click outside this modal dismisses it. Disabled by default. */
    public UiOverlay dismissOnBackdropClick(boolean enabled) {
        checkModal();
        dismissOnBackdropClick = enabled;
        return this;
    }

    private void checkModal() {
        runtime.checkUserMutation();
        if (closed || !modal) throw new IllegalStateException("Dismissal options require an open modal");
    }

    /** Moves this layer in viewport coordinates. */
    public void moveTo(int x, int y) {
        runtime.checkUserMutation();
        if (closed) throw new IllegalStateException("Overlay is closed");
        if (this.x == x && this.y == y) return;
        this.x = x;
        this.y = y;
        runtime.markBoundsDirty();
    }

    /** Detaches the layer and restores eligible focus when dismissing a modal layer. */
    @Override
    public void close() {
        runtime.removeOverlay(this);
    }
}
