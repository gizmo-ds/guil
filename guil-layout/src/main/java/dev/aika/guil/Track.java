package dev.aika.guil;

import java.util.Objects;

/** Immutable CSS Grid track sizing function. Percentage values use {@code 50} for {@code 50%}. */
public final class Track {

    public enum MinKind {
        PX,
        PERCENT,
        AUTO,
        MIN_CONTENT,
        MAX_CONTENT
    }

    public enum MaxKind {
        PX,
        PERCENT,
        AUTO,
        FR,
        MIN_CONTENT,
        MAX_CONTENT,
        FIT_CONTENT
    }

    private static final Track AUTO = new Track(MinKind.AUTO, Length.AUTO, MaxKind.AUTO, Length.AUTO, 0.0f, false, false, false);
    private static final Track MIN_CONTENT = new Track(MinKind.MIN_CONTENT, Length.AUTO, MaxKind.MIN_CONTENT, Length.AUTO, 0.0f, false, false, false);
    private static final Track MAX_CONTENT = new Track(MinKind.MAX_CONTENT, Length.AUTO, MaxKind.MAX_CONTENT, Length.AUTO, 0.0f, false, false, false);

    private final MinKind minKind;
    private final Length minLength;
    private final MaxKind maxKind;
    private final Length maxLength;
    private final float maxFr;
    private final boolean explicitMinMax;
    private final boolean pureFr;
    private final boolean pureFitContent;

    private Track(
        MinKind minKind,
        Length minLength,
        MaxKind maxKind,
        Length maxLength,
        float maxFr,
        boolean explicitMinMax,
        boolean pureFr,
        boolean pureFitContent
    ) {
        this.minKind = minKind;
        this.minLength = minLength;
        this.maxKind = maxKind;
        this.maxLength = maxLength;
        this.maxFr = maxFr == 0.0f ? 0.0f : maxFr;
        this.explicitMinMax = explicitMinMax;
        this.pureFr = pureFr;
        this.pureFitContent = pureFitContent;
    }

    public static Track px(float pixels) {
        if (!Float.isFinite(pixels) || pixels < 0.0f) {
            throw new IllegalArgumentException("Track.px must be finite and non-negative: " + pixels);
        }
        Length len = Length.px(pixels);
        return new Track(MinKind.PX, len, MaxKind.PX, len, 0.0f, false, false, false);
    }

    /** Percentage track where {@code 50} means {@code 50%}. */
    public static Track percent(float percent) {
        if (!Float.isFinite(percent) || percent < 0.0f) {
            throw new IllegalArgumentException("Track.percent must be finite and non-negative: " + percent);
        }
        Length len = Length.percent(percent);
        return new Track(MinKind.PERCENT, len, MaxKind.PERCENT, len, 0.0f, false, false, false);
    }

    /** Fixed track whose calculated length is resolved against the grid container. */
    public static Track calc(Length length) {
        if (!length.isCalc()) throw new IllegalArgumentException("Expected a calculated length: " + length);
        return new Track(MinKind.PERCENT, length, MaxKind.PERCENT, length, 0.0f, false, false, false);
    }

    public static Track auto() {
        return AUTO;
    }

    /** Flexible {@code fr} track (equivalent to {@code minmax(auto, fr)}). */
    public static Track fr(float fr) {
        if (!Float.isFinite(fr) || fr < 0.0f) {
            throw new IllegalArgumentException("Track.fr must be finite and non-negative: " + fr);
        }
        return new Track(MinKind.AUTO, Length.AUTO, MaxKind.FR, Length.AUTO, fr, false, true, false);
    }

    public static Track minContent() {
        return MIN_CONTENT;
    }

    public static Track maxContent() {
        return MAX_CONTENT;
    }

    /** {@code fit-content(limit)} track with a pixel, percentage, or calculated limit. */
    public static Track fitContent(Length limit) {
        Objects.requireNonNull(limit, "limit must not be null");
        if (limit.isAuto()) {
            throw new IllegalArgumentException("Track.fitContent limit cannot be auto");
        }
        if (limit.isSizingKeyword()) {
            throw new IllegalArgumentException("Track.fitContent limit must be a length: " + limit);
        }
        if (limit.isPx() && limit.pixels() < 0.0f) {
            throw new IllegalArgumentException("Track.fitContent pixel limit must be non-negative: " + limit.pixels());
        }
        if (limit.isPercent() && limit.percent() < 0.0f) {
            throw new IllegalArgumentException("Track.fitContent percent limit must be non-negative: " + limit.percent());
        }
        return new Track(MinKind.AUTO, Length.AUTO, MaxKind.FIT_CONTENT, limit, 0.0f, false, false, true);
    }

    /**
     * {@code minmax(min, max)} track; {@code min} cannot be {@code fr}, {@code fit-content}, or nested {@code minmax},
     * and {@code max} cannot be {@code fit-content} or nested {@code minmax}.
     */
    public static Track minmax(Track min, Track max) {
        Objects.requireNonNull(min, "min must not be null");
        Objects.requireNonNull(max, "max must not be null");
        if (min.explicitMinMax || min.pureFr || min.pureFitContent) {
            throw new IllegalArgumentException("Invalid min track in Track.minmax: " + min);
        }
        if (max.explicitMinMax || max.pureFitContent) {
            throw new IllegalArgumentException("Invalid max track in Track.minmax: " + max);
        }
        return new Track(min.minKind, min.minLength, max.maxKind, max.maxLength, max.maxFr, true, false, false);
    }

    public MinKind minKind() {
        return minKind;
    }

    public Length minLength() {
        return minLength;
    }

    public MaxKind maxKind() {
        return maxKind;
    }

    public Length maxLength() {
        return maxLength;
    }

    public float maxFr() {
        return maxFr;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Track other)) return false;
        return minKind == other.minKind
            && maxKind == other.maxKind
            && Float.floatToIntBits(maxFr) == Float.floatToIntBits(other.maxFr)
            && Objects.equals(minLength, other.minLength)
            && Objects.equals(maxLength, other.maxLength);
    }

    @Override
    public int hashCode() {
        return Objects.hash(minKind, minLength, maxKind, maxLength, Float.floatToIntBits(maxFr));
    }

    @Override
    public String toString() {
        if (pureFr) {
            return maxFr + "fr";
        }
        if (pureFitContent) {
            return "fit-content(" + maxLength + ")";
        }
        if (!explicitMinMax) {
            return minToString();
        }
        return "minmax(" + minToString() + ", " + maxToString() + ")";
    }

    private String minToString() {
        if (minKind == MinKind.PX || minKind == MinKind.PERCENT) return minLength.toString();
        if (minKind == MinKind.AUTO) return "auto";
        return minKind == MinKind.MIN_CONTENT ? "min-content" : "max-content";
    }

    private String maxToString() {
        if (maxKind == MaxKind.PX || maxKind == MaxKind.PERCENT) return maxLength.toString();
        if (maxKind == MaxKind.AUTO) return "auto";
        if (maxKind == MaxKind.FR) return maxFr + "fr";
        if (maxKind == MaxKind.MIN_CONTENT) return "min-content";
        if (maxKind == MaxKind.MAX_CONTENT) return "max-content";
        return "fit-content(" + maxLength + ")";
    }
}
