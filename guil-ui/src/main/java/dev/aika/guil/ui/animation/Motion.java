package dev.aika.guil.ui.animation;

import java.time.Duration;
import java.util.Objects;

/**
 * An immutable description of how a value moves toward a target.
 */
public final class Motion {
    private final long durationNanos;
    private final Easing easing; // null for SPRING, non-null for TWEEN
    private final double bounce;

    private Motion(long durationNanos, Easing easing, double bounce) {
        this.durationNanos = durationNanos;
        this.easing = easing;
        this.bounce = bounce;
    }

    /** A spring with the given natural period and bounce. */
    public static Motion spring(Duration period, double bounce) {
        long nanos = checkedNanos(period, "spring period", true);
        if (!Double.isFinite(bounce) || bounce >= 1.0 || bounce < -1e8) {
            throw new IllegalArgumentException(
                "spring bounce must be finite, < 1 and >= -1e8 (0 = critically damped, "
                    + "> 0 underdamped, < 0 overdamped): " + bounce);
        }
        return new Motion(nanos, null, bounce == 0.0 ? 0.0 : bounce);
    }

    /** A tween with the given duration and easing. Zero duration snaps. */
    public static Motion tween(Duration duration, Easing easing) {
        Objects.requireNonNull(easing, "easing");
        return new Motion(checkedNanos(duration, "tween duration", false), easing, 0.0);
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

    long durationNanos() { return durationNanos; }
    Easing easing() { return easing; }
    boolean isSpring() { return easing == null; }
    double dampingRatio() { return 1.0 - bounce; }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof Motion that)) return false;
        return durationNanos == that.durationNanos && easing == that.easing
            && Double.compare(bounce, that.bounce) == 0;
    }

    @Override
    public int hashCode() {
        return Objects.hash(durationNanos, easing, bounce);
    }

    @Override
    public String toString() {
        return isSpring()
            ? "Motion.spring(periodNanos=" + durationNanos + ", bounce=" + bounce + ")"
            : "Motion.tween(durationNanos=" + durationNanos + ", easing=" + easing + ")";
    }
}
