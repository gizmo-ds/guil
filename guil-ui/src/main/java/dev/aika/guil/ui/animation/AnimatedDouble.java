package dev.aika.guil.ui.animation;

import dev.aika.guil.ui.ReadOnlyState;

/**
 * A readable animated {@code double} value.
 *
 * <p>Implementations are expected to be backed by a {@link Track} driven by
 * the runtime clock: {@link #setTarget(double)} retargets the track to the
 * current time, {@link #snapTo(double)} jumps without animation, and
 * {@link #play(Keyframes)} plays the given keyframes from the current
 * value. {@link #isAnimating()} reports whether the underlying track is
 * still active. Repeatedly calling {@code setTarget} with the same target
 * is idempotent and does not restart the animation.</p>
 */
public interface AnimatedDouble extends ReadOnlyState<Double> {
    /** Animates toward {@code target} with the motion bound to this state. */
    void setTarget(double target);

    /** Jumps immediately to {@code value}, cancelling any animation. */
    void snapTo(double value);

    /** Plays {@code keyframes} starting from the current value. */
    void play(Keyframes keyframes);

    /** Whether an animation is currently in progress. */
    boolean isAnimating();
}
