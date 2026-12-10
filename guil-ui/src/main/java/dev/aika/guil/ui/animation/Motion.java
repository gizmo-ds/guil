package dev.aika.guil.ui.animation;

import java.time.Duration;
import java.util.Objects;

/**
 * An immutable description of how a value moves toward a target.
 *
 * <p>Two kinds are available:</p>
 * <ul>
 *   <li>{@link #tween(Duration, Easing)} -- a timed interpolation. A zero
 *       duration is allowed and completes immediately.</li>
 *   <li>{@link #spring(Duration, double)} -- an analytic damped harmonic
 *       oscillator whose natural period is {@code period}. The {@code bounce}
 *       argument maps to the damping ratio {@code zeta = 1 - bounce}:
 *       {@code bounce == 0} is critically damped, {@code bounce > 0} (and
 *       {@code < 1}) is underdamped (overshoots, useful for a bouncy feel),
 *       and {@code bounce < 0} is overdamped (slow, never overshoots).
 *       {@code bounce >= 1} would give a non-positive damping ratio and is
 *       rejected. As a documented bound, {@code bounce >= -1e8} is also
 *       required: beyond that the overdamped creep timescale
 *       ({@code ~2*zeta/omega}) exceeds any UI-relevant horizon many times
 *       over, and unbounded values would overflow the root computation.</li>
 * </ul>
 *
 * <p>Motions are value objects: two motions built with equal parameters are
 * equal, which {@link Track} uses to make repeated retargeting to the same
 * target idempotent.</p>
 */
public final class Motion {
    enum Kind { SPRING, TWEEN }

    private final Kind kind;
    private final long durationNanos;
    private final Easing easing; // non-null only for TWEEN
    private final double bounce; // only meaningful for SPRING

    private Motion(Kind kind, long durationNanos, Easing easing, double bounce) {
        this.kind = kind;
        this.durationNanos = durationNanos;
        this.easing = easing;
        this.bounce = bounce;
    }

    /** A spring with the given natural period and bounce (see class docs). */
    public static Motion spring(Duration period, double bounce) {
        long nanos = checkedNanos(period, "spring period", true);
        if (!Double.isFinite(bounce) || bounce >= 1.0 || bounce < -1e8) {
            throw new IllegalArgumentException(
                "spring bounce must be finite, < 1 and >= -1e8 (0 = critically damped, "
                    + "> 0 underdamped, < 0 overdamped): " + bounce);
        }
        // Normalize -0.0 to 0.0 so equality is stable.
        double normalizedBounce = bounce == 0.0 ? 0.0 : bounce;
        return new Motion(Kind.SPRING, nanos, null, normalizedBounce);
    }

    /** A tween with the given duration and easing. Zero duration snaps. */
    public static Motion tween(Duration duration, Easing easing) {
        Objects.requireNonNull(easing, "easing");
        long nanos = checkedNanos(duration, "tween duration", false);
        return new Motion(Kind.TWEEN, nanos, easing, 0.0);
    }

    static long checkedNanos(Duration duration, String what, boolean requirePositive) {
        Objects.requireNonNull(duration, what);
        if (duration.isNegative() || (requirePositive && duration.isZero())) {
            throw new IllegalArgumentException(
                what + " must be " + (requirePositive ? "> 0" : ">= 0") + ": " + duration);
        }
        try {
            return duration.toNanos();
        } catch (ArithmeticException overflow) {
            throw new IllegalArgumentException(what + " is too large: " + duration, overflow);
        }
    }

    Kind kind() {
        return kind;
    }

    long durationNanos() {
        return durationNanos;
    }

    Easing easing() {
        return easing;
    }

    boolean isSpring() {
        return kind == Kind.SPRING;
    }

    /** Damping ratio {@code zeta = 1 - bounce}; only for springs. */
    double dampingRatio() {
        return 1.0 - bounce;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Motion that)) {
            return false;
        }
        return kind == that.kind
            && durationNanos == that.durationNanos
            && easing == that.easing
            && Double.compare(bounce, that.bounce) == 0;
    }

    @Override
    public int hashCode() {
        return Objects.hash(kind, durationNanos, easing, bounce);
    }

    @Override
    public String toString() {
        return isSpring()
            ? "Motion.spring(periodNanos=" + durationNanos + ", bounce=" + bounce + ")"
            : "Motion.tween(durationNanos=" + durationNanos + ", easing=" + easing + ")";
    }
}
