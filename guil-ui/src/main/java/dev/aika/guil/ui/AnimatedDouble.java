package dev.aika.guil.ui;

/**
 * A readable animated {@code double} value.
 *
 * <p>The runtime clock drives the animation. {@link #animateTo(double)}
 * changes the target at the current time, {@link #snapTo(double)} jumps without animation, and
 * {@link #play(Keyframes)} plays the given keyframes from the current
 * value. {@link #isAnimating()} reports whether the animation is
 * still active. Repeatedly calling {@code animateTo} with the same target
 * is idempotent and does not restart the animation.</p>
 */
public interface AnimatedDouble extends ReadOnlyState<Double> {
    /** Animates toward {@code target} with the motion bound to this state. */
    void animateTo(double target);

    /** Jumps immediately to {@code value}, cancelling any animation. */
    void snapTo(double value);

    /** Plays {@code keyframes} starting from the current value. */
    void play(Keyframes keyframes);

    /** Whether an animation is currently in progress. */
    boolean isAnimating();
}
