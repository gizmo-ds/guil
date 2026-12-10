package dev.aika.guil;

import java.util.Objects;

/** Immutable CSS length or box sizing keyword. */
public final class Length {

    public enum Kind {
        PX,
        PERCENT,
        AUTO,
        CALC,
        MIN_CONTENT,
        MAX_CONTENT,
        FIT_CONTENT,
        FIT_CONTENT_PX,
        FIT_CONTENT_PERCENT,
        STRETCH,
        CONTENT,
        FIT_CONTENT_CALC
    }

    public static final Length ZERO = new Length(Kind.PX, 0.0f, 0.0f);
    public static final Length AUTO = new Length(Kind.AUTO, 0.0f, 0.0f);
    private static final Length MIN_CONTENT = new Length(Kind.MIN_CONTENT, 0.0f, 0.0f);
    private static final Length MAX_CONTENT = new Length(Kind.MAX_CONTENT, 0.0f, 0.0f);
    private static final Length FIT_CONTENT = new Length(Kind.FIT_CONTENT, 0.0f, 0.0f);
    private static final Length STRETCH = new Length(Kind.STRETCH, 0.0f, 0.0f);
    private static final Length CONTENT = new Length(Kind.CONTENT, 0.0f, 0.0f);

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

    public static Length minContent() { return MIN_CONTENT; }
    public static Length maxContent() { return MAX_CONTENT; }
    public static Length fitContent() { return FIT_CONTENT; }
    public static Length stretch() { return STRETCH; }

    /** Content-based flex basis independent of the item's preferred main size. */
    public static Length content() { return CONTENT; }

    /** {@code fit-content(limit)} with a pixel, percentage, or calculated limit. */
    public static Length fitContent(Length limit) {
        Objects.requireNonNull(limit, "limit must not be null");
        if (limit.isCalc()) return new Length(Kind.FIT_CONTENT_CALC, limit.pixels, limit.percent);
        if (limit.isPx() && limit.pixels >= 0.0f) return new Length(Kind.FIT_CONTENT_PX, limit.pixels, 0.0f);
        if (limit.isPercent() && limit.percent >= 0.0f) return new Length(Kind.FIT_CONTENT_PERCENT, 0.0f, limit.percent);
        throw new IllegalArgumentException("Invalid fit-content limit: " + limit);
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

    public boolean isSizingKeyword() {
        return switch (kind) {
            case MIN_CONTENT, MAX_CONTENT, FIT_CONTENT, FIT_CONTENT_PX, FIT_CONTENT_PERCENT, FIT_CONTENT_CALC,
                STRETCH, CONTENT -> true;
            default -> false;
        };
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
            case MIN_CONTENT -> "min-content";
            case MAX_CONTENT -> "max-content";
            case FIT_CONTENT -> "fit-content";
            case FIT_CONTENT_PX -> "fit-content(" + pixels + "px)";
            case FIT_CONTENT_PERCENT -> "fit-content(" + percent + "%)";
            case FIT_CONTENT_CALC -> "fit-content(" + calc(pixels, percent) + ")";
            case STRETCH -> "stretch";
            case CONTENT -> "content";
        };
    }
}
