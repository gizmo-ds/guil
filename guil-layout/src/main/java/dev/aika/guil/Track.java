package dev.aika.guil;

import java.util.Objects;

/**
 * Immutable CSS Grid track sizing function.
 * <p>
 * Percentage values use {@code 50} for {@code 50%}.
 */
public final class Track {

    /**
     * Minimum track sizing function kind.
     */
    public enum MinKind {
        PX,
        PERCENT,
        AUTO,
        MIN_CONTENT,
        MAX_CONTENT
    }

    /**
     * Maximum track sizing function kind.
     */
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

    /**
     * Creates a fixed pixel track ({@code minmax(px, px)}).
     *
     * @param pixels non-negative finite pixel value
     * @return track sizing function
     */
    public static Track px(float pixels) {
        if (!Float.isFinite(pixels) || pixels < 0.0f) {
            throw new IllegalArgumentException("Track.px must be finite and non-negative: " + pixels);
        }
        Length len = Length.px(pixels);
        return new Track(MinKind.PX, len, MaxKind.PX, len, 0.0f, false, false, false);
    }

    /**
     * Creates a percentage track where {@code 50} means {@code 50%}.
     *
     * @param percent non-negative finite percentage value
     * @return track sizing function
     */
    public static Track percent(float percent) {
        if (!Float.isFinite(percent) || percent < 0.0f) {
            throw new IllegalArgumentException("Track.percent must be finite and non-negative: " + percent);
        }
        Length len = Length.percent(percent);
        return new Track(MinKind.PERCENT, len, MaxKind.PERCENT, len, 0.0f, false, false, false);
    }

    /**
     * Returns an {@code auto} track.
     *
     * @return {@code auto} track
     */
    public static Track auto() {
        return AUTO;
    }

    /**
     * Creates a flexible {@code fr} track (equivalent to {@code minmax(auto, fr)}).
     *
     * @param fr non-negative finite flex factor
     * @return flexible track
     */
    public static Track fr(float fr) {
        if (!Float.isFinite(fr) || fr < 0.0f) {
            throw new IllegalArgumentException("Track.fr must be finite and non-negative: " + fr);
        }
        return new Track(MinKind.AUTO, Length.AUTO, MaxKind.FR, Length.AUTO, fr, false, true, false);
    }

    /**
     * Returns a {@code min-content} track.
     *
     * @return {@code min-content} track
     */
    public static Track minContent() {
        return MIN_CONTENT;
    }

    /**
     * Returns a {@code max-content} track.
     *
     * @return {@code max-content} track
     */
    public static Track maxContent() {
        return MAX_CONTENT;
    }

    /**
     * Creates a {@code fit-content(limit)} track.
     *
     * @param limit non-auto, non-negative pixel or percentage length
     * @return {@code fit-content} track
     */
    public static Track fitContent(Length limit) {
        Objects.requireNonNull(limit, "limit must not be null");
        if (limit.isAuto()) {
            throw new IllegalArgumentException("Track.fitContent limit cannot be auto");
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
     * Creates a {@code minmax(min, max)} track using the minimum function of {@code min}
     * and the maximum function of {@code max}.
     *
     * @param min minimum track sizing function (cannot be {@code minmax}, {@code fr}, or {@code fitContent})
     * @param max maximum track sizing function (cannot be {@code minmax} or {@code fitContent})
     * @return {@code minmax} track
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

    /**
     * Returns the minimum sizing kind.
     *
     * @return min kind
     */
    public MinKind minKind() {
        return minKind;
    }

    /**
     * Returns the minimum length (valid when {@link #minKind()} is {@code PX} or {@code PERCENT}).
     *
     * @return min length
     */
    public Length minLength() {
        return minLength;
    }

    /**
     * Returns the maximum sizing kind.
     *
     * @return max kind
     */
    public MaxKind maxKind() {
        return maxKind;
    }

    /**
     * Returns the maximum length (valid when {@link #maxKind()} is {@code PX}, {@code PERCENT}, or {@code FIT_CONTENT}).
     *
     * @return max length
     */
    public Length maxLength() {
        return maxLength;
    }

    /**
     * Returns the flex factor when {@link #maxKind()} is {@link MaxKind#FR}.
     *
     * @return flex factor
     */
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
            return switch (minKind) {
                case PX -> minLength.toString();
                case PERCENT -> minLength.toString();
                case AUTO -> "auto";
                case MIN_CONTENT -> "min-content";
                case MAX_CONTENT -> "max-content";
            };
        }
        return "minmax(" + minToString() + ", " + maxToString() + ")";
    }

    private String minToString() {
        return switch (minKind) {
            case PX, PERCENT -> minLength.toString();
            case AUTO -> "auto";
            case MIN_CONTENT -> "min-content";
            case MAX_CONTENT -> "max-content";
        };
    }

    private String maxToString() {
        return switch (maxKind) {
            case PX, PERCENT -> maxLength.toString();
            case AUTO -> "auto";
            case FR -> maxFr + "fr";
            case MIN_CONTENT -> "min-content";
            case MAX_CONTENT -> "max-content";
            case FIT_CONTENT -> "fit-content(" + maxLength + ")";
        };
    }
}
