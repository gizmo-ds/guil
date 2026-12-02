package dev.aika.guil.internal.grid;

import dev.aika.guil.Length;
import dev.aika.guil.Track;
import dev.aika.guil.internal.FloatMath;

/**
 * Internal grid track or gutter state matching Taffy v0.12.2 {@code grid_track.rs}.
 */
public final class GridTrack {

    public enum Kind {
        TRACK,
        GUTTER
    }

    public final Kind kind;
    public boolean isCollapsed = false;

    public Track.MinKind minKind;
    public Length minLength;
    public Track.MaxKind maxKind;
    public Length maxLength;
    public float maxFr;

    public float offset = 0.0f;
    public float baseSize = 0.0f;
    public float growthLimit = 0.0f;
    public float contentAlignmentAdjustment = 0.0f;

    public float itemIncurredIncrease = 0.0f;
    public float baseSizePlannedIncrease = 0.0f;
    public float growthLimitPlannedIncrease = 0.0f;
    public boolean infinitelyGrowable = false;

    private GridTrack(
        Kind kind,
        Track.MinKind minKind,
        Length minLength,
        Track.MaxKind maxKind,
        Length maxLength,
        float maxFr
    ) {
        this.kind = kind;
        this.minKind = minKind;
        this.minLength = minLength;
        this.maxKind = maxKind;
        this.maxLength = maxLength;
        this.maxFr = maxFr;
    }

    public static GridTrack of(Track track) {
        return new GridTrack(
            Kind.TRACK,
            track.minKind(),
            track.minLength(),
            track.maxKind(),
            track.maxLength(),
            track.maxFr()
        );
    }

    public static GridTrack gutter(Length size) {
        Track.MinKind minK = switch (size.kind()) {
            case PX -> Track.MinKind.PX;
            case PERCENT -> Track.MinKind.PERCENT;
            case CALC -> Track.MinKind.PX; // handled via length
            case AUTO -> Track.MinKind.AUTO;
        };
        Track.MaxKind maxK = switch (size.kind()) {
            case PX -> Track.MaxKind.PX;
            case PERCENT -> Track.MaxKind.PERCENT;
            case CALC -> Track.MaxKind.PX;
            case AUTO -> Track.MaxKind.AUTO;
        };
        return new GridTrack(Kind.GUTTER, minK, size, maxK, size, 0.0f);
    }

    public void collapse() {
        isCollapsed = true;
        minKind = Track.MinKind.PX;
        minLength = Length.ZERO;
        maxKind = Track.MaxKind.PX;
        maxLength = Length.ZERO;
        maxFr = 0.0f;
    }

    public boolean isFlexible() {
        return maxKind == Track.MaxKind.FR;
    }

    public float flexFactor() {
        return maxKind == Track.MaxKind.FR ? maxFr : 0.0f;
    }

    public boolean usesPercentage() {
        return minUsesPercentage() || maxUsesPercentage();
    }

    public boolean minUsesPercentage() {
        return (minKind == Track.MinKind.PERCENT || (minLength != null && minLength.isCalc()));
    }

    public boolean maxUsesPercentage() {
        return maxKind == Track.MaxKind.PERCENT
            || maxKind == Track.MaxKind.FIT_CONTENT
            || (maxLength != null && maxLength.isCalc());
    }

    public boolean hasIntrinsicSizingFunction() {
        return minIsIntrinsic() || maxIsIntrinsic();
    }

    public boolean minIsIntrinsic() {
        return minKind == Track.MinKind.AUTO
            || minKind == Track.MinKind.MIN_CONTENT
            || minKind == Track.MinKind.MAX_CONTENT;
    }

    public boolean maxIsIntrinsic() {
        return maxKind == Track.MaxKind.AUTO
            || maxKind == Track.MaxKind.MIN_CONTENT
            || maxKind == Track.MaxKind.MAX_CONTENT
            || maxKind == Track.MaxKind.FIT_CONTENT
            || maxKind == Track.MaxKind.FR;
    }

    public float minDefiniteValue(float parentSize) {
        if (minLength != null && minLength.isCalc()) {
            return FloatMath.maybeResolve(minLength, parentSize);
        }
        return switch (minKind) {
            case PX -> minLength.pixels();
            case PERCENT -> Float.isNaN(parentSize) ? Float.NaN : parentSize * (minLength.percent() / 100.0f);
            default -> Float.NaN;
        };
    }

    public float maxDefiniteValue(float parentSize) {
        if (maxLength != null && maxLength.isCalc()) {
            return FloatMath.maybeResolve(maxLength, parentSize);
        }
        return switch (maxKind) {
            case PX -> maxLength.pixels();
            case PERCENT -> Float.isNaN(parentSize) ? Float.NaN : parentSize * (maxLength.percent() / 100.0f);
            default -> Float.NaN;
        };
    }

    public float minResolvedPercentageSize(float parentSize) {
        if (minKind == Track.MinKind.PERCENT || (minLength != null && minLength.isCalc())) {
            return FloatMath.maybeResolve(minLength, parentSize);
        }
        return Float.NaN;
    }

    public float maxResolvedPercentageSize(float parentSize) {
        if (maxKind == Track.MaxKind.PERCENT || (maxLength != null && maxLength.isCalc())) {
            return FloatMath.maybeResolve(maxLength, parentSize);
        }
        return Float.NaN;
    }

    public float maxDefiniteLimit(float parentSize) {
        if (maxKind == Track.MaxKind.FIT_CONTENT) {
            return FloatMath.maybeResolve(maxLength, parentSize);
        }
        return maxDefiniteValue(parentSize);
    }

    public float fitContentLimit(float axisAvailableGridSpace) {
        if (maxKind == Track.MaxKind.FIT_CONTENT) {
            float resolved = FloatMath.maybeResolve(maxLength, axisAvailableGridSpace);
            return Float.isNaN(resolved) ? Float.POSITIVE_INFINITY : resolved;
        }
        return Float.POSITIVE_INFINITY;
    }

    public float fitContentLimitedGrowthLimit(float axisAvailableGridSpace) {
        return FloatMath.f32Min(growthLimit, fitContentLimit(axisAvailableGridSpace));
    }
}
