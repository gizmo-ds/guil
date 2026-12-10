package dev.aika.guil.ui.animation;

/**
 * A fixed easing curve over a normalized interval {@code [0, 1]}.
 */
public enum Easing {
    LINEAR,
    EASE_IN,
    EASE_OUT,
    EASE_IN_OUT;

    /** Maps a fraction of an interval to its eased fraction. */
    public double apply(double t) {
        double x = clamp(t);
        if (this == LINEAR) return x;
        if (this == EASE_IN) return x * x * x;
        double u = 1.0 - x;
        if (this == EASE_OUT) return 1.0 - u * u * u;
        return x < 0.5 ? 4.0 * x * x * x : 1.0 - 4.0 * u * u * u;
    }

    /** Derivative of {@link #apply(double)} with respect to the fraction. */
    double derivative(double t) {
        double x = clamp(t);
        if (this == LINEAR) return 1.0;
        if (this == EASE_IN) return 3.0 * x * x;
        double u = 1.0 - x;
        if (this == EASE_OUT) return 3.0 * u * u;
        return x < 0.5 ? 12.0 * x * x : 12.0 * u * u;
    }

    private static double clamp(double t) {
        if (!Double.isFinite(t)) {
            throw new IllegalArgumentException("easing fraction must be finite: " + t);
        }
        return Math.max(0.0, Math.min(1.0, t));
    }
}
