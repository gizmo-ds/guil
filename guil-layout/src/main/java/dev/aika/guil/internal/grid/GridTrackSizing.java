package dev.aika.guil.internal.grid;

import dev.aika.guil.*;
import dev.aika.guil.internal.*;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * CSS Grid track sizing algorithm matching Taffy v0.12.2 {@code track_sizing.rs}.
 */
public final class GridTrackSizing {

    private GridTrackSizing() {
    }

    @FunctionalInterface
    public interface TrackPredicate {
        boolean test(GridTrack track);
    }

    @FunctionalInterface
    public interface TrackFloatFn {
        float apply(GridTrack track);
    }

    public static void resolveItemTrackIndexes(
        ArrayList<GridItem> items,
        GridTrackCounts colCounts,
        GridTrackCounts rowCounts
    ) {
        for (GridItem item : items) {
            item.colIdxStart = GridCoordinates.originZeroToTrackVecIndex(item.colStart, colCounts);
            item.colIdxEnd = GridCoordinates.originZeroToTrackVecIndex(item.colEnd, colCounts);
            item.rowIdxStart = GridCoordinates.originZeroToTrackVecIndex(item.rowStart, rowCounts);
            item.rowIdxEnd = GridCoordinates.originZeroToTrackVecIndex(item.rowEnd, rowCounts);
        }
    }

    public static void determineIfItemCrossesFlexibleOrIntrinsicTracks(
        ArrayList<GridItem> items,
        List<GridTrack> columns,
        List<GridTrack> rows
    ) {
        for (GridItem item : items) {
            item.crossesFlexibleColumn = false;
            item.crossesIntrinsicColumn = false;
            for (int c = item.colIdxStart + 1; c < item.colIdxEnd; c++) {
                GridTrack t = columns.get(c);
                if (t.isFlexible()) item.crossesFlexibleColumn = true;
                if (t.hasIntrinsicSizingFunction()) item.crossesIntrinsicColumn = true;
            }
            item.crossesFlexibleRow = false;
            item.crossesIntrinsicRow = false;
            for (int r = item.rowIdxStart + 1; r < item.rowIdxEnd; r++) {
                GridTrack t = rows.get(r);
                if (t.isFlexible()) item.crossesFlexibleRow = true;
                if (t.hasIntrinsicSizingFunction()) item.crossesIntrinsicRow = true;
            }
        }
    }

    public static void trackSizingAlgorithm(
        LayoutTransaction tx,
        boolean isRowAxis,
        float axisMinSize,
        float axisMaxSize,
        Justify axisAlignment,
        Justify otherAxisAlignment,
        AvailableSpace availGridW,
        AvailableSpace availGridH,
        float innerNodeW,
        float innerNodeH,
        List<GridTrack> axisTracks,
        List<GridTrack> otherAxisTracks,
        ArrayList<GridItem> items,
        GridItem.TrackEstimateFn estimateFn,
        boolean hasBaselineAlignedItem,
        Direction parentDir
    ) {
        float axisInner = isRowAxis ? innerNodeH : innerNodeW;
        float percentageBasis = FloatMath.or(axisInner, axisMinSize);
        initializeTrackSizes(axisTracks, percentageBasis);
        for (GridTrack t : axisTracks) {
            t.resolveFitContentLimit(axisInner);
        }

        if (hasBaselineAlignedItem) {
            resolveItemBaselines(tx, isRowAxis, items, innerNodeW, innerNodeH, parentDir);
        }

        boolean allEqual = true;
        for (GridTrack t : axisTracks) {
            // Tracks with an intrinsic min track sizing function can still grow beyond a fixed growth
            // limit (e.g. minmax(auto, 0px)), so they cannot be skipped.
            if (t.baseSize != t.growthLimit || Float.isNaN(t.minDefiniteValue(percentageBasis))) {
                allEqual = false;
                break;
            }
        }
        if (allEqual) {
            return;
        }

        float otherInner = isRowAxis ? innerNodeW : innerNodeH;
        float gutterAdjust = computeAlignmentGutterAdjustment(otherAxisAlignment, otherInner, estimateFn, otherAxisTracks);
        if (otherAxisTracks.size() > 3) {
            for (int i = 2; i < otherAxisTracks.size(); i += 2) {
                otherAxisTracks.get(i).contentAlignmentAdjustment = gutterAdjust;
            }
        }

        AvailableSpace axisAvailGridSpace = isRowAxis ? availGridH : availGridW;
        resolveIntrinsicTrackSizes(
            tx, isRowAxis, axisTracks, otherAxisTracks, items,
            axisAvailGridSpace, innerNodeW, innerNodeH, estimateFn, parentDir
        );

        maximiseTracks(axisTracks, axisAvailGridSpace);

        AvailableSpace expansionAvail;
        if (FloatMath.isDefined(axisInner)) {
            expansionAvail = AvailableSpace.available(axisInner);
        } else {
            // MinContent is preserved only on the inline axis; the block axis treats it as MaxContent.
            expansionAvail = (!isRowAxis && axisAvailGridSpace == AvailableSpace.Intrinsic.MIN_CONTENT)
                ? AvailableSpace.minContent()
                : AvailableSpace.maxContent();
        }

        expandFlexibleTracks(tx, isRowAxis, axisTracks, otherAxisTracks, items,
            axisMinSize, axisMaxSize, expansionAvail, innerNodeW, innerNodeH, estimateFn, parentDir);

        if (axisAlignment == Justify.STRETCH) {
            stretchAutoTracks(axisTracks, axisMinSize, expansionAvail);
        }
    }

    private static void initializeTrackSizes(List<GridTrack> tracks, float percentageBasis) {
        for (GridTrack t : tracks) {
            t.baseSize = FloatMath.or(t.minDefiniteValue(percentageBasis), 0.0f);
            t.growthLimit = FloatMath.or(t.maxDefiniteValue(percentageBasis), Float.POSITIVE_INFINITY);
            if (t.growthLimit < t.baseSize) {
                t.growthLimit = t.baseSize;
            }
        }
    }

    private static float computeAlignmentGutterAdjustment(
        Justify alignment,
        float axisInnerNodeSize,
        GridItem.TrackEstimateFn estimateFn,
        List<GridTrack> tracks
    ) {
        if (tracks.size() <= 1 || Float.isNaN(axisInnerNodeSize)) {
            return 0.0f;
        }
        Justify kw = Alignment.bareKeyword(alignment);
        // Distributed alignments give every edge an outer gap and every pair of tracks an inner gap;
        // the remaining keywords only push the whole grid, so they carry an outer gap alone.
        int outerWeight = 0;
        int innerWeight = 0;
        if (kw == Justify.SPACE_EVENLY) {
            outerWeight = 1;
            innerWeight = 1;
        } else if (kw == Justify.SPACE_AROUND) {
            outerWeight = 1;
            innerWeight = 2;
        } else if (kw == Justify.SPACE_BETWEEN) {
            innerWeight = 1;
        } else if (kw == Justify.START || kw == Justify.FLEX_START || kw == Justify.END
            || kw == Justify.FLEX_END || kw == Justify.CENTER) {
            outerWeight = 1;
        }
        if (innerWeight == 0) {
            return 0.0f;
        }

        float sum = 0.0f;
        for (GridTrack track : tracks) {
            float est = estimateFn.estimate(track, axisInnerNodeSize);
            if (Float.isNaN(est)) {
                sum = Float.NaN;
                break;
            }
            sum += est;
        }
        float freeSpace = Float.isNaN(sum) ? 0.0f : FloatMath.f32Max(0.0f, axisInnerNodeSize - sum);
        int weightedCount = (((tracks.size() - 3) / 2) * innerWeight) + (2 * outerWeight);
        return (freeSpace / weightedCount) * innerWeight;
    }

    private static void resolveItemBaselines(
        LayoutTransaction tx,
        boolean isRowAxis,
        ArrayList<GridItem> items,
        float innerW,
        float innerH,
        Direction parentDir
    ) {
        items.sort(Comparator.comparingInt(item -> isRowAxis ? item.colStart : item.rowStart));
        int i = 0;
        while (i < items.size()) {
            int curGroup = isRowAxis ? items.get(i).colStart : items.get(i).rowStart;
            int end = i + 1;
            while (end < items.size() && (isRowAxis ? items.get(end).colStart : items.get(end).rowStart) == curGroup) {
                end++;
            }
            int baselineCount = 0;
            for (int k = i; k < end; k++) {
                if (items.get(k).participatesInBaselineAlignment()) {
                    baselineCount++;
                }
            }
            if (baselineCount > 1) {
                float maxBaseline = 0.0f;
                for (int k = i; k < end; k++) {
                    GridItem item = items.get(k);
                    if (!item.participatesInBaselineAlignment()) continue;
                    Direction childDir = item.node.style.direction == Direction.INHERIT ? parentDir : item.node.style.direction;
                    LayoutOutput out = LayoutEngine.performChildLayout(tx, item.node, new LayoutInput(
                        LayoutInput.RUN_PERFORM_LAYOUT,
                        LayoutInput.SIZE_INHERENT,
                        LayoutInput.AXIS_BOTH,
                        Float.NaN, Float.NaN, innerW, innerH,
                        AvailableSpace.minContent(), AvailableSpace.minContent(),
                        false, false, childDir
                    ));
                    float baseline = Alignment.childFirstBaseline(out.firstBaselineY, out.height, item.node.style.overflowY);
                    float b = FloatMath.or(baseline, out.height)
                        + FloatMath.resolveOrZero(item.node.style.marginTop, innerW);
                    item.baseline = b;
                    maxBaseline = Math.max(maxBaseline, b);
                }
                for (int k = i; k < end; k++) {
                    GridItem item = items.get(k);
                    if (!item.participatesInBaselineAlignment()) continue;
                    float shim = maxBaseline - item.baseline;
                    if (shim != item.baselineShim) {
                        item.baselineShim = shim;
                        item.cachedMinContentH = Float.NaN;
                        item.cachedMinimumH = Float.NaN;
                        item.cachedMaxContentH = Float.NaN;
                    }
                }
            }
            i = end;
        }
    }

    private static void resolveIntrinsicTrackSizes(
        LayoutTransaction tx,
        boolean isRowAxis,
        List<GridTrack> axisTracks,
        List<GridTrack> otherAxisTracks,
        ArrayList<GridItem> items,
        AvailableSpace axisAvailGridSpace,
        float innerNodeW,
        float innerNodeH,
        GridItem.TrackEstimateFn estimateFn,
        Direction parentDir
    ) {
        // The flexible items share one batch. Only the non-flexible items need span ordering.
        int nonFlexibleCount = 0;
        boolean needsSort = false;
        for (int i = 0; i < items.size(); i++) {
            GridItem item = items.get(i);
            if (!item.crossesFlexibleTrack(isRowAxis)) {
                needsSort |= item.span(isRowAxis) > 1;
                if (i != nonFlexibleCount) {
                    GridItem displaced = items.set(nonFlexibleCount, item);
                    items.set(i, displaced);
                }
                nonFlexibleCount++;
            }
        }
        if (needsSort) {
            items.subList(0, nonFlexibleCount).sort(Comparator.comparingInt(item -> item.span(isRowAxis)));
        }

        float axisInner = isRowAxis ? innerNodeH : innerNodeW;

        int idx = 0;
        while (idx < items.size()) {
            GridItem first = items.get(idx);
            boolean isFlex = idx == nonFlexibleCount;
            int span = first.span(isRowAxis);
            int batchEnd = isFlex ? items.size() : idx + 1;
            if (!isFlex) {
                while (batchEnd < nonFlexibleCount && items.get(batchEnd).span(isRowAxis) == span) {
                    batchEnd++;
                }
            }

            if (!isFlex && span == 1) {
                for (int k = idx; k < batchEnd; k++) {
                    GridItem item = items.get(k);
                    int trackIndex = item.idxStart(isRowAxis) + 1;
                    GridTrack track = axisTracks.get(trackIndex);
                    Overflow ov = isRowAxis ? item.node.style.overflowY : item.node.style.overflowX;

                    float newBaseSize = track.baseSize;
                    if (track.minKind == Track.MinKind.MIN_CONTENT) {
                        newBaseSize = FloatMath.f32Max(track.baseSize, itemMinContent(tx, item, isRowAxis, axisTracks, otherAxisTracks, innerNodeW, innerNodeH, estimateFn, parentDir));
                    } else if (track.minKind == Track.MinKind.MAX_CONTENT) {
                        newBaseSize = FloatMath.f32Max(track.baseSize, itemMaxContent(tx, item, isRowAxis, axisTracks, otherAxisTracks, innerNodeW, innerNodeH, estimateFn, parentDir));
                    } else if (behavesAsAuto(track, axisInner)) {
                        float space;
                        if ((axisAvailGridSpace == AvailableSpace.Intrinsic.MIN_CONTENT || axisAvailGridSpace == AvailableSpace.Intrinsic.MAX_CONTENT)
                            && !FloatMath.isScrollContainer(ov)) {
                            float minC = itemMinimum(tx, item, isRowAxis, axisTracks, otherAxisTracks, innerNodeW, innerNodeH, estimateFn, parentDir);
                            float minContentC = itemMinContent(tx, item, isRowAxis, axisTracks, otherAxisTracks, innerNodeW, innerNodeH, estimateFn, parentDir);
                            float limit = track.maxDefiniteLimit(axisInner);
                            space = FloatMath.f32Max(FloatMath.maybeMin(minContentC, limit), minC);
                        } else {
                            space = itemMinimum(tx, item, isRowAxis, axisTracks, otherAxisTracks, innerNodeW, innerNodeH, estimateFn, parentDir);
                        }
                        newBaseSize = FloatMath.f32Max(track.baseSize, space);
                    }

                    track.baseSize = newBaseSize;

                    // Computing a contribution measures the child, so only compute the ones that are used.
                    // The min-content contribution is still computed for every item in an intrinsic track,
                    // because the re-run check compares each item's min-content contribution against the cache.
                    boolean isScroll = FloatMath.isScrollContainer(ov);
                    float minContent = track.hasIntrinsicSizingFunction()
                        ? itemMinContent(tx, item, isRowAxis, axisTracks, otherAxisTracks, innerNodeW, innerNodeH, estimateFn, parentDir)
                        : Float.NaN;

                    if (track.maxKind == Track.MaxKind.FIT_CONTENT) {
                        float fcLimit = track.fitContentLimit();
                        float maxContent = FloatMath.f32Min(itemMaxContent(tx, item, isRowAxis, axisTracks, otherAxisTracks, innerNodeW, innerNodeH, estimateFn, parentDir), fcLimit);
                        // Non-scroll items also raise the growth limit to their min-content contribution.
                        float planned = FloatMath.isDefined(minContent) && !isScroll
                            ? FloatMath.f32Max(minContent, maxContent)
                            : maxContent;
                        track.growthLimitPlannedIncrease = FloatMath.f32Max(track.growthLimitPlannedIncrease, planned);
                    } else if (isMaxContentAlike(track) || (track.maxUsesPercentage() && Float.isNaN(axisInner))) {
                        track.growthLimitPlannedIncrease = FloatMath.f32Max(track.growthLimitPlannedIncrease,
                            itemMaxContent(tx, item, isRowAxis, axisTracks, otherAxisTracks, innerNodeW, innerNodeH, estimateFn, parentDir));
                    } else if (track.maxIsIntrinsic() && FloatMath.isDefined(minContent)) {
                        track.growthLimitPlannedIncrease = FloatMath.f32Max(track.growthLimitPlannedIncrease, minContent);
                    }
                }

                for (GridTrack t : axisTracks) {
                    if (t.growthLimitPlannedIncrease > 0.0f) {
                        t.growthLimit = Float.isInfinite(t.growthLimit)
                            ? t.growthLimitPlannedIncrease
                            : FloatMath.f32Max(t.growthLimit, t.growthLimitPlannedIncrease);
                    }
                    t.infinitelyGrowable = false;
                    t.growthLimitPlannedIncrease = 0.0f;
                    if (t.growthLimit < t.baseSize) {
                        t.growthLimit = t.baseSize;
                    }
                }
                idx = batchEnd;
                continue;
            }

            // 1. Intrinsic minimums
            for (int k = idx; k < batchEnd; k++) {
                GridItem item = items.get(k);
                if (!item.crossesIntrinsicTrack(isRowAxis)) continue;
                Overflow ov = isRowAxis ? item.node.style.overflowY : item.node.style.overflowX;
                float space;
                if ((axisAvailGridSpace == AvailableSpace.Intrinsic.MIN_CONTENT || axisAvailGridSpace == AvailableSpace.Intrinsic.MAX_CONTENT)
                    && !FloatMath.isScrollContainer(ov)) {
                    float minC = itemMinimum(tx, item, isRowAxis, axisTracks, otherAxisTracks, innerNodeW, innerNodeH, estimateFn, parentDir);
                    float minContentC = itemMinContent(tx, item, isRowAxis, axisTracks, otherAxisTracks, innerNodeW, innerNodeH, estimateFn, parentDir);
                    float limit = item.spannedTrackLimit(isRowAxis, axisTracks, axisInner);
                    float limitedMinContent = FloatMath.f32Max(FloatMath.maybeMin(minContentC, limit), minC);
                    if (isFlex) {
                        // Content-derived contributions reach the flexible tracks only in proportion to the
                        // crossed flex factor sum, clamped at one; the item's minimum contribution is a floor.
                        List<GridTrack> spanned = axisTracks.subList(item.idxStart(isRowAxis) + 1, item.idxEnd(isRowAxis));
                        float inflexibleSizes = 0.0f;
                        for (GridTrack track : spanned) {
                            if (!track.isFlexible()) {
                                inflexibleSizes += track.baseSize;
                            }
                        }
                        float scale = FloatMath.f32Min(crossedFlexFactorSum(spanned), 1.0f);
                        float excess = FloatMath.f32Max(limitedMinContent - inflexibleSizes, 0.0f);
                        space = FloatMath.f32Max(minC, inflexibleSizes + excess * scale);
                    } else {
                        space = limitedMinContent;
                    }
                } else {
                    space = itemMinimum(tx, item, isRowAxis, axisTracks, otherAxisTracks, innerNodeW, innerNodeH, estimateFn, parentDir);
                }
                if (space > 0.0f) {
                    List<GridTrack> sub = axisTracks.subList(item.idxStart(isRowAxis) + 1, item.idxEnd(isRowAxis));
                    TrackPredicate isAffected = t -> Float.isNaN(t.minDefiniteValue(axisInner));
                    TrackFloatFn limitFn = FloatMath.isScrollContainer(ov)
                        ? t -> t.fitContentLimitedGrowthLimit()
                        : t -> t.growthLimit;
                    distributeItemSpaceToBaseSize(isFlex, space, sub, isAffected, limitFn, true);
                }
            }
            flushPlannedBase(axisTracks);

            // 2. Content-based minimums
            for (int k = idx; k < batchEnd; k++) {
                GridItem item = items.get(k);
                if (!item.spansTrackMatching(isRowAxis, axisTracks,
                        t -> t.minKind == Track.MinKind.MIN_CONTENT || t.minKind == Track.MinKind.MAX_CONTENT)) {
                    continue;
                }
                float space = itemMinContent(tx, item, isRowAxis, axisTracks, otherAxisTracks, innerNodeW, innerNodeH, estimateFn, parentDir);
                if (space > 0.0f) {
                    Overflow ov = isRowAxis ? item.node.style.overflowY : item.node.style.overflowX;
                    List<GridTrack> sub = axisTracks.subList(item.idxStart(isRowAxis) + 1, item.idxEnd(isRowAxis));
                    TrackPredicate isAffected = t -> t.minKind == Track.MinKind.MIN_CONTENT || t.minKind == Track.MinKind.MAX_CONTENT;
                    TrackFloatFn limitFn = FloatMath.isScrollContainer(ov)
                        ? t -> t.fitContentLimitedGrowthLimit()
                        : t -> t.growthLimit;
                    distributeItemSpaceToBaseSize(isFlex, space, sub, isAffected, limitFn, true);
                }
            }
            flushPlannedBase(axisTracks);

            // 3. Max-content minimums
            if (axisAvailGridSpace == AvailableSpace.Intrinsic.MAX_CONTENT) {
                for (int k = idx; k < batchEnd; k++) {
                    GridItem item = items.get(k);
                    // Only items that can grow a spanned track's base size in this step need measuring.
                    if (!item.spansTrackMatching(isRowAxis, axisTracks,
                            t -> (t.minKind == Track.MinKind.AUTO && t.maxKind != Track.MaxKind.MIN_CONTENT)
                                || t.minKind == Track.MinKind.MAX_CONTENT)) {
                        continue;
                    }
                    float maxContentC = itemMaxContent(tx, item, isRowAxis, axisTracks, otherAxisTracks, innerNodeW, innerNodeH, estimateFn, parentDir);
                    float limit = item.spannedTrackLimit(isRowAxis, axisTracks, axisInner);
                    float space = FloatMath.maybeMin(maxContentC, limit);
                    List<GridTrack> sub = axisTracks.subList(item.idxStart(isRowAxis) + 1, item.idxEnd(isRowAxis));
                    if (isFlex) {
                        // Same flex-factor proportion as the intrinsic minimums step.
                        float inflexibleSizes = 0.0f;
                        for (GridTrack track : sub) {
                            if (!track.isFlexible()) {
                                inflexibleSizes += track.baseSize;
                            }
                        }
                        float scale = FloatMath.f32Min(crossedFlexFactorSum(sub), 1.0f);
                        space = inflexibleSizes + FloatMath.f32Max(space - inflexibleSizes, 0.0f) * scale;
                    }
                    if (space > 0.0f) {
                        boolean anyMaxContentMin = false;
                        for (GridTrack track : sub) {
                            if (track.minKind == Track.MinKind.MAX_CONTENT) {
                                anyMaxContentMin = true;
                                break;
                            }
                        }
                        if (anyMaxContentMin) {
                            distributeItemSpaceToBaseSize(isFlex, space, sub,
                                t -> t.minKind == Track.MinKind.MAX_CONTENT,
                                t -> Float.POSITIVE_INFINITY, false);
                        } else {
                            distributeItemSpaceToBaseSize(isFlex, space, sub,
                                t -> t.minKind == Track.MinKind.AUTO && t.maxKind != Track.MaxKind.MIN_CONTENT,
                                t -> t.fitContentLimitedGrowthLimit(), false);
                        }
                    }
                }
                flushPlannedBase(axisTracks);
            }

            for (int k = idx; k < batchEnd; k++) {
                GridItem item = items.get(k);
                if (!item.spansTrackMatching(isRowAxis, axisTracks, t -> t.minKind == Track.MinKind.MAX_CONTENT)) continue;
                float space = itemMaxContent(tx, item, isRowAxis, axisTracks, otherAxisTracks, innerNodeW, innerNodeH, estimateFn, parentDir);
                if (space > 0.0f) {
                    List<GridTrack> sub = axisTracks.subList(item.idxStart(isRowAxis) + 1, item.idxEnd(isRowAxis));
                    distributeItemSpaceToBaseSize(isFlex, space, sub,
                        t -> t.minKind == Track.MinKind.MAX_CONTENT,
                        t -> t.growthLimit, false);
                }
            }
            flushPlannedBase(axisTracks);

            for (GridTrack t : axisTracks) {
                if (t.growthLimit < t.baseSize) {
                    t.growthLimit = t.baseSize;
                }
            }

            if (!isFlex) {
                for (int k = idx; k < batchEnd; k++) {
                    GridItem item = items.get(k);
                    if (!item.spansTrackMatching(isRowAxis, axisTracks, t -> Float.isNaN(t.maxDefiniteValue(axisInner)))) {
                        continue;
                    }
                    float space = itemMinContent(tx, item, isRowAxis, axisTracks, otherAxisTracks, innerNodeW, innerNodeH, estimateFn, parentDir);
                    if (space > 0.0f) {
                        List<GridTrack> sub = axisTracks.subList(item.idxStart(isRowAxis) + 1, item.idxEnd(isRowAxis));
                        distributeItemSpaceToGrowthLimit(space, sub,
                            t -> Float.isNaN(t.maxDefiniteValue(axisInner)));
                    }
                }
                flushPlannedGrowthLimit(axisTracks, true);

                for (int k = idx; k < batchEnd; k++) {
                    GridItem item = items.get(k);
                    if (!item.spansTrackMatching(isRowAxis, axisTracks,
                            t -> isMaxContentAlike(t) || (t.maxUsesPercentage() && Float.isNaN(axisInner)))) {
                        continue;
                    }
                    float space = itemMaxContent(tx, item, isRowAxis, axisTracks, otherAxisTracks, innerNodeW, innerNodeH, estimateFn, parentDir);
                    if (space > 0.0f) {
                        List<GridTrack> sub = axisTracks.subList(item.idxStart(isRowAxis) + 1, item.idxEnd(isRowAxis));
                        distributeItemSpaceToGrowthLimit(space, sub,
                            t -> isMaxContentAlike(t) || (t.maxUsesPercentage() && Float.isNaN(axisInner)));
                    }
                }
                flushPlannedGrowthLimit(axisTracks, false);
            }

            idx = batchEnd;
        }

        for (GridTrack t : axisTracks) {
            if (Float.isInfinite(t.growthLimit)) {
                t.growthLimit = t.baseSize;
            }
        }
    }

    private static boolean isMaxContentAlike(GridTrack t) {
        return t.maxKind == Track.MaxKind.AUTO
            || t.maxKind == Track.MaxKind.MAX_CONTENT
            || t.maxKind == Track.MaxKind.FIT_CONTENT;
    }

    /**
     * A percentage-dependent minimum behaves as {@code auto} while the axis inner size is indefinite.
     */
    static boolean behavesAsAuto(GridTrack t, float axisInner) {
        return t.minKind == Track.MinKind.AUTO
            || (Float.isNaN(axisInner) && t.minUsesPercentage());
    }

    /** Sum of the flex factors of the flexible tracks among the given tracks. */
    private static float crossedFlexFactorSum(List<GridTrack> tracks) {
        float sum = 0.0f;
        for (GridTrack t : tracks) {
            if (t.isFlexible()) {
                sum += t.flexFactor();
            }
        }
        return sum;
    }

    private static float itemMinContent(
        LayoutTransaction tx,
        GridItem item,
        boolean isRowAxis,
        List<GridTrack> axisTracks,
        List<GridTrack> otherAxisTracks,
        float innerW,
        float innerH,
        GridItem.TrackEstimateFn estimateFn,
        Direction parentDir
    ) {
        item.computeGridAreaSizeCached(isRowAxis, axisTracks, otherAxisTracks, innerW, innerH, estimateFn);
        float availW = isRowAxis ? item.cachedGridAreaW : Float.NaN;
        float availH = isRowAxis ? Float.NaN : item.cachedGridAreaH;
        float c = item.minContentContributionCached(tx, isRowAxis, item.cachedGridAreaW, item.cachedGridAreaH, availW, availH, parentDir);
        float mar = isRowAxis ? item.marginsVerticalSumWithShim(availW) : item.marginsHorizontalSumWithShim(availW);
        return c + mar;
    }

    private static float itemMaxContent(
        LayoutTransaction tx,
        GridItem item,
        boolean isRowAxis,
        List<GridTrack> axisTracks,
        List<GridTrack> otherAxisTracks,
        float innerW,
        float innerH,
        GridItem.TrackEstimateFn estimateFn,
        Direction parentDir
    ) {
        item.computeGridAreaSizeCached(isRowAxis, axisTracks, otherAxisTracks, innerW, innerH, estimateFn);
        float availW = isRowAxis ? item.cachedGridAreaW : Float.NaN;
        float availH = isRowAxis ? Float.NaN : item.cachedGridAreaH;
        float c = item.maxContentContributionCached(tx, isRowAxis, item.cachedGridAreaW, item.cachedGridAreaH, availW, availH, parentDir);
        float mar = isRowAxis ? item.marginsVerticalSumWithShim(availW) : item.marginsHorizontalSumWithShim(availW);
        return c + mar;
    }

    private static float itemMinimum(
        LayoutTransaction tx,
        GridItem item,
        boolean isRowAxis,
        List<GridTrack> axisTracks,
        List<GridTrack> otherAxisTracks,
        float innerW,
        float innerH,
        GridItem.TrackEstimateFn estimateFn,
        Direction parentDir
    ) {
        item.computeGridAreaSizeCached(isRowAxis, axisTracks, otherAxisTracks, innerW, innerH, estimateFn);
        float availW = isRowAxis ? item.cachedGridAreaW : Float.NaN;
        float c = item.minimumContributionCached(tx, isRowAxis, axisTracks, item.cachedGridAreaW, item.cachedGridAreaH, innerW, innerH, parentDir);
        float mar = isRowAxis ? item.marginsVerticalSumWithShim(availW) : item.marginsHorizontalSumWithShim(availW);
        return c + mar;
    }

    private static void flushPlannedBase(List<GridTrack> tracks) {
        for (GridTrack t : tracks) {
            t.baseSize += t.baseSizePlannedIncrease;
            t.baseSizePlannedIncrease = 0.0f;
        }
    }

    private static void flushPlannedGrowthLimit(List<GridTrack> tracks, boolean setInfinitelyGrowable) {
        for (GridTrack t : tracks) {
            if (t.growthLimitPlannedIncrease > 0.0f) {
                t.growthLimit = Float.isInfinite(t.growthLimit)
                    ? (t.baseSize + t.growthLimitPlannedIncrease)
                    : (t.growthLimit + t.growthLimitPlannedIncrease);
                t.infinitelyGrowable = setInfinitelyGrowable;
            } else {
                t.infinitelyGrowable = false;
            }
            t.growthLimitPlannedIncrease = 0.0f;
        }
    }

    private static void distributeItemSpaceToBaseSize(
        boolean isFlex,
        float space,
        List<GridTrack> tracks,
        TrackPredicate trackIsAffected,
        TrackFloatFn trackLimit,
        boolean isMinimumType
    ) {
        TrackPredicate affected;
        TrackFloatFn proportion;
        if (isFlex) {
            affected = t -> t.isFlexible() && trackIsAffected.test(t);
            // The flex factor proportion is the sum over the *affected* spanned tracks only.
            float affectedFlexFactorSum = 0.0f;
            for (GridTrack t : tracks) {
                if (affected.test(t)) {
                    affectedFlexFactorSum += t.flexFactor();
                }
            }
            proportion = affectedFlexFactorSum != 0.0f ? GridTrack::flexFactor : (t -> 1.0f);
        } else {
            affected = trackIsAffected;
            proportion = t -> 1.0f;
        }

        boolean anyAffected = false;
        float trackSizes = 0.0f;
        for (GridTrack t : tracks) {
            trackSizes += t.baseSize;
            if (affected.test(t)) anyAffected = true;
        }
        if (space == 0.0f || !anyAffected) {
            return;
        }

        float extraSpace = FloatMath.f32Max(0.0f, space - trackSizes);
        extraSpace = distributeSpaceUpToLimits(extraSpace, tracks, affected, proportion, t -> t.baseSize, trackLimit);

        if (extraSpace > 0.000001f) {
            TrackPredicate beyondFilter = isMinimumType
                ? GridTrack::maxIsIntrinsic
                : (t -> t.maxKind == Track.MaxKind.MAX_CONTENT || t.maxKind == Track.MaxKind.FIT_CONTENT);
            int count = 0;
            for (GridTrack t : tracks) {
                if (affected.test(t) && beyondFilter.test(t)) {
                    count++;
                }
            }
            if (count == 0) {
                beyondFilter = t -> true;
            }
            TrackPredicate filter = beyondFilter;
            distributeSpaceUpToLimits(extraSpace, tracks,
                t -> affected.test(t) && filter.test(t),
                proportion, t -> t.baseSize, t -> t.fitContentLimit());
        }

        for (GridTrack t : tracks) {
            if (t.itemIncurredIncrease > t.baseSizePlannedIncrease) {
                t.baseSizePlannedIncrease = t.itemIncurredIncrease;
            }
            t.itemIncurredIncrease = 0.0f;
        }
    }

    private static void distributeItemSpaceToGrowthLimit(
        float space,
        List<GridTrack> tracks,
        TrackPredicate trackIsAffected
    ) {
        if (space == 0.0f) return;
        boolean anyAffected = false;
        float trackSizes = 0.0f;
        for (GridTrack t : tracks) {
            trackSizes += Float.isInfinite(t.growthLimit) ? t.baseSize : t.growthLimit;
            if (trackIsAffected.test(t)) {
                anyAffected = true;
            }
        }
        if (!anyAffected) return;

        float extraSpace = FloatMath.f32Max(0.0f, space - trackSizes);

        // First pass: only tracks that are already infinitely growable or have no growth limit yet.
        TrackPredicate growable = t -> trackIsAffected.test(t)
            && (t.infinitelyGrowable || Float.isInfinite(t.growthLimit));
        extraSpace = distributeSpaceUpToLimits(
            extraSpace,
            tracks,
            growable,
            t -> 1.0f,
            t -> Float.isInfinite(t.growthLimit) ? t.baseSize : t.growthLimit,
            t -> t.fitContentLimit()
        );

        if (extraSpace > 0.0f) {
            distributeSpaceUpToLimits(
                extraSpace,
                tracks,
                trackIsAffected,
                t -> 1.0f,
                t -> Float.isInfinite(t.growthLimit) ? t.baseSize : t.growthLimit,
                t -> t.fitContentLimit()
            );
        }

        for (GridTrack t : tracks) {
            if (t.itemIncurredIncrease > t.growthLimitPlannedIncrease) {
                t.growthLimitPlannedIncrease = t.itemIncurredIncrease;
            }
            t.itemIncurredIncrease = 0.0f;
        }
    }

    private static void maximiseTracks(List<GridTrack> tracks, AvailableSpace availGridSpace) {
        float usedSpace = 0.0f;
        for (GridTrack track : tracks) {
            usedSpace += track.baseSize;
        }
        float freeSpace;
        if (availGridSpace instanceof AvailableSpace.Definite d) {
            freeSpace = d.value() - usedSpace;
        } else {
            freeSpace = availGridSpace == AvailableSpace.Intrinsic.MAX_CONTENT ? Float.POSITIVE_INFINITY : 0.0f;
        }

        if (Float.isInfinite(freeSpace) && freeSpace > 0.0f) {
            for (GridTrack t : tracks) {
                t.baseSize = t.growthLimit;
            }
        } else if (freeSpace > 0.0f) {
            distributeSpaceUpToLimits(
                freeSpace,
                tracks,
                t -> true,
                t -> 1.0f,
                t -> t.baseSize,
                t -> t.fitContentLimitedGrowthLimit()
            );
            for (GridTrack t : tracks) {
                t.baseSize += t.itemIncurredIncrease;
                t.itemIncurredIncrease = 0.0f;
            }
        }
    }

    private static void expandFlexibleTracks(
        LayoutTransaction tx,
        boolean isRowAxis,
        List<GridTrack> axisTracks,
        List<GridTrack> otherAxisTracks,
        ArrayList<GridItem> items,
        float axisMinSize,
        float axisMaxSize,
        AvailableSpace expansionAvail,
        float innerW,
        float innerH,
        GridItem.TrackEstimateFn estimateFn,
        Direction parentDir
    ) {
        float flexFraction;
        if (expansionAvail instanceof AvailableSpace.Definite d) {
            float used = 0.0f;
            for (GridTrack track : axisTracks) {
                used += track.baseSize;
            }
            float free = d.value() - used;
            flexFraction = free <= 0.0f ? 0.0f : findSizeOfFr(axisTracks, d.value());
        } else if (expansionAvail == AvailableSpace.Intrinsic.MIN_CONTENT) {
            flexFraction = 0.0f;
        } else {
            float maxTrackFrac = 0.0f;
            for (GridTrack t : axisTracks) {
                if (t.isFlexible()) {
                    float ff = t.flexFactor();
                    float v = ff > 1.0f ? (t.baseSize / ff) : t.baseSize;
                    maxTrackFrac = FloatMath.f32Max(maxTrackFrac, v);
                }
            }
            float maxItemFrac = 0.0f;
            for (GridItem item : items) {
                if (!item.crossesFlexibleTrack(isRowAxis)) continue;
                List<GridTrack> sub = axisTracks.subList(item.idxStart(isRowAxis) + 1, item.idxEnd(isRowAxis));
                float maxContent = itemMaxContent(tx, item, isRowAxis, axisTracks, otherAxisTracks,
                    innerW, innerH, estimateFn, parentDir);
                maxItemFrac = FloatMath.f32Max(maxItemFrac, findSizeOfFr(sub, maxContent));
            }
            flexFraction = FloatMath.f32Max(maxTrackFrac, maxItemFrac);

            float hypotheticalSize = 0.0f;
            for (GridTrack t : axisTracks) {
                if (t.isFlexible()) {
                    hypotheticalSize += FloatMath.f32Max(t.baseSize, t.flexFactor() * flexFraction);
                } else {
                    hypotheticalSize += t.baseSize;
                }
            }
            float minV = FloatMath.or(axisMinSize, 0.0f);
            float maxV = FloatMath.or(axisMaxSize, Float.POSITIVE_INFINITY);
            if (hypotheticalSize < minV) {
                flexFraction = findSizeOfFr(axisTracks, minV);
            } else if (hypotheticalSize > maxV) {
                flexFraction = findSizeOfFr(axisTracks, maxV);
            }
        }

        for (GridTrack t : axisTracks) {
            if (t.isFlexible()) {
                t.baseSize = FloatMath.f32Max(t.baseSize, t.flexFactor() * flexFraction);
            }
        }
    }

    private static float findSizeOfFr(List<GridTrack> tracks, float spaceToFill) {
        if (spaceToFill == 0.0f) {
            return 0.0f;
        }
        float hypotheticalFr = Float.POSITIVE_INFINITY;
        float prevHypotheticalFr;
        // The loop always converges within tracks.size() + 1 iterations for finite inputs; bound it so
        // non-finite values cannot spin forever.
        final int maxIterations = tracks.size() + 1;
        for (int iteration = 0; iteration < maxIterations; iteration++) {
            float usedSpace = 0.0f;
            float naiveSum = 0.0f;
            for (GridTrack t : tracks) {
                if (t.isFlexible() && t.flexFactor() * hypotheticalFr >= t.baseSize) {
                    naiveSum += t.flexFactor();
                } else {
                    usedSpace += t.baseSize;
                }
            }
            float leftover = spaceToFill - usedSpace;
            float flexFactor = FloatMath.f32Max(naiveSum, 1.0f);
            prevHypotheticalFr = hypotheticalFr;
            hypotheticalFr = leftover / flexFactor;

            boolean valid = true;
            for (GridTrack t : tracks) {
                if (t.isFlexible()) {
                    float ff = t.flexFactor();
                    if (!(ff * hypotheticalFr >= t.baseSize || ff * prevHypotheticalFr < t.baseSize)) {
                        valid = false;
                        break;
                    }
                }
            }
            if (valid) {
                break;
            }
        }
        return hypotheticalFr;
    }

    private static void stretchAutoTracks(
        List<GridTrack> tracks,
        float axisMinSize,
        AvailableSpace expansionAvail
    ) {
        int numAuto = 0;
        float usedSpace = 0.0f;
        for (GridTrack t : tracks) {
            usedSpace += t.baseSize;
            if (t.maxKind == Track.MaxKind.AUTO) {
                numAuto++;
            }
        }
        if (numAuto == 0) {
            return;
        }

        float freeSpace;
        if (expansionAvail instanceof AvailableSpace.Definite d) {
            freeSpace = d.value() - usedSpace;
        } else {
            freeSpace = FloatMath.isDefined(axisMinSize) ? (axisMinSize - usedSpace) : 0.0f;
        }
        if (freeSpace > 0.0f) {
            float extra = freeSpace / numAuto;
            for (GridTrack t : tracks) {
                if (t.maxKind == Track.MaxKind.AUTO) {
                    t.baseSize += extra;
                }
            }
        }
    }

    private static float distributeSpaceUpToLimits(
        float spaceToDistribute,
        List<GridTrack> tracks,
        TrackPredicate trackIsAffected,
        TrackFloatFn proportionFn,
        TrackFloatFn propertyFn,
        TrackFloatFn limitFn
    ) {
        final float threshold = 0.01f;
        // Each iteration freezes at least one track at its limit, so the loop always completes within
        // tracks.size() + 1 iterations. Non-finite values can prevent any space from being distributed,
        // so the iteration count is bounded to guarantee termination.
        final int maxIterations = tracks.size() + 1;
        for (int iteration = 0; iteration < maxIterations; iteration++) {
            if (spaceToDistribute <= threshold) {
                break;
            }
            float propSum = 0.0f;
            float minIncreaseLimit = Float.POSITIVE_INFINITY;
            for (GridTrack t : tracks) {
                if (!trackIsAffected.test(t)) continue;
                float propVal = propertyFn.apply(t);
                float lim = limitFn.apply(t);
                if (propVal + t.itemIncurredIncrease < lim) {
                    float p = proportionFn.apply(t);
                    propSum += p;
                    minIncreaseLimit = FloatMath.f32Min(minIncreaseLimit,
                        (lim - propVal - t.itemIncurredIncrease) / p);
                }
            }
            if (propSum == 0.0f) {
                break;
            }
            float iterInc = FloatMath.f32Min(minIncreaseLimit, spaceToDistribute / propSum);
            for (GridTrack t : tracks) {
                if (!trackIsAffected.test(t)) continue;
                float inc = iterInc * proportionFn.apply(t);
                if (inc > 0.0f
                    && propertyFn.apply(t) + t.itemIncurredIncrease + inc <= limitFn.apply(t) + threshold) {
                    t.itemIncurredIncrease += inc;
                    spaceToDistribute -= inc;
                }
            }
        }
        return spaceToDistribute;
    }
}
