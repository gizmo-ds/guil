package dev.aika.guil.internal;

import dev.aika.guil.*;

import java.util.ArrayList;

/**
 * Flexbox layout algorithm matching Taffy v0.12.2 {@code src/compute/flexbox.rs}.
 */
public final class FlexboxLayout {

    private FlexboxLayout() {
    }

    private static final class FlexItem {
        final NodeState node;
        final int order;
        final Align alignSelf;
        final Edges padding;
        final Edges border;
        final float pbMain, pbCross;

        final float sizeMain, sizeCross;
        final float minMain, minCross;
        final float maxMain, maxCross;
        final float insetMainStart, insetMainEnd, insetCrossStart, insetCrossEnd;

        float marginTop, marginRight, marginBottom, marginLeft;
        final boolean marginAutoMainStart, marginAutoMainEnd, marginAutoCrossStart, marginAutoCrossEnd;

        float resolvedMinimumMainSize;
        float flexBasis;
        float innerFlexBasis;
        boolean heightIsDefinite;
        float violation;
        boolean frozen;
        float contentFlexFraction;

        float hypoInnerMain, hypoInnerCross;
        float hypoOuterMain, hypoOuterCross;
        float targetMain, targetCross;
        float outerTargetMain, outerTargetCross;

        float baseline;
        float offsetMain;
        float offsetCross;

        FlexItem(NodeState node, int order, AlgoConstants c) {
            MutableStyle cs = node.style;
            this.node = node;
            this.order = order;
            this.alignSelf = Alignment.resolveSelfRelative(cs.alignSelf == Align.AUTO ? c.alignItems : cs.alignSelf,
                cs.direction, c.layoutDirection, !c.isRow);

            float innerW = c.nodeInnerW();
            float innerH = c.percentHeight();
            float ar = cs.aspectRatio;
            boolean isRow = c.isRow;
            boolean isRev = c.isReverse;

            this.padding = FloatMath.resolveEdgesOrZero(cs.paddingTop, cs.paddingRight, cs.paddingBottom, cs.paddingLeft, innerW);
            this.border = FloatMath.resolveEdgesOrZero(cs.borderTop, cs.borderRight, cs.borderBottom, cs.borderLeft, innerW);
            float pbW = padding.horizontalSum() + border.horizontalSum();
            float pbH = padding.verticalSum() + border.verticalSum();
            this.pbMain = isRow ? pbW : pbH;
            this.pbCross = isRow ? pbH : pbW;
            boolean contentBox = cs.boxSizing == BoxSizing.CONTENT_BOX;
            float adjW = contentBox ? pbW : 0.0f;
            float adjH = contentBox ? pbH : 0.0f;

            float rw = FloatMath.maybeResolve(cs.width, innerW);
            float rh = FloatMath.maybeResolve(cs.height, innerH);
            float sizeW = FloatMath.arAddW(rw, rh, ar, adjW);
            float sizeH = FloatMath.arAddH(rw, rh, ar, adjH);
            this.sizeMain = isRow ? sizeW : sizeH;
            this.sizeCross = isRow ? sizeH : sizeW;

            float rminW = FloatMath.maybeResolve(cs.minWidth, innerW);
            float rminH = FloatMath.maybeResolve(cs.minHeight, innerH);
            float minW = FloatMath.arAddW(rminW, rminH, ar, adjW);
            float minH = FloatMath.arAddH(rminW, rminH, ar, adjH);
            this.minMain = isRow ? minW : minH;
            this.minCross = isRow ? minH : minW;

            float rmaxW = FloatMath.maybeResolve(cs.maxWidth, innerW);
            float rmaxH = FloatMath.maybeResolve(cs.maxHeight, innerH);
            float maxW = FloatMath.arAddW(rmaxW, rmaxH, ar, adjW);
            float maxH = FloatMath.arAddH(rmaxW, rmaxH, ar, adjH);
            this.maxMain = isRow ? maxW : maxH;
            this.maxCross = isRow ? maxH : maxW;

            float insetT = FloatMath.maybeResolve(cs.insetTop, c.nodeInnerH());
            float insetR = FloatMath.maybeResolve(cs.insetRight, innerW);
            float insetB = FloatMath.maybeResolve(cs.insetBottom, c.nodeInnerH());
            float insetL = FloatMath.maybeResolve(cs.insetLeft, innerW);
            this.insetMainStart = isRow ? (isRev ? insetR : insetL) : (isRev ? insetB : insetT);
            this.insetMainEnd = isRow ? (isRev ? insetL : insetR) : (isRev ? insetT : insetB);
            this.insetCrossStart = isRow ? insetT : insetL;
            this.insetCrossEnd = isRow ? insetB : insetR;

            Edges mar = FloatMath.resolveEdgesOrZero(cs.marginTop, cs.marginRight, cs.marginBottom, cs.marginLeft, innerW);
            this.marginTop = mar.top();
            this.marginRight = mar.right();
            this.marginBottom = mar.bottom();
            this.marginLeft = mar.left();

            boolean mAutoT = cs.marginTop.isAuto();
            boolean mAutoR = cs.marginRight.isAuto();
            boolean mAutoB = cs.marginBottom.isAuto();
            boolean mAutoL = cs.marginLeft.isAuto();
            this.marginAutoMainStart = isRow ? (isRev ? mAutoR : mAutoL) : (isRev ? mAutoB : mAutoT);
            this.marginAutoMainEnd = isRow ? (isRev ? mAutoL : mAutoR) : (isRev ? mAutoT : mAutoB);
            this.marginAutoCrossStart = isRow ? mAutoT : mAutoL;
            this.marginAutoCrossEnd = isRow ? mAutoB : mAutoR;
        }

        boolean stretchesCross(boolean isRow) {
            Length crossSize = isRow ? node.style.height : node.style.width;
            return !marginAutoCrossStart && !marginAutoCrossEnd
                && (crossSize.kind() == Length.Kind.STRETCH || alignSelf == Align.STRETCH && crossSize.isAuto());
        }

        float marginMainSum(boolean isRow) { return isRow ? (marginLeft + marginRight) : (marginTop + marginBottom); }
        float marginCrossSum(boolean isRow) { return isRow ? (marginTop + marginBottom) : (marginLeft + marginRight); }
        float marginMainStart(boolean isRow, boolean isRev) { return isRow ? (isRev ? marginRight : marginLeft) : (isRev ? marginBottom : marginTop); }
        float marginMainEnd(boolean isRow, boolean isRev) { return isRow ? (isRev ? marginLeft : marginRight) : (isRev ? marginTop : marginBottom); }
        float marginCrossStart(boolean isRow) { return isRow ? marginTop : marginLeft; }
    }

    private static final class FlexLine {
        final int start, end;
        float crossSize, offsetCross;
        FlexLine(int start, int end) { this.start = start; this.end = end; }
    }

    private static final class AlgoConstants {
        final Direction layoutDirection;
        final boolean isRow, isReverse, isWrap, isWrapReverse, isBalance, definiteHeight;
        /** Requested minimum line count; {@code 0} when the container does not wrap. */
        final int lineCount;
        final boolean knownMainSizeIsDefinite, hasDefiniteMainSize;
        final float minMain, minCross, maxMain, maxCross;
        final float marginCrossSum;
        final float insetMainSum, insetCrossSum;
        final float insetMainStart, insetMainEnd, insetCrossStart, insetCrossEnd;
        final float borderMainStart, borderMainEnd, borderCrossStart, borderCrossEnd;
        final float insetLeft, insetRight, insetBottom;
        final float borderLeft, borderRight, borderBottom;
        final float scrollGutterX, scrollGutterY, scrollGutterMain, scrollGutterCross;
        float gapMain;
        final float gapCross;
        final Align alignItems;
        final Justify alignContent, justifyContent;

        float nodeOuterMain;
        float nodeInnerMain, nodeInnerCross;
        float containerMain, containerCross;
        float innerContainerMain, innerContainerCross;

        AlgoConstants(
            MutableStyle style, Direction layoutDirection,
            float knownW, float knownH, float parentW, boolean definiteHeight,
            Edges padding, Edges border, float minW, float minH, float maxW, float maxH
        ) {
            FlexDirection dir = style.flexDirection;
            this.layoutDirection = layoutDirection;
            this.isRow = dir == FlexDirection.ROW || dir == FlexDirection.ROW_REVERSE;
            this.isReverse = dir == FlexDirection.ROW_REVERSE || dir == FlexDirection.COLUMN_REVERSE;
            this.isWrap = style.flexWrap.isWrap();
            this.isWrapReverse = style.flexWrap.isReverse();
            this.isBalance = style.flexWrap.isBalance();
            this.lineCount = isWrap ? Math.max(1, style.flexLineCount) : 0;
            // A known width is always definite; a height is definite only when the parent said so.
            this.knownMainSizeIsDefinite = isRow || definiteHeight;
            this.hasDefiniteMainSize = knownMainSizeIsDefinite && FloatMath.isDefined(isRow ? knownW : knownH);
            this.definiteHeight = definiteHeight;

            Edges margin = FloatMath.resolveEdgesOrZero(style.marginTop, style.marginRight, style.marginBottom, style.marginLeft, parentW);
            this.minMain = isRow ? minW : minH;
            this.minCross = isRow ? minH : minW;
            this.maxMain = isRow ? maxW : maxH;
            this.maxCross = isRow ? maxH : maxW;
            this.marginCrossSum = isRow ? margin.verticalSum() : margin.horizontalSum();

            this.scrollGutterX = style.overflowY == Overflow.SCROLL ? style.scrollbarWidth : 0.0f;
            this.scrollGutterY = style.overflowX == Overflow.SCROLL ? style.scrollbarWidth : 0.0f;
            this.scrollGutterMain = isRow ? scrollGutterX : scrollGutterY;
            this.scrollGutterCross = isRow ? scrollGutterY : scrollGutterX;

            float iT = padding.top() + border.top();
            float iB = padding.bottom() + border.bottom() + scrollGutterY;
            float iL = padding.left() + border.left() + (layoutDirection == Direction.RTL ? scrollGutterX : 0.0f);
            float iR = padding.right() + border.right() + (layoutDirection == Direction.LTR ? scrollGutterX : 0.0f);
            this.insetLeft = iL;
            this.insetRight = iR;
            this.insetBottom = iB;
            this.borderLeft = border.left();
            this.borderRight = border.right();
            this.borderBottom = border.bottom();

            float iH = iL + iR;
            float iV = iT + iB;
            this.insetMainSum = isRow ? iH : iV;
            this.insetCrossSum = isRow ? iV : iH;
            this.insetMainStart = isRow ? (isReverse ? iR : iL) : (isReverse ? iB : iT);
            this.insetMainEnd = isRow ? (isReverse ? iL : iR) : (isReverse ? iT : iB);
            this.insetCrossStart = isRow ? iT : iL;
            this.insetCrossEnd = isRow ? iB : iR;

            float bT = border.top(), bR = border.right(), bB = border.bottom(), bL = border.left();
            this.borderMainStart = isRow ? (isReverse ? bR : bL) : (isReverse ? bB : bT);
            this.borderMainEnd = isRow ? (isReverse ? bL : bR) : (isReverse ? bT : bB);
            this.borderCrossStart = isRow ? bT : bL;
            this.borderCrossEnd = isRow ? bB : bR;

            float nodeInnerW = FloatMath.maybeSub(knownW, iH);
            float nodeInnerH = FloatMath.maybeSub(knownH, iV);
            this.nodeOuterMain = isRow ? knownW : knownH;
            this.nodeInnerMain = isRow ? nodeInnerW : nodeInnerH;
            this.nodeInnerCross = isRow ? nodeInnerH : nodeInnerW;

            float gapX = FloatMath.resolveOrZero(style.gapX, FloatMath.or(nodeInnerW, 0.0f));
            float gapY = FloatMath.resolveOrZero(style.gapY, definiteHeight ? nodeInnerH : 0.0f);
            this.gapMain = isRow ? gapX : gapY;
            this.gapCross = isRow ? gapY : gapX;

            this.alignItems = style.alignItems == Align.AUTO ? Align.STRETCH : style.alignItems;
            this.alignContent = style.alignContent == Justify.AUTO ? Justify.STRETCH : style.alignContent;
            this.justifyContent = style.justifyContent;
        }

        float clampOuterCross(float size) {
            return FloatMath.f32Max(FloatMath.maybeClamp(size, minCross, maxCross), insetCrossSum - scrollGutterCross);
        }

        /**
         * Definite cross-axis available space is divided between the requested number of lines
         * (after subtracting the cross-axis gaps between them) so that each line is measured
         * against the space it will actually get.
         */
        float dividedCrossSpace(float crossAvailableSpace) {
            if (lineCount > 1) {
                return (crossAvailableSpace - (lineCount - 1.0f) * gapCross) / lineCount;
            }
            return crossAvailableSpace;
        }

        float nodeInnerW() { return isRow ? nodeInnerMain : nodeInnerCross; }
        float nodeInnerH() { return isRow ? nodeInnerCross : nodeInnerMain; }
        float percentHeight() { return definiteHeight ? nodeInnerH() : Float.NaN; }
        float containerW() { return isRow ? containerMain : containerCross; }
        float containerH() { return isRow ? containerCross : containerMain; }
    }

    public static LayoutOutput compute(LayoutTransaction tx, NodeState node, LayoutInput inputs) {
        MutableStyle style = node.style;
        float parentW = inputs.parentWidth;
        float parentH = inputs.parentHeight;
        float ar = style.aspectRatio;

        Edges padding = FloatMath.resolveEdgesOrZero(style.paddingTop, style.paddingRight, style.paddingBottom, style.paddingLeft, parentW);
        Edges border = FloatMath.resolveEdgesOrZero(style.borderTop, style.borderRight, style.borderBottom, style.borderLeft, parentW);
        float pbW = padding.horizontalSum() + border.horizontalSum();
        float pbH = padding.verticalSum() + border.verticalSum();
        boolean contentBox = style.boxSizing == BoxSizing.CONTENT_BOX;
        float adjW = contentBox ? pbW : 0.0f;
        float adjH = contentBox ? pbH : 0.0f;

        float rawMinW = FloatMath.maybeResolve(style.minWidth, parentW);
        float rawMinH = FloatMath.maybeResolve(style.minHeight, parentH);
        float minW = FloatMath.arAddW(rawMinW, rawMinH, ar, adjW);
        float minH = FloatMath.arAddH(rawMinW, rawMinH, ar, adjH);

        float rawMaxW = FloatMath.maybeResolve(style.maxWidth, parentW);
        float rawMaxH = FloatMath.maybeResolve(style.maxHeight, parentH);
        float maxW = FloatMath.arAddW(rawMaxW, rawMaxH, ar, adjW);
        float maxH = FloatMath.arAddH(rawMaxW, rawMaxH, ar, adjH);

        float clampedStyleW = Float.NaN;
        float clampedStyleH = Float.NaN;
        if (inputs.sizingMode == LayoutInput.SIZE_INHERENT) {
            float rawW = FloatMath.maybeResolve(style.width, parentW);
            float rawH = FloatMath.maybeResolve(style.height, parentH);
            clampedStyleW = FloatMath.maybeClamp(FloatMath.arAddW(rawW, rawH, ar, adjW), minW, maxW);
            clampedStyleH = FloatMath.maybeClamp(FloatMath.arAddH(rawW, rawH, ar, adjH), minH, maxH);
        }

        float minMaxDefW = (FloatMath.isDefined(minW) && FloatMath.isDefined(maxW) && maxW <= minW) ? minW : Float.NaN;
        float minMaxDefH = (FloatMath.isDefined(minH) && FloatMath.isDefined(maxH) && maxH <= minH) ? minH : Float.NaN;

        float knownW = FloatMath.or(inputs.knownWidth, FloatMath.maybeMax(FloatMath.or(minMaxDefW, clampedStyleW), pbW));
        float knownH = FloatMath.or(inputs.knownHeight, FloatMath.maybeMax(FloatMath.or(minMaxDefH, clampedStyleH), pbH));

        boolean definiteHeight = FloatMath.isDefined(inputs.knownHeight) ? inputs.knownHeightIsDefinite : FloatMath.isDefined(clampedStyleH);
        AlgoConstants c = new AlgoConstants(style, inputs.resolvedDirection, knownW, knownH, parentW, definiteHeight, padding, border, minW, minH, maxW, maxH);

        if (inputs.runMode == LayoutInput.RUN_COMPUTE_SIZE && FloatMath.isDefined(knownW)
            && (FloatMath.isDefined(knownH) || inputs.axis == LayoutInput.AXIS_HORIZONTAL)) {
            float cross = c.isRow ? knownH : knownW;
            float resolvedCross = FloatMath.isDefined(cross) ? c.clampOuterCross(cross) : 0.0f;
            return LayoutOutput.fromOuterSize(c.isRow ? knownW : resolvedCross, c.isRow ? resolvedCross : FloatMath.or(knownH, 0.0f));
        }

        int childCount = node.children.size();
        ArrayList<FlexItem> items = new ArrayList<>(childCount);
        boolean hasAbsoluteChild = false;
        for (int i = 0; i < childCount; i++) {
            NodeState child = node.children.get(i);
            if (child.style.position == Position.ABSOLUTE) {
                hasAbsoluteChild |= child.style.display != Display.NONE;
            } else if (child.style.display != Display.NONE) {
                items.add(new FlexItem(child, i, c));
            }
        }

        Edges margin = FloatMath.resolveEdgesOrZero(style.marginTop, style.marginRight, style.marginBottom, style.marginLeft, parentW);
        float insetH = c.insetLeft + c.insetRight;
        float insetV = c.isRow ? c.insetCrossSum : c.insetMainSum;
        AvailableSpace availW = FloatMath.isDefined(knownW)
            ? AvailableSpace.available(knownW - insetH)
            : FloatMath.maybeSub(FloatMath.maybeSub(inputs.availableWidth, margin.horizontalSum()), insetH);
        AvailableSpace availH = FloatMath.isDefined(knownH)
            ? AvailableSpace.available(knownH - insetV)
            : FloatMath.maybeSub(FloatMath.maybeSub(inputs.availableHeight, margin.verticalSum()), insetV);
        AvailableSpace availMain = c.isRow ? availW : availH;
        AvailableSpace availCross = c.isRow ? availH : availW;

        determineFlexBaseSize(tx, c, availMain, availCross, items);
        ArrayList<FlexLine> lines = collectFlexLines(c, availMain, items);

        if (FloatMath.isDefined(c.nodeInnerMain)) {
            c.innerContainerMain = c.nodeInnerMain;
            c.containerMain = c.nodeOuterMain;
        } else {
            determineContainerMainSize(tx, availMain, availCross, items, lines, c);
            c.nodeInnerMain = c.innerContainerMain;
            c.nodeOuterMain = c.containerMain;
            if (c.isRow) {
                c.gapMain = FloatMath.resolveOrZero(style.gapX, c.innerContainerMain);
            }
        }

        // If only the container's main size has been requested then we are done, as nothing below changes it.
        // This avoids measuring the cross size of every item.
        if (inputs.runMode == LayoutInput.RUN_COMPUTE_SIZE) {
            boolean mainAxisIsRequested = inputs.axis == LayoutInput.AXIS_HORIZONTAL ? c.isRow
                : inputs.axis == LayoutInput.AXIS_VERTICAL && !c.isRow;
            if (mainAxisIsRequested) {
                return c.isRow
                    ? LayoutOutput.fromOuterSize(c.containerMain, 0.0f)
                    : LayoutOutput.fromOuterSize(0.0f, c.containerMain);
            }
        }

        for (FlexLine line : lines) resolveFlexibleLengths(items, line, c);
        float nodeCrossSize = c.isRow ? knownH : knownW;
        for (FlexLine line : lines) determineHypotheticalCrossSize(tx, items, line, c, nodeCrossSize, availCross);

        calculateChildrenBaselines(tx, knownH, availH, items, lines, c);
        calculateCrossSize(items, lines, nodeCrossSize, c);
        handleAlignContentStretch(lines, nodeCrossSize, c);
        determineUsedCrossSize(items, lines, c);
        distributeRemainingFreeSpace(items, lines, c);
        resolveCrossAxisAutoMargins(items, lines, c);

        float totalLineCross = determineContainerCrossSize(lines, nodeCrossSize, c);
        if (inputs.runMode == LayoutInput.RUN_COMPUTE_SIZE) {
            return LayoutOutput.fromOuterSize(c.containerW(), c.containerH());
        }

        alignFlexLinesPerAlignContent(lines, c, totalLineCross);

        Size inflowContent = finalLayoutPass(tx, items, lines, c);
        Size absoluteContent = hasAbsoluteChild ? performAbsoluteLayout(tx, node, c) : Size.ZERO;
        LayoutEngine.stageHiddenChildren(tx, node);

        float firstBaselineY = Float.NaN;
        if (!lines.isEmpty()) {
            FlexLine firstLine = lines.get(0);
            FlexItem chosen = null;
            for (int i = firstLine.start; i < firstLine.end; i++) {
                FlexItem item = items.get(i);
                if (!c.isRow || item.alignSelf == Align.BASELINE) { chosen = item; break; }
            }
            if (chosen == null && firstLine.start < firstLine.end) chosen = items.get(firstLine.start);
            if (chosen != null) {
                firstBaselineY = (c.isRow ? chosen.offsetCross : chosen.offsetMain) + chosen.baseline;
            }
        }

        return new LayoutOutput(
            c.containerW(), c.containerH(),
            FloatMath.f32Max(inflowContent.width(), absoluteContent.width()),
            FloatMath.f32Max(inflowContent.height(), absoluteContent.height()),
            firstBaselineY, CollapsibleMarginSet.ZERO, CollapsibleMarginSet.ZERO, false
        );
    }

    private static Direction childDir(NodeState child, AlgoConstants c) {
        return child.style.direction == Direction.INHERIT ? c.layoutDirection : child.style.direction;
    }

    private static void determineFlexBaseSize(
        LayoutTransaction tx, AlgoConstants c, AvailableSpace availMain, AvailableSpace availCross, ArrayList<FlexItem> items
    ) {
        boolean isRow = c.isRow;
        float crossParent = c.nodeInnerCross;
        float childParentW = isRow ? Float.NaN : crossParent;
        float childParentH = isRow ? c.percentHeight() : Float.NaN;
        byte mainAxis = isRow ? LayoutInput.AXIS_HORIZONTAL : LayoutInput.AXIS_VERTICAL;

        for (FlexItem child : items) {
            MutableStyle cs = child.node.style;
            float childMinCross = FloatMath.maybeAdd(child.minCross, c.marginCrossSum);
            float childMaxCross = FloatMath.maybeAdd(child.maxCross, c.marginCrossSum);

            AvailableSpace crossAvail;
            if (availCross instanceof AvailableSpace.Definite d) {
                crossAvail = AvailableSpace.available(FloatMath.maybeClamp(
                    c.dividedCrossSpace(FloatMath.or(crossParent, d.value())), childMinCross, childMaxCross));
            } else if (availCross == AvailableSpace.Intrinsic.MIN_CONTENT) {
                crossAvail = FloatMath.isDefined(childMinCross) ? AvailableSpace.available(childMinCross) : AvailableSpace.minContent();
            } else {
                crossAvail = FloatMath.isDefined(childMaxCross) ? AvailableSpace.available(childMaxCross) : AvailableSpace.maxContent();
            }

            float knownCross = child.sizeCross;
            Length crossStyle = isRow ? cs.height : cs.width;
            float crossMargin = child.marginCrossSum(isRow);
            if (Float.isNaN(knownCross)) {
                if (child.stretchesCross(isRow) || (!crossStyle.isSizingKeyword() && child.alignSelf == Align.STRETCH
                    && !child.marginAutoCrossStart && !child.marginAutoCrossEnd)) {
                    knownCross = FloatMath.maybeSub(FloatMath.intoOption(crossAvail), crossMargin);
                } else {
                    AvailableSpace keywordSpace = SizingKeywords.measureSpace(crossStyle,
                        FloatMath.maybeSub(FloatMath.intoOption(crossAvail), crossMargin), isRow ? c.percentHeight() : crossParent);
                    if (keywordSpace != null) crossAvail = FloatMath.maybeAdd(keywordSpace, crossMargin);
                }
            }
            float knownChildW = isRow ? Float.NaN : knownCross;
            float knownChildH = isRow ? knownCross : Float.NaN;

            float boxAdj = cs.boxSizing == BoxSizing.CONTENT_BOX ? child.pbMain : 0.0f;
            float mainPercentBasis = isRow ? c.nodeInnerMain : c.percentHeight();
            float resolvedFlexBasis = FloatMath.maybeAdd(FloatMath.maybeResolve(cs.flexBasis, mainPercentBasis), boxAdj);
            Length mainStyle = cs.flexBasis.isAuto() ? (isRow ? cs.width : cs.height) : cs.flexBasis;
            float mainMargin = child.marginMainSum(isRow);
            float mainStretch = FloatMath.maybeMax(FloatMath.maybeSub(mainPercentBasis, mainMargin), 0.0f);
            if (mainStyle.kind() == Length.Kind.STRETCH) resolvedFlexBasis = mainStretch;

            if (!isRow) {
                child.heightIsDefinite = c.definiteHeight || cs.flexBasis.isPx()
                    || (mainStyle.kind() == Length.Kind.STRETCH && FloatMath.isDefined(resolvedFlexBasis));
                if (cs.flexBasis.isAuto() && !child.heightIsDefinite) {
                    float w = child.stretchesCross(false) && FloatMath.isDefined(crossParent)
                        ? knownChildW : FloatMath.maybeResolve(cs.width, crossParent);
                    child.heightIsDefinite = FloatMath.isDefined(FloatMath.applyAspectRatioHeight(w, FloatMath.maybeResolve(cs.height, Float.NaN), cs.aspectRatio));
                }
            }

            float basis = cs.flexBasis.isSizingKeyword() ? resolvedFlexBasis : FloatMath.or(resolvedFlexBasis, child.sizeMain);
            if (Float.isNaN(basis)) {
                AvailableSpace keywordSpace = SizingKeywords.measureSpace(mainStyle, mainStretch, mainPercentBasis);
                AvailableSpace mainAvail = keywordSpace != null ? FloatMath.maybeAdd(keywordSpace, mainMargin)
                    : availMain == AvailableSpace.Intrinsic.MIN_CONTENT ? AvailableSpace.minContent() : AvailableSpace.maxContent();
                LayoutOutput out = LayoutEngine.performChildLayout(tx, child.node, new LayoutInput(
                    LayoutInput.RUN_COMPUTE_SIZE, LayoutInput.SIZE_CONTENT, mainAxis,
                    knownChildW, knownChildH, childParentW, childParentH,
                    isRow ? mainAvail : crossAvail, isRow ? crossAvail : mainAvail,
                    false, false, childDir(child.node, c)
                ));
                basis = isRow ? out.width : out.height;
            }

            child.flexBasis = FloatMath.f32Max(basis, child.pbMain);
            child.innerFlexBasis = child.flexBasis - child.pbMain;

            float styleMinMain = FloatMath.or(child.minMain, FloatMath.automaticMinSize(isRow ? cs.overflowX : cs.overflowY));
            if (FloatMath.isDefined(styleMinMain)) {
                child.resolvedMinimumMainSize = styleMinMain;
            } else {
                LayoutOutput minOut = LayoutEngine.performChildLayout(tx, child.node, new LayoutInput(
                    LayoutInput.RUN_COMPUTE_SIZE, LayoutInput.SIZE_CONTENT, mainAxis,
                    knownChildW, knownChildH, childParentW, childParentH,
                    isRow ? AvailableSpace.minContent() : crossAvail, isRow ? crossAvail : AvailableSpace.minContent(),
                    false, false, childDir(child.node, c)
                ));
                float minContentMain = isRow ? minOut.width : minOut.height;
                child.resolvedMinimumMainSize = FloatMath.f32Max(
                    FloatMath.maybeMin(FloatMath.maybeMin(minContentMain, child.sizeMain), child.maxMain),
                    child.pbMain
                );
            }

            child.hypoInnerMain = FloatMath.maybeClamp(child.flexBasis, FloatMath.f32Max(child.resolvedMinimumMainSize, child.pbMain), child.maxMain);
            child.hypoOuterMain = child.hypoInnerMain + child.marginMainSum(isRow);
        }
    }

    private static ArrayList<FlexLine> collectFlexLines(AlgoConstants c, AvailableSpace rawMainAvail, ArrayList<FlexItem> items) {
        if (c.isBalance) {
            return collectBalancedFlexLines(c, rawMainAvail, items);
        }
        ArrayList<FlexLine> lines = new ArrayList<>();
        if (!c.isWrap) {
            lines.add(new FlexLine(0, items.size()));
            return lines;
        }
        AvailableSpace mainAvail = FloatMath.isDefined(c.maxMain)
            ? AvailableSpace.available(FloatMath.maybeMax(FloatMath.or(FloatMath.intoOption(rawMainAvail), c.maxMain), c.minMain))
            : rawMainAvail;

        if (mainAvail == AvailableSpace.Intrinsic.MAX_CONTENT) {
            lines.add(new FlexLine(0, items.size()));
        } else if (mainAvail == AvailableSpace.Intrinsic.MIN_CONTENT) {
            for (int i = 0; i < items.size(); i++) lines.add(new FlexLine(i, i + 1));
        } else if (mainAvail instanceof AvailableSpace.Definite d) {
            float limit = d.value();
            int start = 0;
            while (start < items.size()) {
                float lineLen = 0.0f;
                int end = items.size();
                for (int i = start; i < items.size(); i++) {
                    lineLen += items.get(i).hypoOuterMain + (i == start ? 0.0f : c.gapMain);
                    if (lineLen > limit && i != start) { end = i; break; }
                }
                lines.add(new FlexLine(start, end));
                start = end;
            }
        }
        return lines;
    }

    /**
     * Divide definite cross-axis available space between the requested number of flex lines, so that items
     * are measured against the space a line will actually get.
     */
    private static AvailableSpace dividedCrossSpace(AvailableSpace crossAvailableSpace, AlgoConstants c) {
        if (crossAvailableSpace instanceof AvailableSpace.Definite d) {
            return AvailableSpace.available(c.dividedCrossSpace(d.value()));
        }
        return crossAvailableSpace;
    }

    /**
     * Collect flex items into balanced lines ({@code flex-wrap: balance}), such that the largest line is as
     * small as possible. See <a href="https://drafts.csswg.org/css-flexbox-2/#balance-values">balance values</a>.
     */
    private static ArrayList<FlexLine> collectBalancedFlexLines(
        AlgoConstants c, AvailableSpace rawMainAvail, ArrayList<FlexItem> items
    ) {
        ArrayList<FlexLine> lines = new ArrayList<>();
        if (items.isEmpty()) return lines;

        // If the container's known main size is derived from its own content (and is thus indefinite) then
        // items are balanced without a size limit, matching how the container was sized under a
        // min/max-content constraint.
        AvailableSpace mainAvail;
        if (c.knownMainSizeIsDefinite) {
            if (FloatMath.isDefined(c.maxMain)) {
                // If the container's main size is not definite then it is at most the max main size, so the max
                // size (and not the available space) is the limit that items wrap against.
                float available = FloatMath.or(FloatMath.intoOption(rawMainAvail), c.maxMain);
                if (!c.hasDefiniteMainSize) available = FloatMath.f32Min(available, c.maxMain);
                mainAvail = AvailableSpace.available(FloatMath.maybeMax(available, c.minMain));
            } else if (!c.isRow && !c.hasDefiniteMainSize && rawMainAvail instanceof AvailableSpace.Definite) {
                // A column container's automatic main size is content-based, so definite available space handed
                // down by an ancestor does not constrain where its lines wrap. Automatic widths resolve against
                // available space, so rows do wrap against it.
                mainAvail = AvailableSpace.Intrinsic.MAX_CONTENT;
            } else {
                mainAvail = rawMainAvail;
            }
        } else {
            mainAvail = AvailableSpace.Intrinsic.MAX_CONTENT;
        }

        // Under a min-content constraint every wrapping opportunity is taken, the same as greedy wrapping.
        if (mainAvail == AvailableSpace.Intrinsic.MIN_CONTENT) {
            for (int i = 0; i < items.size(); i++) lines.add(new FlexLine(i, i + 1));
            return lines;
        }

        float lineBreakSize = FloatMath.intoOption(mainAvail);
        if (Float.isNaN(lineBreakSize)) lineBreakSize = Float.POSITIVE_INFINITY;
        float[] itemSizes = new float[items.size()];
        for (int i = 0; i < itemSizes.length; i++) itemSizes[i] = items.get(i).hypoOuterMain;

        int start = 0;
        for (int count : FlexBalance.lineItemCounts(itemSizes, lineBreakSize, c.gapMain, Math.max(1, c.lineCount))) {
            lines.add(new FlexLine(start, start + count));
            start += count;
        }
        return lines;
    }

    /**
     * Fit-content main size of a balanced container: the longest line when the items are balanced across the
     * requested minimum line count without a size limit, clamped to the available space. This lets a container
     * produce several lines that all fit within the available space, instead of stretching to fill it.
     */
    private static float balancedFitContentMainSize(
        float size, float available, ArrayList<FlexItem> items, AlgoConstants c
    ) {
        int itemCount = items.size();
        if (itemCount == 0) return size;

        boolean isRow = c.isRow;
        float[] itemLengths = new float[itemCount];
        for (int i = 0; i < itemCount; i++) {
            FlexItem child = items.get(i);
            itemLengths[i] = FloatMath.f32Max(
                FloatMath.maybeMax(child.flexBasis, child.minMain) + child.marginMainSum(isRow), child.pbMain
            );
        }

        float widestLine = 0.0f;
        int index = 0;
        for (int count : FlexBalance.lineItemCounts(itemLengths, Float.POSITIVE_INFINITY, c.gapMain, Math.max(1, c.lineCount))) {
            float lineLength = sumAxisGaps(c.gapMain, count);
            for (int i = index; i < index + count; i++) lineLength += itemLengths[i];
            widestLine = FloatMath.f32Max(widestLine, lineLength);
            index += count;
        }

        float maxContentSize = widestLine + c.insetMainSum;
        return FloatMath.f32Max(size, FloatMath.f32Min(maxContentSize, available));
    }

    private static void determineContainerMainSize(
        LayoutTransaction tx, AvailableSpace availMain, AvailableSpace availCross,
        ArrayList<FlexItem> items, ArrayList<FlexLine> lines, AlgoConstants c
    ) {
        boolean isRow = c.isRow;
        float mainInset = c.insetMainSum;
        float outerMainSize = c.nodeOuterMain;

        if (Float.isNaN(outerMainSize)) {
            if (availMain instanceof AvailableSpace.Definite d) {
                float size = longestLineMainSize(items, lines, c) + mainInset;
                if (c.isBalance) {
                    outerMainSize = balancedFitContentMainSize(size, d.value(), items, c);
                } else {
                    outerMainSize = lines.size() > 1 ? FloatMath.f32Max(size, d.value()) : size;
                }
            } else if (availMain == AvailableSpace.Intrinsic.MIN_CONTENT && c.isWrap) {
                outerMainSize = longestLineMainSize(items, lines, c) + mainInset;
            } else {
                float mainSize = 0.0f;
                for (FlexLine line : lines) {
                    for (int i = line.start; i < line.end; i++) {
                        FlexItem item = items.get(i);
                        MutableStyle cs = item.node.style;
                        float clampingBasis = isRow ? FloatMath.maybeMax(item.flexBasis, item.sizeMain) : item.flexBasis;
                        float flexBasisMin = cs.flexShrink == 0.0f ? clampingBasis : Float.NaN;
                        float flexBasisMax = cs.flexGrow == 0.0f ? clampingBasis : Float.NaN;

                        float minMainSize = FloatMath.f32Max(
                            FloatMath.or(FloatMath.or(FloatMath.maybeMax(item.minMain, flexBasisMin), flexBasisMin), item.resolvedMinimumMainSize),
                            item.resolvedMinimumMainSize
                        );
                        float maxMainSize = FloatMath.or(
                            FloatMath.or(FloatMath.maybeMin(item.maxMain, flexBasisMax), flexBasisMax),
                            Float.POSITIVE_INFINITY
                        );

                        float marginMain = item.marginMainSum(isRow);
                        float contentContribution;
                        if (FloatMath.isDefined(item.sizeMain) && (maxMainSize <= minMainSize || maxMainSize <= item.sizeMain)) {
                            contentContribution = FloatMath.f32Max(FloatMath.f32Min(item.sizeMain, maxMainSize), minMainSize) + marginMain;
                        } else if (maxMainSize <= minMainSize) {
                            contentContribution = minMainSize + marginMain;
                        } else if (FloatMath.isScrollContainer(cs.overflowX) || FloatMath.isScrollContainer(cs.overflowY)) {
                            contentContribution = item.flexBasis + marginMain;
                        } else {
                            AvailableSpace childCrossAvail = availCross;
                            if (childCrossAvail instanceof AvailableSpace.Definite d) {
                                childCrossAvail = AvailableSpace.available(c.dividedCrossSpace(FloatMath.or(c.nodeInnerCross, d.value())));
                            }
                            childCrossAvail = FloatMath.maybeClamp(childCrossAvail,
                                FloatMath.maybeAdd(item.minCross, c.marginCrossSum),
                                FloatMath.maybeAdd(item.maxCross, c.marginCrossSum));

                            float knownCross = item.sizeCross;
                            if (item.alignSelf == Align.STRETCH && Float.isNaN(knownCross)) {
                                knownCross = FloatMath.maybeSub(FloatMath.intoOption(childCrossAvail), item.marginCrossSum(isRow));
                            }

                            LayoutOutput out = LayoutEngine.performChildLayout(tx, item.node, new LayoutInput(
                                LayoutInput.RUN_COMPUTE_SIZE, LayoutInput.SIZE_INHERENT,
                                isRow ? LayoutInput.AXIS_HORIZONTAL : LayoutInput.AXIS_VERTICAL,
                                isRow ? Float.NaN : knownCross, isRow ? knownCross : Float.NaN,
                                c.nodeInnerW(), c.percentHeight(),
                                isRow ? availMain : childCrossAvail, isRow ? childCrossAvail : availMain,
                                false, false, childDir(item.node, c)
                            ));
                            float contentMain = isRow ? out.width : out.height;
                            float base = isRow ? contentMain : FloatMath.f32Max(contentMain, item.flexBasis);
                            contentContribution = FloatMath.maybeClamp(base + marginMain, item.minMain, item.maxMain);
                        }

                        float diff = contentContribution - marginMain - item.flexBasis;
                        if (diff > 0.0f) {
                            item.contentFlexFraction = diff / FloatMath.f32Max(1.0f, cs.flexGrow);
                        } else if (diff < 0.0f) {
                            float scaledShrink = FloatMath.f32Max(1.0f, cs.flexShrink) * item.innerFlexBasis;
                            item.contentFlexFraction = scaledShrink == 0.0f ? 0.0f : diff / scaledShrink;
                        } else {
                            item.contentFlexFraction = 0.0f;
                        }
                    }

                    float itemMainSum = 0.0f;
                    float largestItem = 0.0f;
                    for (int i = line.start; i < line.end; i++) {
                        FlexItem item = items.get(i);
                        MutableStyle cs = item.node.style;
                        float frac = item.contentFlexFraction;
                        float contribution = frac > 0.0f ? FloatMath.f32Max(1.0f, cs.flexGrow) * frac
                            : FloatMath.f32Max(1.0f, cs.flexShrink) * item.innerFlexBasis * frac;
                        float size = item.flexBasis + (frac > 0.0f && cs.flexGrow == 0.0f ? 0.0f : contribution);
                        float max = FloatMath.maybeMax(item.maxMain, item.resolvedMinimumMainSize);
                        float margin = item.marginMainSum(isRow);
                        itemMainSum += FloatMath.maybeClamp(size, item.resolvedMinimumMainSize, max) + margin;
                        if (isRow && c.isWrap) {
                            largestItem = FloatMath.f32Max(largestItem, item.flexBasis + contribution + margin);
                        }
                    }
                    float lineSize = itemMainSum + sumAxisGaps(c.gapMain, line.end - line.start);
                    mainSize = FloatMath.f32Max(mainSize, FloatMath.f32Max(largestItem, lineSize));
                }
                outerMainSize = mainSize + mainInset;
            }
        }

        outerMainSize = FloatMath.f32Max(FloatMath.maybeClamp(outerMainSize, c.minMain, c.maxMain), mainInset - c.scrollGutterMain);
        float innerMainSize = FloatMath.f32Max(outerMainSize - mainInset, 0.0f);
        c.containerMain = outerMainSize;
        c.innerContainerMain = innerMainSize;
        c.nodeInnerMain = innerMainSize;
    }

    private static float longestLineMainSize(ArrayList<FlexItem> items, ArrayList<FlexLine> lines, AlgoConstants c) {
        boolean isRow = c.isRow;
        float longest = 0.0f;
        for (FlexLine line : lines) {
            float lineGap = sumAxisGaps(c.gapMain, line.end - line.start);
            float lineMainSize = 0.0f;
            for (int i = line.start; i < line.end; i++) {
                FlexItem child = items.get(i);
                lineMainSize += FloatMath.f32Max(FloatMath.maybeMax(child.flexBasis, child.minMain) + child.marginMainSum(isRow), child.pbMain);
            }
            longest = FloatMath.f32Max(longest, lineMainSize + lineGap);
        }
        return longest;
    }

    private static void resolveFlexibleLengths(ArrayList<FlexItem> items, FlexLine line, AlgoConstants c) {
        boolean isRow = c.isRow;
        int len = line.end - line.start;
        float totalGap = sumAxisGaps(c.gapMain, len);
        float totalHypoOuterMain = 0.0f;
        for (int i = line.start; i < line.end; i++) totalHypoOuterMain += items.get(i).hypoOuterMain;

        float usedFlexFactor = totalGap + totalHypoOuterMain;
        float innerMain = FloatMath.or(c.nodeInnerMain, 0.0f);
        boolean growing = usedFlexFactor < innerMain;
        boolean shrinking = usedFlexFactor > innerMain;
        boolean exactlySized = !growing && !shrinking;

        for (int i = line.start; i < line.end; i++) {
            FlexItem child = items.get(i);
            MutableStyle cs = child.node.style;
            child.targetMain = child.hypoInnerMain;
            if (exactlySized || (cs.flexGrow == 0.0f && cs.flexShrink == 0.0f)
                || (growing && child.flexBasis > child.hypoInnerMain)
                || (shrinking && child.flexBasis < child.hypoInnerMain)) {
                child.frozen = true;
                child.outerTargetMain = child.hypoInnerMain + child.marginMainSum(isRow);
            }
        }
        if (exactlySized) return;

        float initialUsed = totalGap;
        for (int i = line.start; i < line.end; i++) {
            FlexItem child = items.get(i);
            initialUsed += child.frozen ? child.outerTargetMain : (child.flexBasis + child.marginMainSum(isRow));
        }
        float initialFreeSpace = FloatMath.or(FloatMath.maybeSub(c.nodeInnerMain, initialUsed), 0.0f);

        int[] unfrozen = new int[len];
        while (true) {
            int unfrozenCount = 0;
            float usedSpace = totalGap;
            float sumGrow = 0.0f;
            float sumShrink = 0.0f;
            for (int i = line.start; i < line.end; i++) {
                FlexItem child = items.get(i);
                if (child.frozen) {
                    usedSpace += child.outerTargetMain;
                } else {
                    usedSpace += child.flexBasis + child.marginMainSum(isRow);
                    unfrozen[unfrozenCount++] = i;
                    sumGrow += child.node.style.flexGrow;
                    sumShrink += child.node.style.flexShrink;
                }
            }
            if (unfrozenCount == 0) break;

            float remaining = FloatMath.maybeSub(c.nodeInnerMain, usedSpace);
            float freeSpace;
            if (growing && sumGrow < 1.0f) {
                freeSpace = FloatMath.maybeMin(initialFreeSpace * sumGrow - totalGap, remaining);
            } else if (shrinking && sumShrink < 1.0f) {
                freeSpace = FloatMath.maybeMax(initialFreeSpace * sumShrink - totalGap, remaining);
            } else {
                freeSpace = FloatMath.or(remaining, usedFlexFactor - usedSpace);
            }

            if (Float.isFinite(freeSpace) && freeSpace != 0.0f) {
                if (growing && sumGrow > 0.0f) {
                    for (int k = 0; k < unfrozenCount; k++) {
                        FlexItem child = items.get(unfrozen[k]);
                        child.targetMain = child.flexBasis + freeSpace * (child.node.style.flexGrow / sumGrow);
                    }
                } else if (shrinking && sumShrink > 0.0f) {
                    float sumScaled = 0.0f;
                    for (int k = 0; k < unfrozenCount; k++) {
                        FlexItem child = items.get(unfrozen[k]);
                        sumScaled += child.innerFlexBasis * child.node.style.flexShrink;
                    }
                    if (sumScaled > 0.0f) {
                        for (int k = 0; k < unfrozenCount; k++) {
                            FlexItem child = items.get(unfrozen[k]);
                            child.targetMain = child.flexBasis + freeSpace * ((child.innerFlexBasis * child.node.style.flexShrink) / sumScaled);
                        }
                    }
                }
            }

            float totalViolation = 0.0f;
            for (int k = 0; k < unfrozenCount; k++) {
                FlexItem child = items.get(unfrozen[k]);
                float clamped = FloatMath.f32Max(FloatMath.maybeClamp(child.targetMain, child.resolvedMinimumMainSize, child.maxMain), 0.0f);
                child.violation = clamped - child.targetMain;
                child.targetMain = clamped;
                child.outerTargetMain = clamped + child.marginMainSum(isRow);
                totalViolation += child.violation;
            }

            for (int k = 0; k < unfrozenCount; k++) {
                FlexItem child = items.get(unfrozen[k]);
                child.frozen = totalViolation > 0.0f ? (child.violation > 0.0f)
                    : totalViolation < 0.0f ? (child.violation < 0.0f) : true;
            }
        }
    }

    private static void determineHypotheticalCrossSize(
        LayoutTransaction tx, ArrayList<FlexItem> items, FlexLine line, AlgoConstants c,
        float nodeCrossSize, AvailableSpace containerAvailCross
    ) {
        boolean isRow = c.isRow;
        AvailableSpace childKnownMain = AvailableSpace.available(c.containerMain);
        // If the container is single-line and has a definite cross size then that is the cross size of the
        // line, whatever the hypothetical cross sizes of the items are.
        boolean lineCrossSizeIsKnown = !c.isWrap && FloatMath.isDefined(nodeCrossSize);

        for (int i = line.start; i < line.end; i++) {
            FlexItem child = items.get(i);
            if (isRow) {
                MutableStyle cs = child.node.style;
                float w = FloatMath.maybeResolve(cs.width, c.nodeInnerMain);
                float h = FloatMath.maybeResolve(cs.height, c.definiteHeight ? c.nodeInnerCross : Float.NaN);
                child.heightIsDefinite = FloatMath.isDefined(FloatMath.applyAspectRatioHeight(w, h, cs.aspectRatio));
            }
            // An item that will be stretched to a line whose cross size is already known is not measured: its
            // hypothetical cross size would be used neither for the line nor for the item.
            if (lineCrossSizeIsKnown && child.stretchesCross(isRow)) {
                continue;
            }
            Length crossStyle = isRow ? child.node.style.height : child.node.style.width;
            float crossMargin = child.marginCrossSum(isRow);
            float stretchCross = FloatMath.maybeMax(FloatMath.maybeSub(c.dividedCrossSpace(nodeCrossSize), crossMargin), 0.0f);
            float childCross = FloatMath.maybeClamp(child.sizeCross, child.minCross, child.maxCross);
            if (FloatMath.isDefined(stretchCross) && crossStyle.kind() == Length.Kind.STRETCH) {
                MutableStyle cs = child.node.style;
                float crossBasis = isRow ? c.percentHeight() : c.nodeInnerCross;
                float adjustment = cs.boxSizing == BoxSizing.CONTENT_BOX ? child.pbCross : 0.0f;
                float min = FloatMath.maybeAdd(FloatMath.maybeResolve(isRow ? cs.minHeight : cs.minWidth, crossBasis), adjustment);
                float max = FloatMath.maybeAdd(FloatMath.maybeResolve(isRow ? cs.maxHeight : cs.maxWidth, crossBasis), adjustment);
                childCross = FloatMath.maybeClamp(stretchCross, min, max);
            }
            childCross = FloatMath.maybeMax(childCross, child.pbCross);
            float childInnerCross;
            if (FloatMath.isDefined(childCross)) {
                childInnerCross = childCross;
            } else {
                AvailableSpace childAvailCross = FloatMath.maybeMax(FloatMath.maybeClamp(
                    dividedCrossSpace(containerAvailCross, c), child.minCross, child.maxCross), child.pbCross);
                AvailableSpace keywordSpace = SizingKeywords.measureSpace(crossStyle,
                    FloatMath.maybeSub(FloatMath.intoOption(childAvailCross), crossMargin), isRow ? c.percentHeight() : c.nodeInnerCross);
                if (keywordSpace != null) childAvailCross = FloatMath.maybeAdd(keywordSpace, crossMargin);
                LayoutOutput out = LayoutEngine.performChildLayout(tx, child.node, new LayoutInput(
                    LayoutInput.RUN_COMPUTE_SIZE, LayoutInput.SIZE_CONTENT,
                    isRow ? LayoutInput.AXIS_VERTICAL : LayoutInput.AXIS_HORIZONTAL,
                    isRow ? child.targetMain : childCross, isRow ? childCross : child.targetMain,
                    c.nodeInnerW(), c.percentHeight(),
                    isRow ? childKnownMain : childAvailCross, isRow ? childAvailCross : childKnownMain,
                    false, false, childDir(child.node, c), !isRow && child.heightIsDefinite
                ));
                childInnerCross = FloatMath.f32Max(FloatMath.maybeClamp(isRow ? out.height : out.width, child.minCross, child.maxCross), child.pbCross);
            }
            child.hypoInnerCross = childInnerCross;
            child.hypoOuterCross = childInnerCross + child.marginCrossSum(isRow);
        }
    }

    private static void calculateChildrenBaselines(
        LayoutTransaction tx, float nodeH, AvailableSpace availH,
        ArrayList<FlexItem> items, ArrayList<FlexLine> lines, AlgoConstants c
    ) {
        if (!c.isRow) return;
        for (FlexLine line : lines) {
            int baselineCount = 0;
            for (int i = line.start; i < line.end; i++) {
                if (items.get(i).alignSelf == Align.BASELINE) baselineCount++;
            }
            if (baselineCount <= 1) continue;
            for (int i = line.start; i < line.end; i++) {
                FlexItem child = items.get(i);
                if (child.alignSelf != Align.BASELINE) continue;
                LayoutOutput out = LayoutEngine.performChildLayout(tx, child.node, new LayoutInput(
                    LayoutInput.RUN_PERFORM_LAYOUT, LayoutInput.SIZE_CONTENT, LayoutInput.AXIS_BOTH,
                    child.targetMain, child.hypoInnerCross, c.nodeInnerW(), c.percentHeight(),
                    AvailableSpace.available(c.containerMain), FloatMath.maybeSet(availH, nodeH),
                    false, false, childDir(child.node, c), child.heightIsDefinite
                ));
                child.baseline = FloatMath.or(out.firstBaselineY, out.height) + child.marginTop;
            }
        }
    }

    private static void calculateCrossSize(ArrayList<FlexItem> items, ArrayList<FlexLine> lines, float nodeCrossSize, AlgoConstants c) {
        if (!c.isWrap && FloatMath.isDefined(nodeCrossSize)) {
            lines.get(0).crossSize = FloatMath.f32Max(FloatMath.maybeClamp(nodeCrossSize, c.minCross, c.maxCross) - c.insetCrossSum, 0.0f);
            return;
        }
        for (FlexLine line : lines) {
            float maxBaseline = 0.0f;
            for (int i = line.start; i < line.end; i++) maxBaseline = Math.max(maxBaseline, items.get(i).baseline);
            float lineCross = 0.0f;
            for (int i = line.start; i < line.end; i++) {
                FlexItem child = items.get(i);
                float itemCross = (child.alignSelf == Align.BASELINE && !child.marginAutoCrossStart && !child.marginAutoCrossEnd)
                    ? (maxBaseline - child.baseline + child.hypoOuterCross) : child.hypoOuterCross;
                lineCross = Math.max(lineCross, itemCross);
            }
            line.crossSize = lineCross;
        }
        if (!c.isWrap) {
            lines.get(0).crossSize = FloatMath.maybeClamp(
                lines.get(0).crossSize,
                FloatMath.maybeSub(c.minCross, c.insetCrossSum),
                FloatMath.maybeSub(c.maxCross, c.insetCrossSum)
            );
        }
    }

    private static void handleAlignContentStretch(ArrayList<FlexLine> lines, float nodeCrossSize, AlgoConstants c) {
        if (c.alignContent != Justify.STRETCH || lines.isEmpty()) return;
        float clamped = FloatMath.maybeClamp(FloatMath.or(nodeCrossSize, c.minCross), c.minCross, c.maxCross);
        float containerMinInnerCross = Float.isNaN(clamped) ? 0.0f : FloatMath.f32Max(clamped - c.insetCrossSum, 0.0f);
        float linesTotal = sumAxisGaps(c.gapCross, lines.size());
        for (FlexLine line : lines) linesTotal += line.crossSize;
        if (linesTotal < containerMinInnerCross) {
            float add = (containerMinInnerCross - linesTotal) / lines.size();
            for (FlexLine line : lines) line.crossSize += add;
        }
    }

    private static void determineUsedCrossSize(ArrayList<FlexItem> items, ArrayList<FlexLine> lines, AlgoConstants c) {
        boolean isRow = c.isRow;
        for (FlexLine line : lines) {
            for (int i = line.start; i < line.end; i++) {
                FlexItem child = items.get(i);
                float targetCross;
                if (child.stretchesCross(isRow)) {
                    if (isRow) child.heightIsDefinite = true;
                    MutableStyle cs = child.node.style;
                    float boxAdj = cs.boxSizing == BoxSizing.CONTENT_BOX ? child.pbCross : 0.0f;
                    float maxIgnoringAr = FloatMath.maybeAdd(
                        FloatMath.maybeResolve(isRow ? cs.maxHeight : cs.maxWidth, isRow ? c.percentHeight() : c.nodeInnerCross), boxAdj);
                    float minCross = child.minCross;
                    if ((isRow ? cs.height : cs.width).kind() == Length.Kind.STRETCH) {
                        minCross = FloatMath.maybeAdd(FloatMath.maybeResolve(isRow ? cs.minHeight : cs.minWidth,
                            isRow ? c.percentHeight() : c.nodeInnerCross), boxAdj);
                    }
                    targetCross = FloatMath.maybeClamp(line.crossSize - child.marginCrossSum(isRow), minCross, maxIgnoringAr);
                } else {
                    targetCross = child.hypoInnerCross;
                }
                child.targetCross = targetCross;
                child.outerTargetCross = targetCross + child.marginCrossSum(isRow);
            }
        }
    }

    private static void distributeRemainingFreeSpace(ArrayList<FlexItem> items, ArrayList<FlexLine> lines, AlgoConstants c) {
        boolean isRow = c.isRow;
        for (FlexLine line : lines) {
            int numItems = line.end - line.start;
            float usedSpace = sumAxisGaps(c.gapMain, numItems);
            int numAutoMargins = 0;
            for (int i = line.start; i < line.end; i++) {
                FlexItem child = items.get(i);
                usedSpace += child.outerTargetMain;
                if (child.marginAutoMainStart) numAutoMargins++;
                if (child.marginAutoMainEnd) numAutoMargins++;
            }
            float freeSpace = c.innerContainerMain - usedSpace;
            if (freeSpace > 0.0f && numAutoMargins > 0) {
                float margin = freeSpace / numAutoMargins;
                for (int i = line.start; i < line.end; i++) {
                    FlexItem child = items.get(i);
                    if (child.marginAutoMainStart) {
                        if (isRow) child.marginLeft = margin; else child.marginTop = margin;
                    }
                    if (child.marginAutoMainEnd) {
                        if (isRow) child.marginRight = margin; else child.marginBottom = margin;
                    }
                }
            }

            Justify mode = Alignment.applyAlignmentFallback(freeSpace, numItems, c.justifyContent == Justify.AUTO ? Justify.FLEX_START : c.justifyContent);
            for (int idx = 0; idx < numItems; idx++) {
                FlexItem child = items.get(c.isReverse ? (line.end - 1 - idx) : (line.start + idx));
                child.offsetMain = Alignment.computeAlignmentOffset(freeSpace, numItems, c.gapMain, mode, c.isReverse, idx == 0);
            }
        }
    }

    private static void resolveCrossAxisAutoMargins(ArrayList<FlexItem> items, ArrayList<FlexLine> lines, AlgoConstants c) {
        boolean isRow = c.isRow;
        for (FlexLine line : lines) {
            float maxBaseline = 0.0f;
            for (int i = line.start; i < line.end; i++) maxBaseline = Math.max(maxBaseline, items.get(i).baseline);
            for (int i = line.start; i < line.end; i++) {
                FlexItem child = items.get(i);
                float freeSpace = line.crossSize - child.outerTargetCross;
                if (child.marginAutoCrossStart && child.marginAutoCrossEnd) {
                    float half = freeSpace / 2.0f;
                    if (isRow) { child.marginTop = half; child.marginBottom = half; }
                    else { child.marginLeft = half; child.marginRight = half; }
                } else if (child.marginAutoCrossStart) {
                    if (isRow) child.marginTop = freeSpace; else child.marginLeft = freeSpace;
                } else if (child.marginAutoCrossEnd) {
                    if (isRow) child.marginBottom = freeSpace; else child.marginRight = freeSpace;
                } else {
                    child.offsetCross = alignFlexItemAlongCrossAxis(child, freeSpace, maxBaseline, c);
                }
            }
        }
    }

    private static float alignFlexItemAlongCrossAxis(FlexItem child, float freeSpace, float maxBaseline, AlgoConstants c) {
        boolean crossRev = !c.isRow && c.layoutDirection == Direction.RTL;
        Align kw = Alignment.resolveSelfAlignmentSafety(child.alignSelf, freeSpace < 0.0f);
        if (kw == Align.START) return crossRev ? freeSpace : 0.0f;
        if (kw == Align.FLEX_START || kw == Align.STRETCH) return (c.isWrapReverse ^ crossRev) ? freeSpace : 0.0f;
        if (kw == Align.END) return crossRev ? 0.0f : freeSpace;
        if (kw == Align.FLEX_END) return (c.isWrapReverse ^ crossRev) ? 0.0f : freeSpace;
        if (kw == Align.CENTER) return freeSpace / 2.0f;
        if (kw == Align.BASELINE) {
            if (c.isRow) return maxBaseline - child.baseline;
            return (c.isWrapReverse ^ (crossRev && !c.isWrap)) ? freeSpace : 0.0f;
        }
        return 0.0f;
    }

    private static float determineContainerCrossSize(ArrayList<FlexLine> lines, float nodeCrossSize, AlgoConstants c) {
        float totalGap = sumAxisGaps(c.gapCross, lines.size());
        float totalLineCross = 0.0f;
        for (FlexLine line : lines) totalLineCross += line.crossSize;
        float base = FloatMath.or(nodeCrossSize, totalLineCross + totalGap + c.insetCrossSum);
        float outer = c.clampOuterCross(base);
        c.containerCross = outer;
        c.innerContainerCross = FloatMath.f32Max(outer - c.insetCrossSum, 0.0f);
        return totalLineCross;
    }

    private static void alignFlexLinesPerAlignContent(ArrayList<FlexLine> lines, AlgoConstants c, float totalCrossSize) {
        int numLines = lines.size();
        float freeSpace = c.innerContainerCross - totalCrossSize - sumAxisGaps(c.gapCross, numLines);
        Justify mode = Alignment.applyAlignmentFallback(freeSpace, numLines, c.alignContent);
        for (int i = 0; i < numLines; i++) {
            lines.get(c.isWrapReverse ? (numLines - 1 - i) : i).offsetCross =
                Alignment.computeAlignmentOffset(freeSpace, numLines, c.gapCross, mode, c.isWrapReverse, i == 0);
        }
    }

    private static Size finalLayoutPass(LayoutTransaction tx, ArrayList<FlexItem> items, ArrayList<FlexLine> lines, AlgoConstants c) {
        boolean isRow = c.isRow;
        boolean isRtlColumn = !isRow && c.layoutDirection == Direction.RTL;
        boolean isRtlRow = isRow && c.layoutDirection == Direction.RTL;
        float containerW = c.containerW();
        float containerH = c.containerH();
        float totalOffsetCross = isRtlColumn ? (containerW - c.insetCrossEnd) : c.insetCrossStart;

        float contentW = 0.0f;
        float contentH = 0.0f;
        AvailableSpace avW = AvailableSpace.available(containerW);
        AvailableSpace avH = AvailableSpace.available(containerH);

        int lineCount = lines.size();
        for (int idx = 0; idx < lineCount; idx++) {
            FlexLine line = lines.get(c.isWrapReverse ? (lineCount - 1 - idx) : idx);
            float totalOffsetMain = isRtlRow ? (containerW - c.insetMainEnd) : c.insetMainStart;
            if (isRtlColumn) totalOffsetCross -= line.offsetCross + line.crossSize;

            int numItems = line.end - line.start;
            for (int k = 0; k < numItems; k++) {
                FlexItem item = items.get(c.isReverse ? (line.end - 1 - k) : (line.start + k));
                MutableStyle cs = item.node.style;

                LayoutOutput out = LayoutEngine.performChildLayout(tx, item.node, new LayoutInput(
                    LayoutInput.RUN_PERFORM_LAYOUT, LayoutInput.SIZE_CONTENT, LayoutInput.AXIS_BOTH,
                    isRow ? item.targetMain : item.targetCross, isRow ? item.targetCross : item.targetMain,
                    c.nodeInnerW(), c.percentHeight(), avW, avH,
                    false, false, childDir(item.node, c), item.heightIsDefinite
                ));

                float mainRelInset = isRtlRow
                    ? FloatMath.or(FloatMath.or(item.insetMainEnd, -item.insetMainStart), 0.0f)
                    : FloatMath.or(FloatMath.or(item.insetMainStart, -item.insetMainEnd), 0.0f);
                float crossRelInset = isRtlColumn
                    ? FloatMath.or(FloatMath.or(-item.insetCrossEnd, item.insetCrossStart), 0.0f)
                    : FloatMath.or(FloatMath.or(item.insetCrossStart, -item.insetCrossEnd), 0.0f);
                float effLineOffsetCross = isRtlColumn ? 0.0f : line.offsetCross;

                float mStart = item.marginMainStart(isRow, c.isReverse);
                float mEnd = item.marginMainEnd(isRow, c.isReverse);
                float mCrossStart = item.marginCrossStart(isRow);

                float offMain = isRtlRow
                    ? (totalOffsetMain - item.offsetMain - mEnd - mainRelInset - out.width)
                    : (totalOffsetMain + item.offsetMain + mStart + mainRelInset);
                float offCross = totalOffsetCross + item.offsetCross + effLineOffsetCross + mCrossStart + crossRelInset;

                float baseAxis = isRow ? (totalOffsetCross + item.offsetCross + effLineOffsetCross + mCrossStart)
                    : (totalOffsetMain + item.offsetMain + mStart);
                item.baseline = baseAxis + FloatMath.or(out.firstBaselineY, out.height);

                float locX = isRow ? offMain : offCross;
                float locY = isRow ? offCross : offMain;
                float scrollW = cs.overflowY == Overflow.SCROLL ? cs.scrollbarWidth : 0.0f;
                float scrollH = cs.overflowX == Overflow.SCROLL ? cs.scrollbarWidth : 0.0f;

                tx.stageUnrounded(item.node, new Layout(
                    item.order, locX, locY, out.width, out.height,
                    out.contentWidth, out.contentHeight, scrollW, scrollH,
                    item.padding, item.border,
                    new Edges(item.marginTop, item.marginRight, item.marginBottom, item.marginLeft)
                ));

                float step = item.offsetMain + item.marginMainSum(isRow) + (isRow ? out.width : out.height);
                totalOffsetMain += isRtlRow ? -step : step;

                float contribLocX = c.layoutDirection == Direction.RTL ? (containerW - (locX + out.width)) : locX;
                Size contrib = FloatMath.computeContentSizeContribution(
                    contribLocX, locY, out.width, out.height, out.contentWidth, out.contentHeight, cs.overflowX, cs.overflowY
                );
                contentW = FloatMath.f32Max(contentW, contrib.width());
                contentH = FloatMath.f32Max(contentH, contrib.height());
            }
            if (!isRtlColumn) totalOffsetCross += line.offsetCross + line.crossSize;
        }

        contentW += c.layoutDirection == Direction.RTL
            ? (c.insetLeft - c.borderLeft - c.scrollGutterX) : (c.insetRight - c.borderRight - c.scrollGutterX);
        contentH += c.insetBottom - c.borderBottom - c.scrollGutterY;
        return new Size(contentW, contentH);
    }

    private static Size performAbsoluteLayout(LayoutTransaction tx, NodeState node, AlgoConstants c) {
        float containerW = c.containerW();
        float containerH = c.containerH();
        float insetRelW = containerW - (c.borderLeft + c.borderRight) - c.scrollGutterX;
        float insetRelH = containerH - (c.isRow ? (c.borderCrossStart + c.borderCrossEnd) : (c.borderMainStart + c.borderMainEnd)) - c.scrollGutterY;

        float contentW = 0.0f;
        float contentH = 0.0f;
        Edges[] padBrd = new Edges[2];
        float[] m = new float[12];

        for (int order = 0; order < node.children.size(); order++) {
            NodeState child = node.children.get(order);
            MutableStyle cs = child.style;
            if (cs.display == Display.NONE || cs.position != Position.ABSOLUTE) continue;

            Align alignSelf = Alignment.resolveSelfRelative(cs.alignSelf == Align.AUTO ? c.alignItems : cs.alignSelf,
                cs.direction, c.layoutDirection, !c.isRow);
            Align insetAlign = Alignment.resolveSelfRelative(cs.alignSelf, cs.direction, c.layoutDirection, false);
            Align insetJustify = Alignment.resolveSelfRelative(cs.justifySelf, cs.direction, c.layoutDirection, true);
            LayoutOutput out = LayoutEngine.layoutAbsolute(
                tx, child, childDir(child, c), insetRelW, insetRelH, containerW, containerH,
                c.nodeInnerW(), c.nodeInnerH(), padBrd, m
            );
            Edges pad = padBrd[0], brd = padBrd[1];
            float mTop = m[0], mRight = m[1], mBottom = m[2], mLeft = m[3];
            float left = m[4], right = m[5], top = m[6], bottom = m[7];
            float finalW = m[10], finalH = m[11];

            int autoCountW = (Float.isNaN(mLeft) ? 1 : 0) + (Float.isNaN(mRight) ? 1 : 0);
            int autoCountH = (Float.isNaN(mTop) ? 1 : 0) + (Float.isNaN(mBottom) ? 1 : 0);
            float autoMarginW = autoCountW > 0 ? FloatMath.f32Max(containerW - finalW - FloatMath.or(mLeft, 0.0f) - FloatMath.or(mRight, 0.0f), 0.0f) / autoCountW : 0.0f;
            float autoMarginH = autoCountH > 0 ? FloatMath.f32Max(containerH - finalH - FloatMath.or(mTop, 0.0f) - FloatMath.or(mBottom, 0.0f), 0.0f) / autoCountH : 0.0f;

            float resMLeft = FloatMath.or(mLeft, autoMarginW);
            float resMRight = FloatMath.or(mRight, autoMarginW);
            float resMTop = FloatMath.or(mTop, autoMarginH);
            float resMBottom = FloatMath.or(mBottom, autoMarginH);

            boolean isRow = c.isRow;
            boolean mainIsRtl = isRow && c.layoutDirection == Direction.RTL;
            boolean crossIsRtl = !isRow && c.layoutDirection == Direction.RTL;

            float resMMainStart = isRow ? resMLeft : resMTop;
            float resMMainEnd = isRow ? resMRight : resMBottom;
            float resMCrossStart = isRow ? resMTop : resMLeft;
            float resMCrossEnd = isRow ? resMBottom : resMRight;

            Justify jk = Alignment.bareKeyword(c.justifyContent);
            int mainAlignKind = (jk == Justify.END || jk == Justify.FLEX_END) ? 2
                : (jk == Justify.SPACE_EVENLY || jk == Justify.SPACE_AROUND || jk == Justify.CENTER) ? 1 : 0;
            boolean mainStaticReverse = (jk != Justify.START && jk != Justify.END && c.isReverse) ^ mainIsRtl;
            float offsetMain = absAxisOffset(
                isRow ? left : top, isRow ? right : bottom, mainIsRtl, mainStaticReverse,
                c.containerMain, isRow ? finalW : finalH,
                c.isReverse ? c.borderMainEnd : c.borderMainStart, c.isReverse ? c.borderMainStart : c.borderMainEnd, c.scrollGutterMain,
                c.isReverse ? c.insetMainEnd : c.insetMainStart, c.isReverse ? c.insetMainStart : c.insetMainEnd,
                resMMainStart, resMMainEnd, mainAlignKind, isRow ? insetJustify : insetAlign, (isRow ? autoCountW : autoCountH) != 0
            );

            float finalCross = isRow ? finalH : finalW;
            boolean crossOverflows = finalCross + resMCrossStart + resMCrossEnd > c.containerCross - c.insetCrossSum;
            Align ck = Alignment.resolveSelfAlignmentSafety(alignSelf, crossOverflows);
            int crossAlignKind = (ck == Align.END || ck == Align.FLEX_END) ? 2 : ck == Align.CENTER ? 1 : 0;
            boolean crossStaticReverse = (c.isWrapReverse && (ck == Align.STRETCH || ck == Align.FLEX_START || ck == Align.FLEX_END)) ^ crossIsRtl;
            float offsetCross = absAxisOffset(
                isRow ? top : left, isRow ? bottom : right, crossIsRtl, crossStaticReverse,
                c.containerCross, finalCross,
                c.borderCrossStart, c.borderCrossEnd, c.scrollGutterCross,
                c.insetCrossStart, c.insetCrossEnd, resMCrossStart, resMCrossEnd, crossAlignKind,
                isRow ? insetAlign : insetJustify, (isRow ? autoCountH : autoCountW) != 0
            );

            float locX = isRow ? offsetMain : offsetCross;
            float locY = isRow ? offsetCross : offsetMain;
            float scrollW = cs.overflowY == Overflow.SCROLL ? cs.scrollbarWidth : 0.0f;
            float scrollH = cs.overflowX == Overflow.SCROLL ? cs.scrollbarWidth : 0.0f;

            tx.stageUnrounded(child, new Layout(
                order, locX, locY, finalW, finalH,
                out.contentWidth, out.contentHeight, scrollW, scrollH,
                pad, brd, new Edges(resMTop, resMRight, resMBottom, resMLeft)
            ));

            float contribLocX = c.layoutDirection == Direction.RTL ? (containerW - (locX + finalW)) : locX;
            Size contrib = FloatMath.computeContentSizeContribution(
                contribLocX, locY, finalW, finalH, out.contentWidth, out.contentHeight, cs.overflowX, cs.overflowY
            );
            contentW = FloatMath.f32Max(contentW, contrib.width());
            contentH = FloatMath.f32Max(contentH, contrib.height());
        }
        return new Size(contentW, contentH);
    }

    private static float absAxisOffset(
        float startInset, float endInset, boolean isRtl, boolean flexStartRev,
        float containerDim, float finalDim,
        float borderStart, float borderEnd, float scrollGutter,
        float insetStart, float insetEnd, float mStart, float mEnd, int alignKind, Align insetAlignment, boolean hasAutoMargin
    ) {
        if (!hasAutoMargin && insetAlignment != Align.AUTO && FloatMath.isDefined(startInset) && FloatMath.isDefined(endInset)) {
            float start = startInset + borderStart + (isRtl ? scrollGutter : 0.0f) + mStart;
            float end = containerDim - borderEnd - (isRtl ? 0.0f : scrollGutter) - endInset - mEnd;
            return start + Alignment.selfAlignmentOffset(insetAlignment, end - start - finalDim, isRtl);
        }
        if (FloatMath.isDefined(startInset) || FloatMath.isDefined(endInset)) {
            if (isRtl && FloatMath.isDefined(endInset)) {
                return containerDim - borderEnd - finalDim - endInset - mEnd;
            }
            if (FloatMath.isDefined(startInset)) {
                return startInset + borderStart + (isRtl ? scrollGutter : 0.0f) + mStart;
            }
            return containerDim - borderEnd - (isRtl ? 0.0f : scrollGutter) - finalDim - endInset - mEnd;
        }
        if (alignKind == 0) {
            return flexStartRev ? (containerDim - insetEnd - finalDim - mEnd) : (insetStart + mStart);
        }
        if (alignKind == 2) {
            return flexStartRev ? (insetStart + mStart) : (containerDim - insetEnd - finalDim - mEnd);
        }
        if (alignKind == 1) {
            return (containerDim + insetStart - insetEnd - finalDim + mStart - mEnd) / 2.0f;
        }
        return insetStart + mStart;
    }

    private static float sumAxisGaps(float gap, int numItems) {
        return numItems <= 1 ? 0.0f : gap * (numItems - 1);
    }
}
