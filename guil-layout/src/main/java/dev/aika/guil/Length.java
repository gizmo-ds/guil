package dev.aika.guil;

import java.util.Objects;

/** Immutable CSS length: pixels, percentage ({@code 50} means {@code 50%}), {@code auto}, or {@code calc(pixels + percent%)}. */
public final class Length {

    public enum Kind {
        PX,
        PERCENT,
        AUTO,
        CALC
    }

    public static final Length ZERO = new Length(Kind.PX, 0.0f, 0.0f);
    public static final Length AUTO = new Length(Kind.AUTO, 0.0f, 0.0f);

    private final Kind kind;
    private final float pixels;
    private final float percent;

    private Length(Kind kind, float pixels, float percent) {
        this.kind = kind;
        this.pixels = pixels == 0.0f ? 0.0f : pixels;
        this.percent = percent == 0.0f ? 0.0f : percent;
    }

    public static Length px(float pixels) {
        if (!Float.isFinite(pixels)) {
            throw new IllegalArgumentException("Length.px value must be finite: " + pixels);
        }
        if (pixels == 0.0f) {
            return ZERO;
        }
        return new Length(Kind.PX, pixels, 0.0f);
    }

    /** Percentage length where {@code 50} means {@code 50%}. */
    public static Length percent(float percent) {
        if (!Float.isFinite(percent)) {
            throw new IllegalArgumentException("Length.percent value must be finite: " + percent);
        }
        return new Length(Kind.PERCENT, 0.0f, percent);
    }

    public static Length auto() {
        return AUTO;
    }

    /** Linear combination {@code calc(pixels + percent%)} where {@code 50} means {@code 50%}. */
    public static Length calc(float pixels, float percent) {
        if (!Float.isFinite(pixels) || !Float.isFinite(percent)) {
            throw new IllegalArgumentException(
                "Length.calc values must be finite: pixels=" + pixels + ", percent=" + percent);
        }
        return new Length(Kind.CALC, pixels, percent);
    }

    public Kind kind() {
        return kind;
    }

    public boolean isAuto() {
        return kind == Kind.AUTO;
    }

    public boolean isPx() {
        return kind == Kind.PX;
    }

    public boolean isPercent() {
        return kind == Kind.PERCENT;
    }

    public boolean isCalc() {
        return kind == Kind.CALC;
    }

    public float pixels() {
        return pixels;
    }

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
