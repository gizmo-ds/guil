package dev.aika.guil.ui;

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
