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
    private final Formula formula;

    private Length(Kind kind, float pixels, float percent) {
        this(kind, pixels, percent, null);
    }

    private Length(Kind kind, float pixels, float percent, Formula formula) {
        this.kind = kind;
        this.formula = formula;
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
        if (limit.isCalc()) return new Length(Kind.FIT_CONTENT_CALC, limit.pixels, limit.percent, limit.formula);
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

    // Keep linear lengths inline; only comparisons between unlike percentage coefficients
    // need an expression tree. Their winning branch can change on every layout pass.
    private enum Op { MIN, MAX, ADD, SCALE }

    private record Formula(Op op, Length left, Length right, float factor) {
        float resolve(float basis) {
            float a = left.resolve(basis);
            return switch (op) {
                case MIN -> Math.min(a, right.resolve(basis));
                case MAX -> Math.max(a, right.resolve(basis));
                case ADD -> a + right.resolve(basis);
                case SCALE -> a * factor;
            };
        }

        @Override public String toString() {
            return switch (op) {
                case MIN -> "min(" + left + ", " + right + ")";
                case MAX -> "max(" + left + ", " + right + ")";
                case ADD -> "calc(" + left + " + " + right + ")";
                case SCALE -> "calc(" + left + " * " + factor + ")";
            };
        }
    }

    private void requireNumeric() {
        if (!isPx() && !isPercent() && !isCalc()) throw new IllegalArgumentException("Not a numeric length: " + this);
    }

    public Length plus(Length other) {
        requireNumeric();
        other.requireNumeric();
        if (formula != null || other.formula != null) {
            return new Length(Kind.CALC, 0, 0, new Formula(Op.ADD, this, other, 0));
        }
        if (isPx() && other.isPx()) return px(pixels + other.pixels);
        if (isPercent() && other.isPercent()) return percent(percent + other.percent);
        return calc(pixels + other.pixels, percent + other.percent);
    }

    public Length times(float factor) {
        requireNumeric();
        if (!Float.isFinite(factor)) throw new IllegalArgumentException("Invalid length multiplier: " + factor);
        if (formula != null) return new Length(Kind.CALC, 0, 0, new Formula(Op.SCALE, this, null, factor));
        if (isPx()) return px(pixels * factor);
        if (isPercent()) return percent(percent * factor);
        return calc(pixels * factor, percent * factor);
    }

    public Length min(Length other) { return compare(other, Op.MIN); }
    public Length max(Length other) { return compare(other, Op.MAX); }

    private Length compare(Length other, Op op) {
        requireNumeric();
        other.requireNumeric();
        if (formula == null && other.formula == null && percent == other.percent) {
            return (op == Op.MIN ? pixels <= other.pixels : pixels >= other.pixels) ? this : other;
        }
        return new Length(Kind.CALC, 0, 0, new Formula(op, this, other, 0));
    }

    public boolean dependsOnPercentage() {
        return formula != null || isPercent() || percent != 0.0f;
    }

    /** Resolves a numeric length or fit-content limit using the containing size in pixels. */
    public float resolve(float basis) {
        if (formula != null) return formula.resolve(basis);
        return switch (kind) {
            case PX, FIT_CONTENT_PX -> pixels;
            case PERCENT, FIT_CONTENT_PERCENT, CALC, FIT_CONTENT_CALC -> pixels + basis * (percent / 100.0f);
            default -> Float.NaN;
        };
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
            && Float.floatToIntBits(percent) == Float.floatToIntBits(other.percent)
            && Objects.equals(formula, other.formula);
    }

    @Override
    public int hashCode() {
        return Objects.hash(kind, Float.floatToIntBits(pixels), Float.floatToIntBits(percent), formula);
    }

    @Override
    public String toString() {
        return switch (kind) {
            case PX -> pixels + "px";
            case PERCENT -> percent + "%";
            case AUTO -> "auto";
            case CALC -> formula == null ? "calc(" + pixels + "px + " + percent + "%)" : formula.toString();
            case MIN_CONTENT -> "min-content";
            case MAX_CONTENT -> "max-content";
            case FIT_CONTENT -> "fit-content";
            case FIT_CONTENT_PX -> "fit-content(" + pixels + "px)";
            case FIT_CONTENT_PERCENT -> "fit-content(" + percent + "%)";
            case FIT_CONTENT_CALC -> "fit-content(" + (formula == null ? calc(pixels, percent) : formula) + ")";
            case STRETCH -> "stretch";
            case CONTENT -> "content";
        };
    }
}
