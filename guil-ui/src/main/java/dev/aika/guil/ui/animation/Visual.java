package dev.aika.guil.ui.animation;

import java.util.Objects;

/**
 * An immutable set of visual adjustments for a component: translation,
 * scale, opacity, and an optional background colour.
 *
 * <p>Every component may be {@code null}, meaning "not specified". An
 * unspecified component contributes its identity value when a display value
 * is materialised: translations default to {@code 0}, scale and opacity to
 * {@code 1} (see {@link #x()}, {@link #y()}, {@link #zoom()} and
 * {@link #alpha()}), and the background colour is absent.
 *
 * <p>Values supplied by a user must be finite; scale must be {@code > 0} and
 * opacity must lie in {@code [0, 1]}. (Values sampled from a running
 * animation may overshoot -- spring overshoot is clamped inside
 * {@link VisualMotion} before a display {@code Visual} is constructed.)
 * {@link #overlay(Visual)} layers one {@code Visual} over another keeping
 * only the components the top one specifies; {@link #combine(Visual)} stacks
 * adjustments arithmetically (translations add, scale and opacity multiply,
 * the later colour wins). Results of extreme arithmetic that overflow to a
 * non-finite value are rejected.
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

    /** Translation in pixels along X, or {@code 0} when unspecified. */
    public double x() {
        return translateX == null ? 0.0 : translateX;
    }

    /** Translation in pixels along Y, or {@code 0} when unspecified. */
    public double y() {
        return translateY == null ? 0.0 : translateY;
    }

    /** Scale factor, or {@code 1} when unspecified. */
    public double zoom() {
        return scale == null ? 1.0 : scale;
    }

    /** Opacity in {@code [0, 1]}, or {@code 1} when unspecified. */
    public double alpha() {
        return opacity == null ? 1.0 : opacity;
    }

    /**
     * Layers {@code overriding} over this visual: each component comes from
     * {@code overriding} when it specifies one, and from this visual
     * otherwise.
     */
    public Visual overlay(Visual overriding) {
        Objects.requireNonNull(overriding, "overriding");
        return new Visual(
            overriding.translateX != null ? overriding.translateX : translateX,
            overriding.translateY != null ? overriding.translateY : translateY,
            overriding.scale != null ? overriding.scale : scale,
            overriding.opacity != null ? overriding.opacity : opacity,
            overriding.backgroundColor != null ? overriding.backgroundColor : backgroundColor);
    }

    /**
     * Stacks {@code extra} on top of this visual arithmetically: translations
     * add, scale and opacity multiply (an unspecified component acts as the
     * identity, and stays unspecified when neither side specifies it), and
     * {@code extra}'s background colour wins when it specifies one.
     */
    public Visual combine(Visual extra) {
        Objects.requireNonNull(extra, "extra");
        return new Visual(
            combineAdd(translateX, extra.translateX, "translateX"),
            combineAdd(translateY, extra.translateY, "translateY"),
            combineMultiply(scale, extra.scale, "scale"),
            combineMultiply(opacity, extra.opacity, "opacity"),
            extra.backgroundColor != null ? extra.backgroundColor : backgroundColor);
    }

    /** Starts building a {@code Visual}; unset builder fields stay unspecified. */
    public static Builder builder() {
        return new Builder();
    }

    private static Double combineAdd(Double a, Double b, String what) {
        if (a == null) {
            return b;
        }
        if (b == null) {
            return a;
        }
        double result = a + b;
        if (!Double.isFinite(result)) {
            throw new IllegalArgumentException(what + " overflowed when combined: " + a + " + " + b);
        }
        return result;
    }

    private static Double combineMultiply(Double a, Double b, String what) {
        if (a == null) {
            return b;
        }
        if (b == null) {
            return a;
        }
        double result = a * b;
        if (!Double.isFinite(result)) {
            throw new IllegalArgumentException(what + " overflowed when combined: " + a + " * " + b);
        }
        return result;
    }

    private static Double checkedFinite(Double value, String what) {
        if (value == null) {
            return null;
        }
        if (!Double.isFinite(value)) {
            throw new IllegalArgumentException(what + " must be finite: " + value);
        }
        return value == 0.0 ? 0.0 : value;
    }

    private static Double checkedScale(Double value) {
        Double checked = checkedFinite(value, "scale");
        if (checked != null && checked <= 0.0) {
            throw new IllegalArgumentException("scale must be > 0: " + value);
        }
        return checked;
    }

    private static Double checkedOpacity(Double value) {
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

        private Builder() {
        }

        public Builder translateX(double value) {
            this.translateX = requireFinite(value, "translateX");
            return this;
        }

        public Builder translateY(double value) {
            this.translateY = requireFinite(value, "translateY");
            return this;
        }

        public Builder scale(double value) {
            requireFinite(value, "scale");
            if (value <= 0.0) {
                throw new IllegalArgumentException("scale must be > 0: " + value);
            }
            this.scale = value == 0.0 ? 0.0 : value;
            return this;
        }

        public Builder opacity(double value) {
            requireFinite(value, "opacity");
            if (value < 0.0 || value > 1.0) {
                throw new IllegalArgumentException("opacity must be in [0, 1]: " + value);
            }
            this.opacity = value == 0.0 ? 0.0 : value;
            return this;
        }

        /** Sets the background colour as a packed ARGB {@code int}. */
        public Builder backgroundColor(int argb) {
            this.backgroundColor = argb;
            return this;
        }

        public Visual build() {
            return new Visual(translateX, translateY, scale, opacity, backgroundColor);
        }

        private static double requireFinite(double value, String what) {
            if (!Double.isFinite(value)) {
                throw new IllegalArgumentException(what + " must be finite: " + value);
            }
            return value == 0.0 ? 0.0 : value;
        }
    }
}
