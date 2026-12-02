package dev.aika.guil;

import java.util.Objects;

/**
 * Immutable length value representing pixels, percentage, {@code auto}, or {@code calc(pixels + percent)}.
 * <p>
 * Percentage values use {@code 50} for {@code 50%}.
 */
public final class Length {

    /**
     * Kind of length value.
     */
    public enum Kind {
        /**
         * Fixed pixel value.
         */
        PX,
        /**
         * Percentage value (where {@code 50} means {@code 50%}).
         */
        PERCENT,
        /**
         * Automatic value.
         */
        AUTO,
        /**
         * Linear combination {@code pixels + percent%}.
         */
        CALC
    }

    /**
     * Zero pixel length.
     */
    public static final Length ZERO = new Length(Kind.PX, 0.0f, 0.0f);

    /**
     * Automatic length.
     */
    public static final Length AUTO = new Length(Kind.AUTO, 0.0f, 0.0f);

    private final Kind kind;
    private final float pixels;
    private final float percent;

    private Length(Kind kind, float pixels, float percent) {
        this.kind = kind;
        this.pixels = pixels == 0.0f ? 0.0f : pixels;
        this.percent = percent == 0.0f ? 0.0f : percent;
    }

    /**
     * Creates a fixed pixel length.
     *
     * @param pixels finite pixel value
     * @return pixel length
     */
    public static Length px(float pixels) {
        if (!Float.isFinite(pixels)) {
            throw new IllegalArgumentException("Length.px value must be finite: " + pixels);
        }
        if (pixels == 0.0f) {
            return ZERO;
        }
        return new Length(Kind.PX, pixels, 0.0f);
    }

    /**
     * Creates a percentage length where {@code 50} means {@code 50%}.
     *
     * @param percent finite percentage value
     * @return percentage length
     */
    public static Length percent(float percent) {
        if (!Float.isFinite(percent)) {
            throw new IllegalArgumentException("Length.percent value must be finite: " + percent);
        }
        return new Length(Kind.PERCENT, 0.0f, percent);
    }

    /**
     * Returns the {@code auto} length.
     *
     * @return {@link #AUTO}
     */
    public static Length auto() {
        return AUTO;
    }

    /**
     * Creates a {@code calc(pixels + percent%)} length where {@code 50} means {@code 50%}.
     *
     * @param pixels  finite pixel offset
     * @param percent finite percentage term
     * @return calc length
     */
    public static Length calc(float pixels, float percent) {
        if (!Float.isFinite(pixels) || !Float.isFinite(percent)) {
            throw new IllegalArgumentException(
                "Length.calc values must be finite: pixels=" + pixels + ", percent=" + percent);
        }
        return new Length(Kind.CALC, pixels, percent);
    }

    /**
     * Returns the kind of this length.
     *
     * @return length kind
     */
    public Kind kind() {
        return kind;
    }

    /**
     * Returns whether this length is {@code auto}.
     *
     * @return {@code true} if {@link Kind#AUTO}
     */
    public boolean isAuto() {
        return kind == Kind.AUTO;
    }

    /**
     * Returns whether this length is a fixed pixel value.
     *
     * @return {@code true} if {@link Kind#PX}
     */
    public boolean isPx() {
        return kind == Kind.PX;
    }

    /**
     * Returns whether this length is a percentage value.
     *
     * @return {@code true} if {@link Kind#PERCENT}
     */
    public boolean isPercent() {
        return kind == Kind.PERCENT;
    }

    /**
     * Returns whether this length is a {@code calc} expression.
     *
     * @return {@code true} if {@link Kind#CALC}
     */
    public boolean isCalc() {
        return kind == Kind.CALC;
    }

    /**
     * Returns the pixel component (0 for {@code PERCENT} and {@code AUTO}).
     *
     * @return pixel value
     */
    public float pixels() {
        return pixels;
    }

    /**
     * Returns the percentage component where {@code 50} means {@code 50%} (0 for {@code PX} and {@code AUTO}).
     *
     * @return percentage value
     */
    public float percent() {
        return percent;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Length other)) return false;
        return kind == other.kind
            && Float.floatToIntBits(pixels) == Float.floatToIntBits(other.pixels)
            && Float.floatToIntBits(percent) == Float.floatToIntBits(other.percent);
    }

    @Override
    public int hashCode() {
        return Objects.hash(kind, Float.floatToIntBits(pixels), Float.floatToIntBits(percent));
    }

    @Override
    public String toString() {
        return switch (kind) {
            case PX -> pixels + "px";
            case PERCENT -> percent + "%";
            case AUTO -> "auto";
            case CALC -> "calc(" + pixels + "px + " + percent + "%)";
        };
    }
}
