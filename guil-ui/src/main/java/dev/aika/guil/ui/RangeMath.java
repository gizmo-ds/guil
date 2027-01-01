package dev.aika.guil.ui;

import java.math.BigDecimal;
import java.math.RoundingMode;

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

    static double interpolate(double min, double max, double t) {
        if (t <= 0) return min;
        if (t >= 1) return max;
        double range = max - min;
        return Double.isFinite(range) ? min + t * range : (1 - t) * min + t * max;
    }

    // NaN means the key does not adjust a slider. Clamp before snapping so overflow stops at the end.
    static double keyValue(UiKey key, boolean rtl, double value, double min, double max, double step) {
        double delta = step > 0 ? step : (max - min) * 0.05;
        if (!Double.isFinite(delta)) delta = max * 0.05 - min * 0.05;
        double next = switch (key) {
            case LEFT -> rtl ? value + delta : value - delta;
            case RIGHT -> rtl ? value - delta : value + delta;
            case DOWN -> value - delta;
            case UP -> value + delta;
            case HOME -> min;
            case END -> max;
            default -> Double.NaN;
        };
        return clamp(next, min, max);
    }

    static double snap(double value, double min, double max, double step) {
        if (!Double.isFinite(value)) return min;
        value = clamp(value, min, max);
        if (step == 0) return value;
        double count = (value - min) / step;
        double offset = Math.round(count) * step;
        if (count < 0x1p63 && Double.isFinite(offset)) return clamp(min + offset, min, max);

        // Avoid saturating Math.round to Long.MAX_VALUE or overflowing a large offset.
        BigDecimal start = new BigDecimal(min);
        BigDecimal unit = new BigDecimal(step);
        BigDecimal steps = new BigDecimal(value).subtract(start).divide(unit, 0, RoundingMode.HALF_UP);
        return clamp(start.add(steps.multiply(unit)).doubleValue(), min, max);
    }
}
