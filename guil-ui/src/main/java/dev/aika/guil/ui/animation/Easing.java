package dev.aika.guil.ui.animation;

/**
 * A fixed easing curve over a normalized interval {@code [0, 1]}.
 *
 * <p>All curves are cubic. {@link #apply(double)} clamps its input to the
 * interval, so slightly out-of-range fractions arising from clock arithmetic
 * stay well-defined.</p>
 */
public enum Easing {
    LINEAR,
    EASE_IN,
    EASE_OUT,
    EASE_IN_OUT;

    /** Maps a fraction of an interval to its eased fraction. */
    public double apply(double t) {
        double x = clamp(t);
        return switch (this) {
            case LINEAR -> x;
            case EASE_IN -> x * x * x;
            case EASE_OUT -> {
                double u = 1.0 - x;
                yield 1.0 - u * u * u;
            }
            case EASE_IN_OUT -> x < 0.5
                ? 4.0 * x * x * x
                : 1.0 - Math.pow(2.0 - 2.0 * x, 3) / 2.0;
        };
    }

    /** Derivative of {@link #apply(double)} with respect to the fraction. */
    double derivative(double t) {
        double x = clamp(t);
        return switch (this) {
            case LINEAR -> 1.0;
            case EASE_IN -> 3.0 * x * x;
            case EASE_OUT -> {
                double u = 1.0 - x;
                yield 3.0 * u * u;
            }
            case EASE_IN_OUT -> x < 0.5
                ? 12.0 * x * x
                : 12.0 * (1.0 - x) * (1.0 - x);
        };
    }

    private static double clamp(double t) {
        if (!Double.isFinite(t)) {
            throw new IllegalArgumentException("easing fraction must be finite: " + t);
        }
        return Math.max(0.0, Math.min(1.0, t));
    }
}
