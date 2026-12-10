package dev.aika.guil.internal.grid;

import dev.aika.guil.*;
import dev.aika.guil.internal.*;

import java.util.List;

/**
 * Grid track and item alignment matching Taffy v0.12.2 {@code grid/alignment.rs}.
 */
public final class GridAlignment {

    private GridAlignment() {
    }

    public static void alignTracks(
        float containerContentSize,
        float padStart,
        float padEnd,
        float borderStart,
        float borderEnd,
        List<GridTrack> tracks,
        Justify alignmentStyle,
        boolean axisIsReversed
    ) {
        float usedSize = 0.0f;
        for (GridTrack track : tracks) {
            usedSize += track.baseSize;
        }
        float freeSpace = containerContentSize - usedSize;
        float origin = padStart + borderStart;

        int numTracks = 0;
        for (int i = 1; i < tracks.size(); i += 2) {
            if (!tracks.get(i).isCollapsed) {
                numTracks++;
            }
        }

        Justify trackAlignment = Alignment.applyAlignmentFallback(freeSpace, numTracks, alignmentStyle);
        if (axisIsReversed) {
            trackAlignment = Alignment.reversedForRtl(trackAlignment);
        }

        // If every track is collapsed then no track receives the alignment offset below, but the
        // grid's lines should still be aligned within the container (e.g. at the inline-start edge
        // for RTL), so apply the offset to the origin instead.
        float emptyGridOffset = numTracks == 0
            ? Alignment.computeAlignmentOffset(freeSpace, 0, 0.0f, trackAlignment, false, true)
            : 0.0f;

        float totalOffset = origin + emptyGridOffset;
        boolean seenNonCollapsed = false;
        for (int i = 0; i < tracks.size(); i++) {
            GridTrack track = tracks.get(i);
            boolean isGutter = (i % 2 == 0);
            boolean isNonCollapsedTrack = !isGutter && !track.isCollapsed;
            boolean isFirst = isNonCollapsedTrack && !seenNonCollapsed;

            float offset = isNonCollapsedTrack
                ? Alignment.computeAlignmentOffset(freeSpace, numTracks, 0.0f, trackAlignment, false, isFirst)
                : 0.0f;

            track.offset = totalOffset + offset;
            totalOffset += offset + track.baseSize;
            if (isNonCollapsedTrack) {
                seenNonCollapsed = true;
            }
        }
    }

    public static float[] alignAndPositionItem(
        LayoutTransaction tx,
        NodeState node,
        int order,
        float areaTop,
        float areaRight,
        float areaBottom,
        float areaLeft,
        Align parentAlignItems,
        Align parentJustifyItems,
        float baselineShim,
        Direction direction
    ) {
        float areaW = areaRight - areaLeft;
        float areaH = areaBottom - areaTop;
        MutableStyle cs = node.style;

        float ar = cs.aspectRatio;
        Align justifySelf = cs.justifySelf;
        Align alignSelf = cs.alignSelf;
        Position pos = cs.position;

        float insetL = FloatMath.maybeResolve(cs.insetLeft, areaW);
        float insetR = FloatMath.maybeResolve(cs.insetRight, areaW);
        float insetT = FloatMath.maybeResolve(cs.insetTop, areaH);
        float insetB = FloatMath.maybeResolve(cs.insetBottom, areaH);

        Edges pad = FloatMath.resolveEdgesOrZero(cs.paddingTop, cs.paddingRight, cs.paddingBottom, cs.paddingLeft, areaW);
        Edges brd = FloatMath.resolveEdgesOrZero(cs.borderTop, cs.borderRight, cs.borderBottom, cs.borderLeft, areaW);
        float pbW = pad.horizontalSum() + brd.horizontalSum();
        float pbH = pad.verticalSum() + brd.verticalSum();
        boolean contentBox = cs.boxSizing == BoxSizing.CONTENT_BOX;
        float adjW = contentBox ? pbW : 0.0f;
        float adjH = contentBox ? pbH : 0.0f;

        float rw = FloatMath.maybeResolve(cs.width, areaW);
        float rh = FloatMath.maybeResolve(cs.height, areaH);
        float inhW = FloatMath.maybeAdd(FloatMath.applyAspectRatioWidth(rw, rh, ar), adjW);
        float inhH = FloatMath.maybeAdd(FloatMath.applyAspectRatioHeight(rw, rh, ar), adjH);

        float rminW = FloatMath.maybeResolve(cs.minWidth, areaW);
        float rminH = FloatMath.maybeResolve(cs.minHeight, areaH);
        float minW = FloatMath.maybeMax(FloatMath.or(FloatMath.maybeAdd(rminW, adjW), pbW), pbW);
        float minH = FloatMath.maybeMax(FloatMath.or(FloatMath.maybeAdd(rminH, adjH), pbH), pbH);
        float arMinW = FloatMath.applyAspectRatioWidth(minW, minH, ar);
        float arMinH = FloatMath.applyAspectRatioHeight(minW, minH, ar);
        minW = arMinW;
        minH = arMinH;

        float rmaxW = FloatMath.maybeResolve(cs.maxWidth, areaW);
        float rmaxH = FloatMath.maybeResolve(cs.maxHeight, areaH);
        float maxW = FloatMath.maybeAdd(FloatMath.applyAspectRatioWidth(rmaxW, rmaxH, ar), adjW);
        float maxH = FloatMath.maybeAdd(FloatMath.applyAspectRatioHeight(rmaxW, rmaxH, ar), adjH);

        Align effJustify = justifySelf != Align.AUTO ? justifySelf
            : (parentJustifyItems != Align.AUTO ? parentJustifyItems
                : ((FloatMath.isDefined(inhW) || cs.width.isSizingKeyword() || cs.itemIsReplaced) ? Align.START : Align.STRETCH));
        Align effAlign = alignSelf != Align.AUTO ? alignSelf
            : (parentAlignItems != Align.AUTO ? parentAlignItems
                : ((FloatMath.isDefined(inhH) || FloatMath.isDefined(ar) || cs.height.isSizingKeyword() || cs.itemIsReplaced) ? Align.START : Align.STRETCH));
        effJustify = Alignment.resolveSelfRelative(effJustify, cs.direction, direction, true);
        effAlign = Alignment.resolveSelfRelative(effAlign, cs.direction, direction, false);

        float mTop = FloatMath.maybeResolve(cs.marginTop, areaW);
        float mRight = FloatMath.maybeResolve(cs.marginRight, areaW);
        float mBottom = FloatMath.maybeResolve(cs.marginBottom, areaW);
        float mLeft = FloatMath.maybeResolve(cs.marginLeft, areaW);

        float minusMarginsW = FloatMath.maybeSub(FloatMath.maybeSub(areaW, mLeft), mRight);
        float minusMarginsH = FloatMath.maybeSub(FloatMath.maybeSub(areaH, mTop), mBottom) - baselineShim;

        Direction childDir = cs.direction == Direction.INHERIT ? direction : cs.direction;

        // A sizing keyword either resolves to an exact size or is resolved by measuring the item
        // under the corresponding available space constraint.
        float keywordExactW = Float.NaN;
        AvailableSpace keywordAvailW = null;
        if (Float.isNaN(inhW) && cs.width.isSizingKeyword()) {
            float stretch = minusMarginsW;
            if (cs.width.kind() == Length.Kind.STRETCH) {
                keywordExactW = Math.max(0f, stretch);
            } else {
                keywordAvailW = SizingKeywords.measureSpace(cs.width, stretch, areaW);
            }
        }
        float keywordExactH = Float.NaN;
        AvailableSpace keywordAvailH = null;
        if (Float.isNaN(inhH) && cs.height.isSizingKeyword()) {
            float stretch = minusMarginsH;
            if (cs.height.kind() == Length.Kind.STRETCH) {
                keywordExactH = Math.max(0f, stretch);
            } else {
                keywordAvailH = SizingKeywords.measureSpace(cs.height, stretch, areaH);
            }
        }

        float keywordMeasuredW = Float.NaN;
        float keywordMeasuredH = Float.NaN;
        if (keywordAvailW != null && keywordAvailH != null) {
            LayoutOutput measured = LayoutEngine.performChildLayout(tx, node, new LayoutInput(
                LayoutInput.RUN_COMPUTE_SIZE,
                LayoutInput.SIZE_INHERENT,
                LayoutInput.AXIS_BOTH,
                Float.NaN, Float.NaN, areaW, areaH, keywordAvailW, keywordAvailH, false, false, childDir
            ));
            keywordMeasuredW = measured.width;
            keywordMeasuredH = measured.height;
        }

        float w = inhW;
        if (Float.isNaN(w)) {
            if (FloatMath.isDefined(keywordExactW)) {
                w = keywordExactW;
            } else if (keywordAvailW != null) {
                w = FloatMath.isDefined(keywordMeasuredW) ? keywordMeasuredW : LayoutEngine.performChildLayout(tx, node, new LayoutInput(
                    LayoutInput.RUN_COMPUTE_SIZE,
                    LayoutInput.SIZE_INHERENT,
                    LayoutInput.AXIS_HORIZONTAL,
                    Float.NaN, Float.NaN, areaW, areaH,
                    keywordAvailW, AvailableSpace.available(minusMarginsH), false, false, childDir
                )).width;
            } else if (FloatMath.isDefined(mLeft) && FloatMath.isDefined(mRight) && effJustify == Align.STRETCH) {
                w = minusMarginsW;
            }
        }
        w = FloatMath.applyAspectRatioWidth(w, inhH, ar);
        float h = FloatMath.applyAspectRatioHeight(w, inhH, ar);

        // A height measured from the item's contents is not definite, so percentages within the
        // item must not resolve against it.
        boolean heightMeasured = false;
        if (Float.isNaN(h)) {
            if (FloatMath.isDefined(keywordExactH)) {
                h = keywordExactH;
            } else if (keywordAvailH != null) {
                heightMeasured = true;
                h = FloatMath.isDefined(keywordMeasuredH) ? keywordMeasuredH : LayoutEngine.performChildLayout(tx, node, new LayoutInput(
                    LayoutInput.RUN_COMPUTE_SIZE,
                    LayoutInput.SIZE_INHERENT,
                    LayoutInput.AXIS_VERTICAL,
                    w, Float.NaN, areaW, areaH,
                    AvailableSpace.available(FloatMath.or(w, minusMarginsW)), keywordAvailH, false, false, childDir
                )).height;
            } else if (FloatMath.isDefined(mTop) && FloatMath.isDefined(mBottom) && effAlign == Align.STRETCH) {
                h = minusMarginsH;
            }
        }
        w = FloatMath.applyAspectRatioWidth(w, h, ar);
        h = FloatMath.applyAspectRatioHeight(w, h, ar);

        w = FloatMath.maybeClamp(w, minW, maxW);
        h = FloatMath.maybeClamp(h, minH, maxH);

        // Leaves and Flexbox subtract their own margins from the available space.
        boolean childSubtractsMargins = node.children.isEmpty() || cs.display == Display.FLEX;
        AvailableSpace availW = AvailableSpace.available(childSubtractsMargins ? areaW : minusMarginsW);
        AvailableSpace availH = AvailableSpace.available(childSubtractsMargins ? areaH - baselineShim : minusMarginsH);
        boolean definiteHeight = FloatMath.isDefined(h) && !heightMeasured;

        LayoutOutput out = LayoutEngine.performChildLayout(tx, node, new LayoutInput(
            LayoutInput.RUN_PERFORM_LAYOUT,
            LayoutInput.SIZE_INHERENT,
            LayoutInput.AXIS_BOTH,
            w, h, areaW, areaH, availW, availH, false, false, childDir, definiteHeight
        ));

        float finalW = FloatMath.maybeClamp(FloatMath.or(w, out.width), minW, maxW);
        float finalH = FloatMath.maybeClamp(FloatMath.or(h, out.height), minH, maxH);

        float[] xRes = alignItemWithinArea(areaLeft, areaRight, effJustify, finalW, pos, insetL, insetR,
            mLeft, mRight, 0.0f, direction);
        float[] yRes = alignItemWithinArea(areaTop, areaBottom, effAlign, finalH, pos, insetT, insetB,
            mTop, mBottom, baselineShim, Direction.LTR);

        float x = xRes[0];
        float y = yRes[0];
        Edges resolvedMargin = new Edges(yRes[1], xRes[2], yRes[2], xRes[1]);

        float scrollW = cs.overflowY == Overflow.SCROLL ? cs.scrollbarWidth : 0.0f;
        float scrollH = cs.overflowX == Overflow.SCROLL ? cs.scrollbarWidth : 0.0f;

        tx.stageUnrounded(node, new Layout(
            order, x, y, finalW, finalH,
            out.contentWidth, out.contentHeight, scrollW, scrollH,
            pad, brd, resolvedMargin
        ));

        Size contrib = FloatMath.computeContentSizeContribution(
            x - areaLeft, y - areaTop, finalW, finalH,
            out.contentWidth, out.contentHeight, cs
        );
        float baseline = Alignment.childFirstBaseline(out.firstBaselineY, finalH, cs.overflowY);
        return new float[] { contrib.width(), contrib.height(), yRes[3], finalH, baseline };
    }

    private static float[] alignItemWithinArea(
        float areaStart,
        float areaEnd,
        Align alignmentStyle,
        float resolvedSize,
        Position pos,
        float insetStart,
        float insetEnd,
        float mStart,
        float mEnd,
        float baselineShim,
        Direction direction
    ) {
        float nonAutoStart = FloatMath.or(mStart, 0.0f) + baselineShim;
        float nonAutoEnd = FloatMath.or(mEnd, 0.0f);
        float areaSize = FloatMath.f32Max(areaEnd - areaStart, 0.0f);
        float freeSpace = FloatMath.f32Max(areaSize - resolvedSize - (nonAutoStart + nonAutoEnd), 0.0f);

        int autoCount = (Float.isNaN(mStart) ? 1 : 0) + (Float.isNaN(mEnd) ? 1 : 0);
        float autoSize = autoCount > 0 ? freeSpace / autoCount : 0.0f;
        float resStart = FloatMath.or(mStart, autoSize) + baselineShim;
        float resEnd = FloatMath.or(mEnd, autoSize);

        boolean overflows = resolvedSize + nonAutoStart + nonAutoEnd > areaSize;
        Align kw = Alignment.resolveSelfAlignmentSafety(alignmentStyle, overflows);

        float alignOffset = switch (kw) {
            case START, FLEX_START, BASELINE, STRETCH -> direction == Direction.RTL
                ? (areaSize - resolvedSize - resEnd)
                : resStart;
            case END, FLEX_END -> direction == Direction.RTL
                ? resStart
                : (areaSize - resolvedSize - resEnd);
            case CENTER -> (areaSize - resolvedSize + resStart - resEnd) / 2.0f;
            default -> resStart;
        };

        float offsetWithin = alignOffset;

        float start = areaStart + offsetWithin;
        if (pos == Position.RELATIVE) {
            float relInset = direction == Direction.RTL
                ? FloatMath.or(FloatMath.or(-insetEnd, insetStart), 0.0f)
                : FloatMath.or(FloatMath.or(insetStart, -insetEnd), 0.0f);
            start += relInset;
        }
        return new float[] { start, resStart, resEnd, areaStart + offsetWithin };
    }
}
