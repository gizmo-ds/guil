package dev.aika.guil.ui.animation;

import java.util.Objects;

/**
 * An immutable set of visual adjustments for a component: translation,
 * scale, opacity, and an optional background colour.
 */
public record Visual(Double translateX, Double translateY, Double scale, Double opacity,
                     Integer backgroundColor) {

    /** A {@code Visual} that specifies nothing: every component is unspecified. */
    public static final Visual EMPTY = new Visual(null, null, null, null, null);

    public Visual {
        translateX = checkedFinite(translateX, "translateX");
        translateY = checkedFinite(translateY, "translateY");
        scale = checkedScale(scale);
        opacity = checkedOpacity(opacity);
    }

    public double x() { return translateX == null ? 0.0 : translateX; }
    public double y() { return translateY == null ? 0.0 : translateY; }
    public double zoom() { return scale == null ? 1.0 : scale; }
    public double alpha() { return opacity == null ? 1.0 : opacity; }

    public Visual overlay(Visual overriding) {
        Objects.requireNonNull(overriding, "overriding");
        return new Visual(
            overriding.translateX != null ? overriding.translateX : translateX,
            overriding.translateY != null ? overriding.translateY : translateY,
            overriding.scale != null ? overriding.scale : scale,
            overriding.opacity != null ? overriding.opacity : opacity,
            overriding.backgroundColor != null ? overriding.backgroundColor : backgroundColor);
    }

    public Visual combine(Visual extra) {
        Objects.requireNonNull(extra, "extra");
        return new Visual(
            combineNum(translateX, extra.translateX, false, "translateX"),
            combineNum(translateY, extra.translateY, false, "translateY"),
            combineNum(scale, extra.scale, true, "scale"),
            combineNum(opacity, extra.opacity, true, "opacity"),
            extra.backgroundColor != null ? extra.backgroundColor : backgroundColor);
    }

    public static Builder builder() { return new Builder(); }

    private static Double combineNum(Double a, Double b, boolean mul, String what) {
        if (a == null) return b;
        if (b == null) return a;
        double result = mul ? (a * b) : (a + b);
        if (!Double.isFinite(result)) {
            throw new IllegalArgumentException(what + " overflowed when combined: " + a + (mul ? " * " : " + ") + b);
        }
        return result;
    }

    static Double checkedFinite(Double value, String what) {
        if (value == null) return null;
        if (!Double.isFinite(value)) throw new IllegalArgumentException(what + " must be finite: " + value);
        return value == 0.0 ? 0.0 : value;
    }

    static Double checkedScale(Double value) {
        Double checked = checkedFinite(value, "scale");
        if (checked != null && checked <= 0.0) throw new IllegalArgumentException("scale must be > 0: " + value);
        return checked;
    }

    static Double checkedOpacity(Double value) {
        Double checked = checkedFinite(value, "opacity");
        if (checked != null && (checked < 0.0 || checked > 1.0)) {
            throw new IllegalArgumentException("opacity must be in [0, 1]: " + value);
        }
        return checked;
    }

    /** Mutable builder for {@link Visual}; components never set remain unspecified. */
    public static final class Builder {
        private Double translateX;
        private Double translateY;
        private Double scale;
        private Double opacity;
        private Integer backgroundColor;

        private Builder() { }

        public Builder translateX(double value) { this.translateX = checkedFinite(value, "translateX"); return this; }
        public Builder translateY(double value) { this.translateY = checkedFinite(value, "translateY"); return this; }
        public Builder scale(double value) { this.scale = checkedScale(value); return this; }
        public Builder opacity(double value) { this.opacity = checkedOpacity(value); return this; }
        /** Sets the background colour as a packed ARGB {@code int}. */
        public Builder backgroundColor(int argb) { this.backgroundColor = argb; return this; }
        public Visual build() { return new Visual(translateX, translateY, scale, opacity, backgroundColor); }
    }
}
