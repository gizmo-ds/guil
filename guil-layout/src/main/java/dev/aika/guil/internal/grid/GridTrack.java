package dev.aika.guil.internal.grid;

import dev.aika.guil.Length;
import dev.aika.guil.Track;
import dev.aika.guil.internal.FloatMath;

/**
 * Internal grid track or gutter state matching Taffy v0.12.2 {@code grid_track.rs}.
 */
final class GridTrack {

    final boolean isGutter;
    boolean isCollapsed;

    Track.MinKind minKind;
    Length minLength;
    Track.MaxKind maxKind;
    Length maxLength;
    float maxFr;

    float offset;
    float baseSize;
    float growthLimit;
    float contentAlignmentAdjustment;

    float itemIncurredIncrease;
    float baseSizePlannedIncrease;
    float growthLimitPlannedIncrease;
    boolean infinitelyGrowable;

    /**
     * Resolved {@code fit-content()} limit of the max track sizing function, or infinity when it is not
     * {@code fit-content()} or its limit cannot be resolved. Resolved once per track sizing pass by
     * {@link #resolveFitContentLimit(float)}.
     */
    float fitContentLimit = Float.POSITIVE_INFINITY;

    private GridTrack(boolean isGutter, Track.MinKind minKind, Length minLength, Track.MaxKind maxKind, Length maxLength, float maxFr) {
        this.isGutter = isGutter;
        this.minKind = minKind;
        this.minLength = minLength;
        this.maxKind = maxKind;
        this.maxLength = maxLength;
        this.maxFr = maxFr;
    }

    static GridTrack of(Track track) {
        return new GridTrack(false, track.minKind(), track.minLength(), track.maxKind(), track.maxLength(), track.maxFr());
    }

    static GridTrack gutter(Length size) {
        Length.Kind k = size.kind();
        Track.MinKind minK = k == Length.Kind.PERCENT ? Track.MinKind.PERCENT : k == Length.Kind.AUTO ? Track.MinKind.AUTO : Track.MinKind.PX;
        Track.MaxKind maxK = k == Length.Kind.PERCENT ? Track.MaxKind.PERCENT : k == Length.Kind.AUTO ? Track.MaxKind.AUTO : Track.MaxKind.PX;
        return new GridTrack(true, minK, size, maxK, size, 0.0f);
    }

    void collapse() {
        isCollapsed = true;
        minKind = Track.MinKind.PX;
        minLength = Length.ZERO;
        maxKind = Track.MaxKind.PX;
        maxLength = Length.ZERO;
        maxFr = 0.0f;
        fitContentLimit = Float.POSITIVE_INFINITY;
    }

    boolean isFlexible() { return maxKind == Track.MaxKind.FR; }
    float flexFactor() { return maxKind == Track.MaxKind.FR ? maxFr : 0.0f; }

    boolean usesPercentage() { return minUsesPercentage() || maxUsesPercentage(); }
    boolean minUsesPercentage() { return minKind == Track.MinKind.PERCENT || (minLength != null && minLength.isCalc()); }
    boolean maxUsesPercentage() {
        return maxKind == Track.MaxKind.PERCENT || maxKind == Track.MaxKind.FIT_CONTENT || (maxLength != null && maxLength.isCalc());
    }

    boolean hasIntrinsicSizingFunction() { return minIsIntrinsic() || maxIsIntrinsic(); }
    boolean minIsIntrinsic() {
        return minKind == Track.MinKind.AUTO || minKind == Track.MinKind.MIN_CONTENT || minKind == Track.MinKind.MAX_CONTENT;
    }
    boolean maxIsIntrinsic() {
        return maxKind == Track.MaxKind.AUTO || maxKind == Track.MaxKind.MIN_CONTENT
            || maxKind == Track.MaxKind.MAX_CONTENT || maxKind == Track.MaxKind.FIT_CONTENT;
    }

    /**
     * Resolves the {@code fit-content()} limit of the max track sizing function once per track sizing pass.
     * Non-{@code fit-content()} tracks and unresolvable limits keep an infinite limit.
     */
    void resolveFitContentLimit(float axisInnerNodeSize) {
        if (maxKind != Track.MaxKind.FIT_CONTENT) {
            fitContentLimit = Float.POSITIVE_INFINITY;
            return;
        }
        float resolved = FloatMath.maybeResolve(maxLength, axisInnerNodeSize);
        fitContentLimit = Float.isNaN(resolved) ? Float.POSITIVE_INFINITY : resolved;
    }

    float minDefiniteValue(float parentSize) {
        return definiteMin(minKind, minLength, parentSize);
    }

    float maxDefiniteValue(float parentSize) {
        return definiteMax(maxKind, maxLength, parentSize);
    }

    static float definiteMin(Track.MinKind kind, Length len, float parentSize) {
        if (len != null && len.isCalc()) return FloatMath.maybeResolve(len, parentSize);
        if (kind == Track.MinKind.PX) return len.pixels();
        if (kind == Track.MinKind.PERCENT) return Float.isNaN(parentSize) ? Float.NaN : parentSize * (len.percent() / 100.0f);
        return Float.NaN;
    }

    static float definiteMax(Track.MaxKind kind, Length len, float parentSize) {
        if (len != null && len.isCalc()) return FloatMath.maybeResolve(len, parentSize);
        if (kind == Track.MaxKind.PX) return len.pixels();
        if (kind == Track.MaxKind.PERCENT) return Float.isNaN(parentSize) ? Float.NaN : parentSize * (len.percent() / 100.0f);
        return Float.NaN;
    }

    static float trackDefiniteValue(Track t, float parentSize) {
        float maxV = definiteMax(t.maxKind(), t.maxLength(), parentSize);
        float minV = definiteMin(t.minKind(), t.minLength(), parentSize);
        return FloatMath.isDefined(maxV) ? FloatMath.maybeMax(maxV, minV) : minV;
    }

    float minResolvedPercentageSize(float parentSize) {
        return minUsesPercentage() ? FloatMath.maybeResolve(minLength, parentSize) : Float.NaN;
    }

    float maxResolvedPercentageSize(float parentSize) {
        return (maxKind == Track.MaxKind.PERCENT || (maxLength != null && maxLength.isCalc()))
            ? FloatMath.maybeResolve(maxLength, parentSize) : Float.NaN;
    }

    float maxDefiniteLimit(float parentSize) {
        return maxKind == Track.MaxKind.FIT_CONTENT ? FloatMath.maybeResolve(maxLength, parentSize) : maxDefiniteValue(parentSize);
    }

    float fitContentLimit() {
        return fitContentLimit;
    }

    float fitContentLimitedGrowthLimit() {
        return FloatMath.f32Min(growthLimit, fitContentLimit);
    }
}
