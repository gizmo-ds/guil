package dev.aika.guil.ui;

/** Records the press before capture; only a changed, captured drag can commit. */
final class DragGesture {
    double x, y;
    private boolean active, changed;

    boolean press(int button, double x, double y) {
        if (button != 0) return false;
        this.x = x;
        this.y = y;
        return true;
    }

    boolean capture(int button) {
        if (button != 0) return false;
        active = true;
        changed = false;
        return true;
    }

    boolean active() { return active; }
    void markChanged() { if (active) changed = true; }

    boolean finish() {
        boolean commit = changed;
        active = changed = false;
        return commit;
    }
}
