package dev.aika.guil.internal.grid;

import dev.aika.guil.*;
import dev.aika.guil.internal.*;

import java.util.List;
import java.util.function.Predicate;

/**
 * Intermediate CSS Grid item state and intrinsic size contribution calculations
 * matching Taffy v0.12.2 {@code grid_item.rs}.
 */
public final class GridItem {

    @FunctionalInterface
    public interface TrackEstimateFn {
        float estimate(GridTrack track, float availableSpace);
    }

    public final NodeState node;
    public final int sourceOrder;

    public int rowStart, rowEnd;
    public int colStart, colEnd;

    public int rowIdxStart, rowIdxEnd;
    public int colIdxStart, colIdxEnd;

    public boolean crossesFlexibleRow;
    public boolean crossesFlexibleColumn;
    public boolean crossesIntrinsicRow;
    public boolean crossesIntrinsicColumn;

    public final Align alignSelf;
    public final Align justifySelf;

    public float baseline = Float.NaN;
    public float baselineShim = 0.0f;

    public boolean hasGridAreaCache = false;
    public float cachedGridAreaW = Float.NaN;
    public float cachedGridAreaH = Float.NaN;

    public float cachedMinContentW = Float.NaN;
    public float cachedMinContentH = Float.NaN;
    public float cachedMinimumW = Float.NaN;
    public float cachedMinimumH = Float.NaN;
    public float cachedMaxContentW = Float.NaN;
    public float cachedMaxContentH = Float.NaN;

    public float yPosition = 0.0f;
    public float height = 0.0f;

    public GridItem(
        NodeState node,
        int sourceOrder,
        int colStart, int colEnd,
        int rowStart, int rowEnd,
        Align parentAlignItems,
        Align parentJustifyItems
    ) {
        this.node = node;
        this.sourceOrder = sourceOrder;
        this.colStart = colStart;
        this.colEnd = colEnd;
        this.rowStart = rowStart;
        this.rowEnd = rowEnd;
        MutableStyle cs = node.style;
        this.alignSelf = cs.alignSelf == Align.AUTO ? parentAlignItems : cs.alignSelf;
        this.justifySelf = cs.justifySelf == Align.AUTO ? parentJustifyItems : cs.justifySelf;
    }

    public int span(boolean isRowAxis) {
        return isRowAxis ? Math.max(rowEnd - rowStart, 0) : Math.max(colEnd - colStart, 0);
    }

    public int idxStart(boolean isRowAxis) {
        return isRowAxis ? rowIdxStart : colIdxStart;
    }

    public int idxEnd(boolean isRowAxis) {
        return isRowAxis ? rowIdxEnd : colIdxEnd;
    }

    boolean participatesInBaselineAlignment() {
        MutableStyle style = node.style;
        boolean cyclicHeight = (style.height.isPercent() || style.height.isCalc() && style.height.percent() != 0.0f)
            && (crossesIntrinsicRow || crossesFlexibleRow);
        return alignSelf == Align.BASELINE && !style.marginTop.isAuto() && !style.marginBottom.isAuto() && !cyclicHeight;
    }

    public boolean crossesFlexibleTrack(boolean isRowAxis) {
        return isRowAxis ? crossesFlexibleRow : crossesFlexibleColumn;
    }

    public boolean crossesIntrinsicTrack(boolean isRowAxis) {
        return isRowAxis ? crossesIntrinsicRow : crossesIntrinsicColumn;
    }

    /** Whether any track spanned by this item in the specified axis satisfies {@code predicate}. */
    public boolean spansTrackMatching(boolean isRowAxis, List<GridTrack> axisTracks, Predicate<GridTrack> predicate) {
        for (int i = idxStart(isRowAxis) + 1; i < idxEnd(isRowAxis); i++) {
            if (predicate.test(axisTracks.get(i))) return true;
        }
        return false;
    }

    public float spannedTrackLimit(boolean isRowAxis, List<GridTrack> axisTracks, float axisParentSize) {
        int start = idxStart(isRowAxis) + 1;
        int end = idxEnd(isRowAxis);
        float sum = 0.0f;
        for (int i = start; i < end; i++) {
            float lim = axisTracks.get(i).maxDefiniteLimit(axisParentSize);
            if (Float.isNaN(lim)) {
                return Float.NaN;
            }
            sum += lim;
        }
        return sum;
    }

    public float spannedFixedTrackLimit(boolean isRowAxis, List<GridTrack> axisTracks, float axisParentSize) {
        int start = idxStart(isRowAxis) + 1;
        int end = idxEnd(isRowAxis);
        float sum = 0.0f;
        for (int i = start; i < end; i++) {
            float lim = axisTracks.get(i).maxDefiniteValue(axisParentSize);
            if (Float.isNaN(lim)) {
                return Float.NaN;
            }
            sum += lim;
        }
        return sum;
    }

    public void computeGridAreaSizeCached(
        boolean isRowAxis,
        List<GridTrack> axisTracks,
        List<GridTrack> otherAxisTracks,
        float availW,
        float availH,
        TrackEstimateFn estimateFn
    ) {
        if (hasGridAreaCache) {
            return;
        }
        float axisAvail = isRowAxis ? availH : availW;
        float otherAvail = isRowAxis ? availW : availH;

        float axisSum = 0.0f;
        int s1 = idxStart(isRowAxis) + 1;
        int e1 = idxEnd(isRowAxis);
        for (int i = s1; i < e1; i++) {
            GridTrack t = axisTracks.get(i);
            float minV = t.minDefiniteValue(axisAvail);
            float maxV = t.maxDefiniteValue(axisAvail);
            if (Float.isNaN(minV) || Float.isNaN(maxV) || minV != maxV) {
                axisSum = Float.NaN;
                break;
            }
            axisSum += t.baseSize;
        }

        float otherSum = 0.0f;
        int s2 = idxStart(!isRowAxis) + 1;
        int e2 = idxEnd(!isRowAxis);
        for (int i = s2; i < e2; i++) {
            GridTrack t = otherAxisTracks.get(i);
            float est = estimateFn.estimate(t, otherAvail);
            if (Float.isNaN(est)) {
                otherSum = Float.NaN;
                break;
            }
            otherSum += est + t.contentAlignmentAdjustment;
        }

        cachedGridAreaW = isRowAxis ? otherSum : axisSum;
        cachedGridAreaH = isRowAxis ? axisSum : otherSum;
        hasGridAreaCache = true;
    }

    public float marginsHorizontalSumWithShim(float innerW) {
        MutableStyle cs = node.style;
        float ml = FloatMath.resolveOrZero(cs.marginLeft, 0.0f);
        float mr = FloatMath.resolveOrZero(cs.marginRight, 0.0f);
        return ml + mr;
    }

    public float marginsVerticalSumWithShim(float innerW) {
        MutableStyle cs = node.style;
        float mt = FloatMath.resolveOrZero(cs.marginTop, innerW) + baselineShim;
        float mb = FloatMath.resolveOrZero(cs.marginBottom, innerW);
        return mt + mb;
    }

    private AvailableSpace keywordAdjustedAvailableSpace(
        boolean forWidthAxis,
        float gridAreaW,
        float gridAreaH,
        AvailableSpace fallback,
        float avail
    ) {
        MutableStyle cs = node.style;
        Length sizeStyle = forWidthAxis ? cs.width : cs.height;
        boolean subtractsMargins = node.children.isEmpty() || cs.display == Display.FLEX;
        float margin = forWidthAxis ? marginsHorizontalSumWithShim(gridAreaW) : marginsVerticalSumWithShim(gridAreaW);
        float shim = forWidthAxis ? 0.0f : baselineShim;
        if (sizeStyle.isSizingKeyword()) {
            float axisSize = forWidthAxis ? gridAreaW : gridAreaH;
            float stretchSize = Float.isNaN(axisSize) ? Float.NaN : FloatMath.f32Max(axisSize - margin, 0.0f);
            AvailableSpace keyword = SizingKeywords.measureSpace(sizeStyle, stretchSize, axisSize);
            if (keyword != null) {
                return subtractsMargins ? FloatMath.maybeAdd(keyword, margin - shim) : keyword;
            }
        }
        // Leaf and Flexbox measure from the margin box and deduct their own margins.
        return Float.isNaN(avail) ? fallback : AvailableSpace.available(Math.max(0f, avail - (subtractsMargins ? shim : margin)));
    }

    private boolean stretches(Align alignment) {
        return alignment == Align.STRETCH || alignment == Align.AUTO && !node.style.itemIsReplaced;
    }

    private float[] knownDimensions(float gridAreaW, float gridAreaH) {
        MutableStyle cs = node.style;
        float marW = marginsHorizontalSumWithShim(gridAreaW);
        float marH = marginsVerticalSumWithShim(gridAreaW);
        float ar = cs.aspectRatio;

        Edges pad = FloatMath.resolveEdgesOrZero(cs.paddingTop, cs.paddingRight, cs.paddingBottom, cs.paddingLeft, gridAreaW);
        Edges brd = FloatMath.resolveEdgesOrZero(cs.borderTop, cs.borderRight, cs.borderBottom, cs.borderLeft, gridAreaW);
        float pbW = pad.horizontalSum() + brd.horizontalSum();
        float pbH = pad.verticalSum() + brd.verticalSum();
        boolean contentBox = cs.boxSizing == BoxSizing.CONTENT_BOX;
        float adjW = contentBox ? pbW : 0.0f;
        float adjH = contentBox ? pbH : 0.0f;

        float rw = FloatMath.maybeResolve(cs.width, gridAreaW);
        float rh = FloatMath.maybeResolve(cs.height, gridAreaH);
        float inhW = FloatMath.maybeAdd(FloatMath.applyAspectRatioWidth(rw, rh, ar), adjW);
        float inhH = FloatMath.maybeAdd(FloatMath.applyAspectRatioHeight(rw, rh, ar), adjH);

        float rminW = FloatMath.maybeResolve(cs.minWidth, gridAreaW);
        float rminH = FloatMath.maybeResolve(cs.minHeight, gridAreaH);
        // The item's size is floored by its padding and border.
        float minW = FloatMath.maybeMax(FloatMath.or(FloatMath.maybeAdd(FloatMath.applyAspectRatioWidth(rminW, rminH, ar), adjW), pbW), pbW);
        float minH = FloatMath.maybeMax(FloatMath.or(FloatMath.maybeAdd(FloatMath.applyAspectRatioHeight(rminW, rminH, ar), adjH), pbH), pbH);

        float rmaxW = FloatMath.maybeResolve(cs.maxWidth, gridAreaW);
        float rmaxH = FloatMath.maybeResolve(cs.maxHeight, gridAreaH);
        float maxW = FloatMath.maybeAdd(FloatMath.applyAspectRatioWidth(rmaxW, rmaxH, ar), adjW);
        float maxH = FloatMath.maybeAdd(FloatMath.applyAspectRatioHeight(rmaxW, rmaxH, ar), adjH);

        float w = inhW;
        if (Float.isNaN(w)) {
            // A sizing keyword is not `auto`, so it does not stretch. Only `stretch` itself
            // resolves to an exact size here; the others resolve during content measurement.
            if (cs.width.isSizingKeyword()) {
                if (cs.width.kind() == Length.Kind.STRETCH) {
                    w = FloatMath.maybeMax(FloatMath.maybeSub(gridAreaW, marW), 0f);
                }
            } else if (!cs.marginLeft.isAuto() && !cs.marginRight.isAuto() && stretches(justifySelf)) {
                w = FloatMath.maybeSub(gridAreaW, marW);
            }
        }
        w = FloatMath.applyAspectRatioWidth(w, inhH, ar);
        float h = FloatMath.applyAspectRatioHeight(w, inhH, ar);
        if (Float.isNaN(h)) {
            if (cs.height.isSizingKeyword()) {
                if (cs.height.kind() == Length.Kind.STRETCH) {
                    h = FloatMath.maybeMax(FloatMath.maybeSub(gridAreaH, marH), 0f);
                }
            } else if (!cs.marginTop.isAuto() && !cs.marginBottom.isAuto() && stretches(alignSelf)) {
                h = FloatMath.maybeSub(gridAreaH, marH);
            }
        }
        w = FloatMath.applyAspectRatioWidth(w, h, ar);
        h = FloatMath.applyAspectRatioHeight(w, h, ar);

        w = FloatMath.maybeClamp(w, minW, maxW);
        h = FloatMath.maybeClamp(h, minH, maxH);
        return new float[] { w, h };
    }

    public float minContentContributionCached(
        LayoutTransaction tx,
        boolean isRowAxis,
        float gridAreaW,
        float gridAreaH,
        float availW,
        float availH,
        Direction parentDir
    ) {
        float cached = isRowAxis ? cachedMinContentH : cachedMinContentW;
        if (FloatMath.isDefined(cached)) {
            return cached;
        }
        float[] kd = knownDimensions(gridAreaW, gridAreaH);
        float knownAxis = isRowAxis ? kd[1] : kd[0];
        // If the item's size in the measured axis is already known, that size is its contribution.
        if (FloatMath.isDefined(knownAxis)) {
            if (isRowAxis) cachedMinContentH = knownAxis; else cachedMinContentW = knownAxis;
            return knownAxis;
        }
        Direction childDir = node.style.direction == Direction.INHERIT ? parentDir : node.style.direction;
        LayoutOutput out = LayoutEngine.performChildLayout(tx, node, new LayoutInput(
            LayoutInput.RUN_COMPUTE_SIZE,
            LayoutInput.SIZE_INHERENT,
            isRowAxis ? LayoutInput.AXIS_VERTICAL : LayoutInput.AXIS_HORIZONTAL,
            kd[0], kd[1],
            gridAreaW, gridAreaH,
            keywordAdjustedAvailableSpace(true, gridAreaW, gridAreaH, AvailableSpace.minContent(), availW),
            keywordAdjustedAvailableSpace(false, gridAreaW, gridAreaH, AvailableSpace.minContent(), availH),
            false, false, childDir
        ));
        float val = isRowAxis ? out.height : out.width;
        if (isRowAxis) cachedMinContentH = val; else cachedMinContentW = val;
        return val;
    }

    public float maxContentContributionCached(
        LayoutTransaction tx,
        boolean isRowAxis,
        float gridAreaW,
        float gridAreaH,
        float availW,
        float availH,
        Direction parentDir
    ) {
        float cached = isRowAxis ? cachedMaxContentH : cachedMaxContentW;
        if (FloatMath.isDefined(cached)) {
            return cached;
        }
        float[] kd = knownDimensions(gridAreaW, gridAreaH);
        float knownAxis = isRowAxis ? kd[1] : kd[0];
        // If the item's size in the measured axis is already known, that size is its contribution.
        if (FloatMath.isDefined(knownAxis)) {
            if (isRowAxis) cachedMaxContentH = knownAxis; else cachedMaxContentW = knownAxis;
            return knownAxis;
        }
        Direction childDir = node.style.direction == Direction.INHERIT ? parentDir : node.style.direction;
        LayoutOutput out = LayoutEngine.performChildLayout(tx, node, new LayoutInput(
            LayoutInput.RUN_COMPUTE_SIZE,
            LayoutInput.SIZE_INHERENT,
            isRowAxis ? LayoutInput.AXIS_VERTICAL : LayoutInput.AXIS_HORIZONTAL,
            kd[0], kd[1],
            gridAreaW, gridAreaH,
            keywordAdjustedAvailableSpace(true, gridAreaW, gridAreaH, AvailableSpace.maxContent(), availW),
            keywordAdjustedAvailableSpace(false, gridAreaW, gridAreaH, AvailableSpace.maxContent(), availH),
            false, false, childDir
        ));
        float val = isRowAxis ? out.height : out.width;
        if (isRowAxis) cachedMaxContentH = val; else cachedMaxContentW = val;
        return val;
    }

    public float minimumContributionCached(
        LayoutTransaction tx,
        boolean isRowAxis,
        List<GridTrack> axisTracks,
        float gridAreaW,
        float gridAreaH,
        float innerNodeW,
        float innerNodeH,
        Direction parentDir
    ) {
        float cached = isRowAxis ? cachedMinimumH : cachedMinimumW;
        if (FloatMath.isDefined(cached)) {
            return cached;
        }
        MutableStyle cs = node.style;
        float ar = cs.aspectRatio;
        Edges pad = FloatMath.resolveEdgesOrZero(cs.paddingTop, cs.paddingRight, cs.paddingBottom, cs.paddingLeft, gridAreaW);
        Edges brd = FloatMath.resolveEdgesOrZero(cs.borderTop, cs.borderRight, cs.borderBottom, cs.borderLeft, gridAreaW);
        float pbW = pad.horizontalSum() + brd.horizontalSum();
        float pbH = pad.verticalSum() + brd.verticalSum();
        boolean contentBox = cs.boxSizing == BoxSizing.CONTENT_BOX;
        float adjW = contentBox ? pbW : 0.0f;
        float adjH = contentBox ? pbH : 0.0f;

        float rw = FloatMath.maybeResolve(cs.width, gridAreaW);
        float rh = FloatMath.maybeResolve(cs.height, gridAreaH);
        float val = isRowAxis
            ? FloatMath.maybeAdd(FloatMath.applyAspectRatioHeight(rw, rh, ar), adjH)
            : FloatMath.maybeAdd(FloatMath.applyAspectRatioWidth(rw, rh, ar), adjW);

        // A definite preferred size is clamped by the item's own resolved min and max sizes. Replaced
        // items fall back to a zero percentage basis for max sizes, matching upstream.
        if (FloatMath.isDefined(val)) {
            Length minStyle = isRowAxis ? cs.minHeight : cs.minWidth;
            Length maxStyle = isRowAxis ? cs.maxHeight : cs.maxWidth;
            if (!minStyle.isAuto() || !maxStyle.isAuto()) {
                float basis = isRowAxis ? gridAreaH : gridAreaW;
                float maxBasis = cs.itemIsReplaced ? FloatMath.or(basis, 0.0f) : basis;
                float adj = isRowAxis ? adjH : adjW;
                val = FloatMath.maybeClamp(
                    val,
                    FloatMath.maybeAdd(FloatMath.maybeResolve(minStyle, basis), adj),
                    FloatMath.maybeAdd(FloatMath.maybeResolve(maxStyle, maxBasis), adj)
                );
            }
        }

        if (Float.isNaN(val)) {
            Length sizeStyle = isRowAxis ? cs.height : cs.width;
            // A non-stretch sizing keyword makes the content size the minimum.
            if (sizeStyle.isSizingKeyword() && sizeStyle.kind() != Length.Kind.STRETCH) {
                val = minContentContributionCached(tx, isRowAxis, gridAreaW, gridAreaH, gridAreaW, gridAreaH, parentDir);
            }
        }
        if (Float.isNaN(val)) {
            // The min-size fallback resolves against a zero basis when the grid area is indefinite.
            float rminW = FloatMath.maybeResolve(cs.minWidth, FloatMath.or(gridAreaW, 0.0f));
            float rminH = FloatMath.maybeResolve(cs.minHeight, FloatMath.or(gridAreaH, 0.0f));
            val = isRowAxis
                ? FloatMath.maybeAdd(FloatMath.applyAspectRatioHeight(rminW, rminH, ar), adjH)
                : FloatMath.maybeAdd(FloatMath.applyAspectRatioWidth(rminW, rminH, ar), adjW);
        }
        if (Float.isNaN(val)) {
            val = FloatMath.automaticMinSize(isRowAxis ? cs.overflowY : cs.overflowX);
        }
        if (Float.isNaN(val)) {
            int itemTrackCount = (idxEnd(isRowAxis) - (idxStart(isRowAxis) + 1));
            // Only the spanned tracks decide whether the item contributes its content-based minimum.
            float innerAxis = isRowAxis ? innerNodeH : innerNodeW;
            boolean spansAutoMin = false;
            boolean spansFlexible = false;
            for (int i = idxStart(isRowAxis) + 1; i < idxEnd(isRowAxis) && i < axisTracks.size(); i++) {
                GridTrack t = axisTracks.get(i);
                if (GridTrackSizing.behavesAsAuto(t, innerAxis)) spansAutoMin = true;
                if (t.maxKind == Track.MaxKind.FR) spansFlexible = true;
            }
            boolean useContentBased = spansAutoMin && (itemTrackCount == 1 || !spansFlexible);
            if (useContentBased) {
                float minContrib = minContentContributionCached(tx, isRowAxis, gridAreaW, gridAreaH, gridAreaW, gridAreaH, parentDir);
                if (cs.isCompressibleReplaced()) {
                    float sz = FloatMath.maybeResolve(isRowAxis ? cs.height : cs.width, 0.0f);
                    float msz = FloatMath.maybeResolve(isRowAxis ? cs.maxHeight : cs.maxWidth, 0.0f);
                    minContrib = FloatMath.maybeMin(FloatMath.maybeMin(minContrib, sz), msz);
                }
                // Only the content-based minimum is clamped by the fixed max track sizing functions the item
                // spans; it stretches the margin box into that limit without shrinking below padding + border.
                float limit = spannedFixedTrackLimit(isRowAxis, axisTracks, isRowAxis ? innerNodeH : innerNodeW);
                if (!Float.isNaN(limit)) {
                    float marginSum = isRowAxis ? marginsVerticalSumWithShim(gridAreaW) : marginsHorizontalSumWithShim(gridAreaW);
                    minContrib = FloatMath.maybeMin(minContrib, FloatMath.f32Max(limit - marginSum, isRowAxis ? pbH : pbW));
                }
                val = minContrib;
            } else {
                val = 0.0f;
            }
        }

        if (isRowAxis) cachedMinimumH = val; else cachedMinimumW = val;
        return val;
    }
}
