package dev.aika.guil.ui;

/** Lifecycle of a modal opened by a composite control's trigger. */
final class PopupController implements Runnable {
    private final UiNode owner;
    private final Button trigger;
    private final Runnable open;
    private final Runnable onClose;
    private UiOverlay overlay;
    private boolean opening;

    PopupController(UiNode owner, Button trigger, Runnable open, Runnable onClose) {
        this.owner = owner;
        this.trigger = trigger;
        this.open = open;
        this.onClose = onClose;
        expanded(false);
        trigger.internalAction(this);
    }

    @Override public void run() {
        if (opening || isOpen() || !available()) return;
        opening = true;
        try {
            open.run();
        } catch (RuntimeException | Error failure) {
            if (overlay != null) UiRuntime.cleanup(failure, overlay::close);
            throw failure;
        } finally {
            opening = false;
        }
    }

    private boolean available() {
        return owner.runtime != null && trigger.runtime == owner.runtime && owner.isEffectivelyVisible()
            && owner.runtime.isFocusable(trigger);
    }

    boolean isOpen() { return overlay != null; }

    void disabled(boolean disabled) {
        owner.setDisabled(disabled);
        trigger.disabled(disabled);
        if (disabled) close();
    }

    UiOverlay show(UiNode content) {
        if (!available()) return null;
        UiOverlay layer = owner.runtime.showModal(content, 0, 0);
        // Mounting user content can disable or detach the trigger.
        if (!available()) {
            layer.close();
            return null;
        }
        overlay = layer;
        layer.dismissOnBackdropClick(true).onClose(this::closed);
        expanded(true);
        return layer;
    }

    void moveTo(int x, int y) { overlay.moveTo(x, y); }

    void close() { if (overlay != null) overlay.close(); }

    private void closed() {
        overlay = null;
        expanded(false);
        onClose.run();
    }

    private void expanded(boolean open) {
        owner.attribute("open", open ? "" : null);
        owner.attribute("aria-expanded", Boolean.toString(open));
    }
}
