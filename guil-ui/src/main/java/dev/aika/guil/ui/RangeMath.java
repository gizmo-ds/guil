package dev.aika.guil.ui;

/** Finite endpoints can still have an infinite difference. */
final class RangeMath {
    private RangeMath() { }

    static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    static double normalize(double value, double min, double max) {
        if (min == max) return 0;
        double range = max - min;
        return Double.isFinite(range) ? (value - min) / range
            : (value / 2 - min / 2) / (max / 2 - min / 2);
    }
}
