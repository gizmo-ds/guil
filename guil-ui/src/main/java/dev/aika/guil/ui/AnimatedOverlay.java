package dev.aika.guil.ui;

import java.util.Objects;
import java.util.function.Supplier;

/** A reusable modal handle. Closing releases input immediately and retains the visual during exit. */
public final class AnimatedOverlay {
    private final UiRuntime runtime;
    private final Supplier<UiNode> content;
    private final Presence presence;
    private UiOverlay overlay;
    private VisualMotion track;
    private UiNode anchor;
    private int x;
    private int y;
    private boolean disposed;
    private boolean dismissOnEscape = true;
    private boolean dismissOnBackdropClick;
    private int backdrop;

    AnimatedOverlay(UiRuntime runtime, Supplier<UiNode> content, int x, int y, Presence presence) {
        this.runtime = runtime;
        this.content = Objects.requireNonNull(content, "content must not be null");
        this.presence = Objects.requireNonNull(presence, "presence must not be null");
        this.x = x;
        this.y = y;
    }

    /** Returns whether the modal currently accepts input. */
    public boolean isOpen() {
        runtime.checkThread();
        return overlay != null && !overlay.closed && !overlay.exiting;
    }

    /** Configures whether an unhandled Escape key dismisses this modal. Enabled by default. */
    public AnimatedOverlay dismissOnEscape(boolean enabled) {
        runtime.checkOverlayMutation();
        if (disposed) throw new IllegalStateException("The modal's UiScope is disposed");
        dismissOnEscape = enabled;
        if (overlay != null) overlay.dismissOnEscape(enabled);
        return this;
    }

    /** Configures whether a primary click outside this modal dismisses it. Disabled by default. */
    public AnimatedOverlay dismissOnBackdropClick(boolean enabled) {
        runtime.checkOverlayMutation();
        if (disposed) throw new IllegalStateException("The modal's UiScope is disposed");
        dismissOnBackdropClick = enabled;
        if (overlay != null) overlay.dismissOnBackdropClick(enabled);
        return this;
    }

    /** Dims lower layers while the modal is shown. The fill fades with the modal's presence opacity. */
    public AnimatedOverlay backdrop(int argb) {
        runtime.checkOverlayMutation();
        if (disposed) throw new IllegalStateException("The modal's UiScope is disposed");
        backdrop = argb;
        if (overlay != null) overlay.backdrop = argb;
        return this;
    }

    /** Anchors this modal to a node until {@link #moveTo(int, int)} is called. */
    public AnimatedOverlay anchorTo(UiNode anchor) {
        runtime.checkOverlayMutation();
        if (disposed) throw new IllegalStateException("The modal's UiScope is disposed");
        Objects.requireNonNull(anchor, "anchor must not be null");
        if (overlay != null) overlay.anchorTo(anchor);
        this.anchor = anchor;
        return this;
    }

    /** Opens or closes this modal. Reopening during exit resumes from its current visual. */
    public AnimatedOverlay open(boolean open) {
        runtime.checkOverlayMutation();
        if (disposed) throw new IllegalStateException("The modal's UiScope is disposed");
        if (open == isOpen()) return this;
        long now = runtime.nanoTime();
        if (open) {
            Presence.Step enter = presence.enter();
            if (overlay == null) {
                UiNode node = Objects.requireNonNull(content.get(), "content supplier returned null");
                if (anchor != null) runtime.validateAnchor(anchor, node);
                track = new VisualMotion(enter == null ? Visual.EMPTY : enter.visual());
                overlay = runtime.showModal(node, x, y);
                node.visuals();
                overlay.animation = this;
                overlay.dismissOnEscape(dismissOnEscape);
                overlay.dismissOnBackdropClick(dismissOnBackdropClick);
                overlay.backdrop = backdrop;
                overlay.anchor = anchor;
                overlay.onClose(() -> {
                    overlay = null;
                    track = null;
                });
            } else {
                runtime.setOverlayExiting(overlay, false);
            }
        } else {
            runtime.setOverlayExiting(overlay, true);
        }
        if (overlay != null) retarget(now);
        return this;
    }

    void retarget(long now) {
        Presence.Step step = overlay.exiting ? presence.exit() : presence.enter();
        Visual target = overlay.exiting && step != null ? step.visual() : Visual.EMPTY;
        MotionPreference preference = runtime.motionPreference();
        if (overlay.exiting && preference == MotionPreference.REDUCED) {
            // Fade in place, rather than jumping to the exit transform before fading.
            target = new Visual(null, null, null, target.opacity(), null);
        }
        track.retarget(target, transition(step).forPreference(preference), now);
        advance(now);
    }

    /** Moves this modal in viewport-relative logical coordinates and clears any anchor. */
    public void moveTo(int x, int y) {
        runtime.checkOverlayMutation();
        this.anchor = null;
        this.x = x;
        this.y = y;
        if (overlay != null) overlay.moveTo(x, y);
    }

    void dispose() {
        disposed = true;
        if (overlay != null) runtime.removeOverlay(overlay);
    }

    void advance(long now) {
        track.advance(now);
        if (overlay.exiting && !track.active()) {
            runtime.removeOverlay(overlay);
        } else {
            overlay.root.visuals.presence = track.value();
        }
    }

    private static Transition transition(Presence.Step step) {
        return step == null || step.motion() == null ? Transition.NONE : Transition.all(step.motion());
    }
}
