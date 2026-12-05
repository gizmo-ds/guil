package dev.aika.guil.internal;

import dev.aika.guil.*;
import it.unimi.dsi.fastutil.ints.IntArrayList;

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

        final float sizeW, sizeH;
        final float minW, minH;
        final float maxW, maxH;
        final Align alignSelf;

        final Overflow overflowX, overflowY;
        final float scrollbarWidth;
        final float flexShrink;
        final float flexGrow;

        float resolvedMinimumMainSize;
        final float insetTop, insetRight, insetBottom, insetLeft;
        float marginTop, marginRight, marginBottom, marginLeft;
        final boolean marginAutoTop, marginAutoRight, marginAutoBottom, marginAutoLeft;
        final float paddingTop, paddingRight, paddingBottom, paddingLeft;
        final float borderTop, borderRight, borderBottom, borderLeft;

        float flexBasis;
        float innerFlexBasis;
        float violation;
        boolean frozen;
        float contentFlexFraction;

        float hypoInnerW, hypoInnerH;
        float hypoOuterW, hypoOuterH;
        float targetW, targetH;
        float outerTargetW, outerTargetH;

        float baseline;
        float offsetMain;
        float offsetCross;

        FlexItem(
            NodeState node,
            int order,
            float sizeW, float sizeH,
            float minW, float minH,
            float maxW, float maxH,
            Align alignSelf,
            Overflow overflowX, Overflow overflowY,
            float scrollbarWidth,
            float flexGrow, float flexShrink,
            float insetTop, float insetRight, float insetBottom, float insetLeft,
            float marginTop, float marginRight, float marginBottom, float marginLeft,
            boolean marginAutoTop, boolean marginAutoRight, boolean marginAutoBottom, boolean marginAutoLeft,
            float paddingTop, float paddingRight, float paddingBottom, float paddingLeft,
            float borderTop, float borderRight, float borderBottom, float borderLeft
        ) {
            this.node = node;
            this.order = order;
            this.sizeW = sizeW;
            this.sizeH = sizeH;
            this.minW = minW;
            this.minH = minH;
            this.maxW = maxW;
            this.maxH = maxH;
            this.alignSelf = alignSelf;
            this.overflowX = overflowX;
            this.overflowY = overflowY;
            this.scrollbarWidth = scrollbarWidth;
            this.flexGrow = flexGrow;
            this.flexShrink = flexShrink;
            this.insetTop = insetTop;
            this.insetRight = insetRight;
            this.insetBottom = insetBottom;
            this.insetLeft = insetLeft;
            this.marginTop = marginTop;
            this.marginRight = marginRight;
            this.marginBottom = marginBottom;
            this.marginLeft = marginLeft;
            this.marginAutoTop = marginAutoTop;
            this.marginAutoRight = marginAutoRight;
            this.marginAutoBottom = marginAutoBottom;
            this.marginAutoLeft = marginAutoLeft;
            this.paddingTop = paddingTop;
            this.paddingRight = paddingRight;
            this.paddingBottom = paddingBottom;
            this.paddingLeft = paddingLeft;
            this.borderTop = borderTop;
            this.borderRight = borderRight;
            this.borderBottom = borderBottom;
            this.borderLeft = borderLeft;
        }

        boolean isScrollContainer() {
            return FloatMath.isScrollContainer(overflowX) || FloatMath.isScrollContainer(overflowY);
        }

        float sizeMain(boolean isRow) { return isRow ? sizeW : sizeH; }
        float sizeCross(boolean isRow) { return isRow ? sizeH : sizeW; }
        float minMain(boolean isRow) { return isRow ? minW : minH; }
        float minCross(boolean isRow) { return isRow ? minH : minW; }
        float maxMain(boolean isRow) { return isRow ? maxW : maxH; }
        float maxCross(boolean isRow) { return isRow ? maxH : maxW; }

        float marginMainSum(boolean isRow) { return isRow ? (marginLeft + marginRight) : (marginTop + marginBottom); }
        float marginCrossSum(boolean isRow) { return isRow ? (marginTop + marginBottom) : (marginLeft + marginRight); }
        float marginMainStart(FlexDirection dir) {
            return switch (dir) {
                case ROW -> marginLeft;
                case ROW_REVERSE -> marginRight;
                case COLUMN -> marginTop;
                case COLUMN_REVERSE -> marginBottom;
            };
        }
        float marginMainEnd(FlexDirection dir) {
            return switch (dir) {
                case ROW -> marginRight;
                case ROW_REVERSE -> marginLeft;
                case COLUMN -> marginBottom;
                case COLUMN_REVERSE -> marginTop;
            };
        }
        float marginCrossStart(boolean isRow) { return isRow ? marginTop : marginLeft; }

        boolean marginAutoMainStart(FlexDirection dir) {
            return switch (dir) {
                case ROW -> marginAutoLeft;
                case ROW_REVERSE -> marginAutoRight;
                case COLUMN -> marginAutoTop;
                case COLUMN_REVERSE -> marginAutoBottom;
            };
        }
        boolean marginAutoMainEnd(FlexDirection dir) {
            return switch (dir) {
                case ROW -> marginAutoRight;
                case ROW_REVERSE -> marginAutoLeft;
                case COLUMN -> marginAutoBottom;
                case COLUMN_REVERSE -> marginAutoTop;
            };
        }
        boolean marginAutoCrossStart(boolean isRow) { return isRow ? marginAutoTop : marginAutoLeft; }
        boolean marginAutoCrossEnd(boolean isRow) { return isRow ? marginAutoBottom : marginAutoRight; }

        float paddingBorderMainSum(boolean isRow) {
            return isRow ? (paddingLeft + paddingRight + borderLeft + borderRight)
                : (paddingTop + paddingBottom + borderTop + borderBottom);
        }
        float paddingBorderCrossSum(boolean isRow) {
            return isRow ? (paddingTop + paddingBottom + borderTop + borderBottom)
                : (paddingLeft + paddingRight + borderLeft + borderRight);
        }

        float insetMainStart(FlexDirection dir) {
            return switch (dir) {
                case ROW -> insetLeft;
                case ROW_REVERSE -> insetRight;
                case COLUMN -> insetTop;
                case COLUMN_REVERSE -> insetBottom;
            };
        }
        float insetMainEnd(FlexDirection dir) {
            return switch (dir) {
                case ROW -> insetRight;
                case ROW_REVERSE -> insetLeft;
                case COLUMN -> insetBottom;
                case COLUMN_REVERSE -> insetTop;
            };
        }
        float insetCrossStart(boolean isRow) { return isRow ? insetTop : insetLeft; }
        float insetCrossEnd(boolean isRow) { return isRow ? insetBottom : insetRight; }

        float hypoInnerMain(boolean isRow) { return isRow ? hypoInnerW : hypoInnerH; }
        float hypoInnerCross(boolean isRow) { return isRow ? hypoInnerH : hypoInnerW; }
        void setHypoInnerMain(boolean isRow, float v) { if (isRow) hypoInnerW = v; else hypoInnerH = v; }
        void setHypoInnerCross(boolean isRow, float v) { if (isRow) hypoInnerH = v; else hypoInnerW = v; }

        float hypoOuterMain(boolean isRow) { return isRow ? hypoOuterW : hypoOuterH; }
        float hypoOuterCross(boolean isRow) { return isRow ? hypoOuterH : hypoOuterW; }
        void setHypoOuterMain(boolean isRow, float v) { if (isRow) hypoOuterW = v; else hypoOuterH = v; }
        void setHypoOuterCross(boolean isRow, float v) { if (isRow) hypoOuterH = v; else hypoOuterW = v; }

        float targetMain(boolean isRow) { return isRow ? targetW : targetH; }
        void setTargetMain(boolean isRow, float v) { if (isRow) targetW = v; else targetH = v; }
        void setTargetCross(boolean isRow, float v) { if (isRow) targetH = v; else targetW = v; }

        float outerTargetMain(boolean isRow) { return isRow ? outerTargetW : outerTargetH; }
        float outerTargetCross(boolean isRow) { return isRow ? outerTargetH : outerTargetW; }
        void setOuterTargetMain(boolean isRow, float v) { if (isRow) outerTargetW = v; else outerTargetH = v; }
        void setOuterTargetCross(boolean isRow, float v) { if (isRow) outerTargetH = v; else outerTargetW = v; }
    }

    private static final class FlexLine {
        final int start;
        final int end;
        float crossSize;
        float offsetCross;

        FlexLine(int start, int end) {
            this.start = start;
            this.end = end;
        }
    }

    private static final class AlgoConstants {
        final FlexDirection dir;
        final Direction layoutDirection;
        final boolean isRow;
        final boolean isColumn;
        final boolean isReverse;
        final boolean isWrap;
        final boolean isWrapReverse;

        final float minW, minH;
        final float maxW, maxH;
        final float marginTop, marginRight, marginBottom, marginLeft;
        final float borderTop, borderRight, borderBottom, borderLeft;
        final float insetTop, insetRight, insetBottom, insetLeft;
        final float scrollGutterX, scrollGutterY;
        float gapX, gapY;
        final Align alignItems;
        final Justify alignContent;
        final Justify justifyContent;

        float nodeOuterW, nodeOuterH;
        float nodeInnerW, nodeInnerH;
        float containerW, containerH;
        float innerContainerW, innerContainerH;

        AlgoConstants(
            FlexDirection dir,
            Direction layoutDirection,
            boolean isWrap,
            boolean isWrapReverse,
            float minW, float minH,
            float maxW, float maxH,
            Edges margin,
            Edges border,
            float insetTop, float insetRight, float insetBottom, float insetLeft,
            float scrollGutterX, float scrollGutterY,
            float gapX, float gapY,
            Align alignItems,
            Justify alignContent,
            Justify justifyContent,
            float nodeOuterW, float nodeOuterH,
            float nodeInnerW, float nodeInnerH
        ) {
            this.dir = dir;
            this.layoutDirection = layoutDirection;
            this.isRow = dir == FlexDirection.ROW || dir == FlexDirection.ROW_REVERSE;
            this.isColumn = !this.isRow;
            this.isReverse = dir == FlexDirection.ROW_REVERSE || dir == FlexDirection.COLUMN_REVERSE;
            this.isWrap = isWrap;
            this.isWrapReverse = isWrapReverse;
            this.minW = minW;
            this.minH = minH;
            this.maxW = maxW;
            this.maxH = maxH;
            this.marginTop = margin.top();
            this.marginRight = margin.right();
            this.marginBottom = margin.bottom();
            this.marginLeft = margin.left();
            this.borderTop = border.top();
            this.borderRight = border.right();
            this.borderBottom = border.bottom();
            this.borderLeft = border.left();
            this.insetTop = insetTop;
            this.insetRight = insetRight;
            this.insetBottom = insetBottom;
            this.insetLeft = insetLeft;
            this.scrollGutterX = scrollGutterX;
            this.scrollGutterY = scrollGutterY;
            this.gapX = gapX;
            this.gapY = gapY;
            this.alignItems = alignItems;
            this.alignContent = alignContent;
            this.justifyContent = justifyContent;
            this.nodeOuterW = nodeOuterW;
            this.nodeOuterH = nodeOuterH;
            this.nodeInnerW = nodeInnerW;
            this.nodeInnerH = nodeInnerH;
        }

        float minMain() { return isRow ? minW : minH; }
        float minCross() { return isRow ? minH : minW; }
        float maxMain() { return isRow ? maxW : maxH; }
        float maxCross() { return isRow ? maxH : maxW; }
        float marginCrossSum() { return isRow ? (marginTop + marginBottom) : (marginLeft + marginRight); }
        float insetMainSum() { return isRow ? (insetLeft + insetRight) : (insetTop + insetBottom); }
        float insetCrossSum() { return isRow ? (insetTop + insetBottom) : (insetLeft + insetRight); }
        float scrollGutterMain() { return isRow ? scrollGutterX : scrollGutterY; }
        float scrollGutterCross() { return isRow ? scrollGutterY : scrollGutterX; }
        float gapMain() { return isRow ? gapX : gapY; }
        float gapCross() { return isRow ? gapY : gapX; }
        void setGapMain(float v) { if (isRow) gapX = v; else gapY = v; }

        float nodeOuterMain() { return isRow ? nodeOuterW : nodeOuterH; }
        float nodeInnerMain() { return isRow ? nodeInnerW : nodeInnerH; }
        float nodeInnerCross() { return isRow ? nodeInnerH : nodeInnerW; }
        void setNodeOuterMain(float v) { if (isRow) nodeOuterW = v; else nodeOuterH = v; }
        void setNodeInnerMain(float v) { if (isRow) nodeInnerW = v; else nodeInnerH = v; }

        float containerMain() { return isRow ? containerW : containerH; }
        void setContainerMain(float v) { if (isRow) containerW = v; else containerH = v; }
        void setContainerCross(float v) { if (isRow) containerH = v; else containerW = v; }

        float innerContainerMain() { return isRow ? innerContainerW : innerContainerH; }
        float innerContainerCross() { return isRow ? innerContainerH : innerContainerW; }
        void setInnerContainerMain(float v) { if (isRow) innerContainerW = v; else innerContainerH = v; }
        void setInnerContainerCross(float v) { if (isRow) innerContainerH = v; else innerContainerW = v; }

        float insetMainStart() {
            return switch (dir) {
                case ROW -> insetLeft;
                case ROW_REVERSE -> insetRight;
                case COLUMN -> insetTop;
                case COLUMN_REVERSE -> insetBottom;
            };
        }
        float insetMainEnd() {
            return switch (dir) {
                case ROW -> insetRight;
                case ROW_REVERSE -> insetLeft;
                case COLUMN -> insetBottom;
                case COLUMN_REVERSE -> insetTop;
            };
        }
        float insetCrossStart() { return isRow ? insetTop : insetLeft; }
        float insetCrossEnd() { return isRow ? insetBottom : insetRight; }

        float borderMainStart() {
            return switch (dir) {
                case ROW -> borderLeft;
                case ROW_REVERSE -> borderRight;
                case COLUMN -> borderTop;
                case COLUMN_REVERSE -> borderBottom;
            };
        }
        float borderMainEnd() {
            return switch (dir) {
                case ROW -> borderRight;
                case ROW_REVERSE -> borderLeft;
                case COLUMN -> borderBottom;
                case COLUMN_REVERSE -> borderTop;
            };
        }
        float borderCrossStart() { return isRow ? borderTop : borderLeft; }
        float borderCrossEnd() { return isRow ? borderBottom : borderRight; }
    }

    public static LayoutOutput compute(LayoutTransaction tx, NodeState node, LayoutInput inputs) {
        MutableStyle style = node.style;
        float parentW = inputs.parentWidth;
        float parentH = inputs.parentHeight;
        float aspectRatio = style.aspectRatio;

        Edges padding = FloatMath.resolveEdgesOrZero(
            style.paddingTop, style.paddingRight, style.paddingBottom, style.paddingLeft, parentW);
        Edges border = FloatMath.resolveEdgesOrZero(
            style.borderTop, style.borderRight, style.borderBottom, style.borderLeft, parentW);
        float pbW = padding.horizontalSum() + border.horizontalSum();
        float pbH = padding.verticalSum() + border.verticalSum();
        boolean contentBox = style.boxSizing == BoxSizing.CONTENT_BOX;
        float adjW = contentBox ? pbW : 0.0f;
        float adjH = contentBox ? pbH : 0.0f;

        float rawMinW = FloatMath.maybeResolve(style.minWidth, parentW);
        float rawMinH = FloatMath.maybeResolve(style.minHeight, parentH);
        float minW = FloatMath.maybeAdd(FloatMath.applyAspectRatioWidth(rawMinW, rawMinH, aspectRatio), adjW);
        float minH = FloatMath.maybeAdd(FloatMath.applyAspectRatioHeight(rawMinW, rawMinH, aspectRatio), adjH);

        float rawMaxW = FloatMath.maybeResolve(style.maxWidth, parentW);
        float rawMaxH = FloatMath.maybeResolve(style.maxHeight, parentH);
        float maxW = FloatMath.maybeAdd(FloatMath.applyAspectRatioWidth(rawMaxW, rawMaxH, aspectRatio), adjW);
        float maxH = FloatMath.maybeAdd(FloatMath.applyAspectRatioHeight(rawMaxW, rawMaxH, aspectRatio), adjH);

        float clampedStyleW = Float.NaN;
        float clampedStyleH = Float.NaN;
        if (inputs.sizingMode == LayoutInput.SizingMode.INHERENT_SIZE) {
            float rawW = FloatMath.maybeResolve(style.width, parentW);
            float rawH = FloatMath.maybeResolve(style.height, parentH);
            clampedStyleW = FloatMath.maybeClamp(
                FloatMath.maybeAdd(FloatMath.applyAspectRatioWidth(rawW, rawH, aspectRatio), adjW), minW, maxW);
            clampedStyleH = FloatMath.maybeClamp(
                FloatMath.maybeAdd(FloatMath.applyAspectRatioHeight(rawW, rawH, aspectRatio), adjH), minH, maxH);
        }

        float minMaxDefW = (FloatMath.isDefined(minW) && FloatMath.isDefined(maxW) && maxW <= minW) ? minW : Float.NaN;
        float minMaxDefH = (FloatMath.isDefined(minH) && FloatMath.isDefined(maxH) && maxH <= minH) ? minH : Float.NaN;

        float styledKnownW = FloatMath.or(inputs.knownWidth, FloatMath.maybeMax(FloatMath.or(minMaxDefW, clampedStyleW), pbW));
        float styledKnownH = FloatMath.or(inputs.knownHeight, FloatMath.maybeMax(FloatMath.or(minMaxDefH, clampedStyleH), pbH));

        if (inputs.runMode == LayoutInput.RunMode.COMPUTE_SIZE) {
            if (FloatMath.isDefined(styledKnownW) && FloatMath.isDefined(styledKnownH)) {
                return LayoutOutput.fromOuterSize(styledKnownW, styledKnownH);
            }
            if (inputs.axis == LayoutInput.RequestedAxis.HORIZONTAL && FloatMath.isDefined(styledKnownW)) {
                return LayoutOutput.fromOuterSize(styledKnownW, 0.0f);
            }
        }

        return computePreliminary(tx, node, inputs, styledKnownW, styledKnownH);
    }

    private static LayoutOutput computePreliminary(
        LayoutTransaction tx,
        NodeState node,
        LayoutInput inputs,
        float knownW,
        float knownH
    ) {
        MutableStyle style = node.style;
        Direction layoutDirection = inputs.resolvedDirection;

        AlgoConstants constants = computeConstants(style, layoutDirection, knownW, knownH, inputs.parentWidth, inputs.parentHeight);
        ArrayList<FlexItem> flexItems = generateAnonymousFlexItems(node, constants);

        AvailableSpace availW = FloatMath.isDefined(knownW)
            ? AvailableSpace.available(knownW - (constants.insetLeft + constants.insetRight))
            : FloatMath.maybeSub(FloatMath.maybeSub(inputs.availableWidth, constants.marginLeft + constants.marginRight), constants.insetLeft + constants.insetRight);
        AvailableSpace availH = FloatMath.isDefined(knownH)
            ? AvailableSpace.available(knownH - (constants.insetTop + constants.insetBottom))
            : FloatMath.maybeSub(FloatMath.maybeSub(inputs.availableHeight, constants.marginTop + constants.marginBottom), constants.insetTop + constants.insetBottom);

        determineFlexBaseSize(tx, constants, availW, availH, flexItems);
        ArrayList<FlexLine> flexLines = collectFlexLines(constants, availW, availH, flexItems);

        float knownInnerMain = constants.nodeInnerMain();
        if (FloatMath.isDefined(knownInnerMain)) {
            constants.setInnerContainerMain(knownInnerMain);
            constants.setContainerMain(knownInnerMain + constants.insetMainSum());
        } else {
            determineContainerMainSize(tx, availW, availH, flexItems, flexLines, constants);
            constants.setNodeInnerMain(constants.innerContainerMain());
            constants.setNodeOuterMain(constants.containerMain());

            float newGap = FloatMath.resolveOrZero(
                constants.isRow ? style.gapX : style.gapY,
                constants.innerContainerMain()
            );
            constants.setGapMain(newGap);
        }

        for (int i = 0; i < flexLines.size(); i++) {
            resolveFlexibleLengths(flexItems, flexLines.get(i), constants);
        }

        for (int i = 0; i < flexLines.size(); i++) {
            determineHypotheticalCrossSize(tx, flexItems, flexLines.get(i), constants, availW, availH);
        }

        calculateChildrenBaselines(tx, knownW, knownH, availW, availH, flexItems, flexLines, constants);
        calculateCrossSize(flexItems, flexLines, constants.isRow ? knownH : knownW, constants);
        handleAlignContentStretch(flexItems, flexLines, constants.isRow ? knownH : knownW, constants);
        determineUsedCrossSize(flexItems, flexLines, constants);
        distributeRemainingFreeSpace(flexItems, flexLines, constants);
        resolveCrossAxisAutoMargins(flexItems, flexLines, constants);

        float totalLineCrossSize = determineContainerCrossSize(flexLines, constants.isRow ? knownH : knownW, constants);

        if (inputs.runMode == LayoutInput.RunMode.COMPUTE_SIZE) {
            return LayoutOutput.fromOuterSize(constants.containerW, constants.containerH);
        }

        alignFlexLinesPerAlignContent(flexLines, constants, totalLineCrossSize);

        Size inflowContent = finalLayoutPass(tx, flexItems, flexLines, constants);
        Size absoluteContent = performAbsoluteLayout(tx, node, constants);

        for (int order = 0; order < node.children.size(); order++) {
            NodeState child = node.children.get(order);
            if (child.style.display == Display.NONE) {
                tx.stageUnrounded(child, new Layout(
                    order, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f,
                    Edges.ZERO, Edges.ZERO, Edges.ZERO
                ));
                LayoutEngine.performChildLayout(tx, child, LayoutInput.HIDDEN);
            }
        }

        float firstBaselineY = Float.NaN;
        if (!flexLines.isEmpty()) {
            FlexLine firstLine = flexLines.get(0);
            FlexItem chosen = null;
            for (int i = firstLine.start; i < firstLine.end; i++) {
                FlexItem item = flexItems.get(i);
                if (constants.isColumn || item.alignSelf == Align.BASELINE) {
                    chosen = item;
                    break;
                }
            }
            if (chosen == null && firstLine.start < firstLine.end) {
                chosen = flexItems.get(firstLine.start);
            }
            if (chosen != null) {
                float offsetVertical = constants.isRow ? chosen.offsetCross : chosen.offsetMain;
                firstBaselineY = offsetVertical + chosen.baseline;
            }
        }

        return new LayoutOutput(
            constants.containerW,
            constants.containerH,
            FloatMath.f32Max(inflowContent.width(), absoluteContent.width()),
            FloatMath.f32Max(inflowContent.height(), absoluteContent.height()),
            Float.NaN,
            firstBaselineY,
            CollapsibleMarginSet.ZERO,
            CollapsibleMarginSet.ZERO,
            false
        );
    }

    private static AlgoConstants computeConstants(
        MutableStyle style,
        Direction layoutDirection,
        float knownW,
        float knownH,
        float parentW,
        float parentH
    ) {
        FlexDirection dir = style.flexDirection;
        boolean isWrap = style.flexWrap == FlexWrap.WRAP || style.flexWrap == FlexWrap.WRAP_REVERSE;
        boolean isWrapReverse = style.flexWrap == FlexWrap.WRAP_REVERSE;
        float aspectRatio = style.aspectRatio;

        Edges margin = FloatMath.resolveEdgesOrZero(style.marginTop, style.marginRight, style.marginBottom, style.marginLeft, parentW);
        Edges padding = FloatMath.resolveEdgesOrZero(style.paddingTop, style.paddingRight, style.paddingBottom, style.paddingLeft, parentW);
        Edges border = FloatMath.resolveEdgesOrZero(style.borderTop, style.borderRight, style.borderBottom, style.borderLeft, parentW);

        float pbW = padding.horizontalSum() + border.horizontalSum();
        float pbH = padding.verticalSum() + border.verticalSum();
        boolean contentBox = style.boxSizing == BoxSizing.CONTENT_BOX;
        float adjW = contentBox ? pbW : 0.0f;
        float adjH = contentBox ? pbH : 0.0f;

        float rawMinW = FloatMath.maybeResolve(style.minWidth, parentW);
        float rawMinH = FloatMath.maybeResolve(style.minHeight, parentH);
        float minW = FloatMath.maybeAdd(FloatMath.applyAspectRatioWidth(rawMinW, rawMinH, aspectRatio), adjW);
        float minH = FloatMath.maybeAdd(FloatMath.applyAspectRatioHeight(rawMinW, rawMinH, aspectRatio), adjH);

        float rawMaxW = FloatMath.maybeResolve(style.maxWidth, parentW);
        float rawMaxH = FloatMath.maybeResolve(style.maxHeight, parentH);
        float maxW = FloatMath.maybeAdd(FloatMath.applyAspectRatioWidth(rawMaxW, rawMaxH, aspectRatio), adjW);
        float maxH = FloatMath.maybeAdd(FloatMath.applyAspectRatioHeight(rawMaxW, rawMaxH, aspectRatio), adjH);

        float scrollGutterX = style.overflowY == Overflow.SCROLL ? style.scrollbarWidth : 0.0f;
        float scrollGutterY = style.overflowX == Overflow.SCROLL ? style.scrollbarWidth : 0.0f;

        float insetTop = padding.top() + border.top();
        float insetBottom = padding.bottom() + border.bottom() + scrollGutterY;
        float insetLeft = padding.left() + border.left() + (layoutDirection == Direction.RTL ? scrollGutterX : 0.0f);
        float insetRight = padding.right() + border.right() + (layoutDirection == Direction.LTR ? scrollGutterX : 0.0f);

        float nodeInnerW = FloatMath.maybeSub(knownW, insetLeft + insetRight);
        float nodeInnerH = FloatMath.maybeSub(knownH, insetTop + insetBottom);

        float gapX = FloatMath.resolveOrZero(style.gapX, FloatMath.unwrapOr(nodeInnerW, 0.0f));
        float gapY = FloatMath.resolveOrZero(style.gapY, FloatMath.unwrapOr(nodeInnerH, 0.0f));

        Align alignItems = style.alignItems == Align.AUTO ? Align.STRETCH : style.alignItems;
        Justify alignContent = style.alignContent == Justify.AUTO ? Justify.STRETCH : style.alignContent;
        Justify justifyContent = style.justifyContent;

        return new AlgoConstants(
            dir, layoutDirection, isWrap, isWrapReverse,
            minW, minH, maxW, maxH,
            margin, border,
            insetTop, insetRight, insetBottom, insetLeft,
            scrollGutterX, scrollGutterY,
            gapX, gapY,
            alignItems, alignContent, justifyContent,
            knownW, knownH, nodeInnerW, nodeInnerH
        );
    }

    private static ArrayList<FlexItem> generateAnonymousFlexItems(NodeState node, AlgoConstants constants) {
        int count = node.children.size();
        ArrayList<FlexItem> items = new ArrayList<>(count);
        float innerW = constants.nodeInnerW;
        float innerH = constants.nodeInnerH;

        for (int index = 0; index < count; index++) {
            NodeState child = node.children.get(index);
            MutableStyle cs = child.style;
            if (cs.position == Position.ABSOLUTE || cs.display == Display.NONE) {
                continue;
            }
            float ar = cs.aspectRatio;
            Edges pad = FloatMath.resolveEdgesOrZero(cs.paddingTop, cs.paddingRight, cs.paddingBottom, cs.paddingLeft, innerW);
            Edges brd = FloatMath.resolveEdgesOrZero(cs.borderTop, cs.borderRight, cs.borderBottom, cs.borderLeft, innerW);
            float pbW = pad.horizontalSum() + brd.horizontalSum();
            float pbH = pad.verticalSum() + brd.verticalSum();
            boolean contentBox = cs.boxSizing == BoxSizing.CONTENT_BOX;
            float adjW = contentBox ? pbW : 0.0f;
            float adjH = contentBox ? pbH : 0.0f;

            float rw = FloatMath.maybeResolve(cs.width, innerW);
            float rh = FloatMath.maybeResolve(cs.height, innerH);
            float sizeW = FloatMath.maybeAdd(FloatMath.applyAspectRatioWidth(rw, rh, ar), adjW);
            float sizeH = FloatMath.maybeAdd(FloatMath.applyAspectRatioHeight(rw, rh, ar), adjH);

            float rminW = FloatMath.maybeResolve(cs.minWidth, innerW);
            float rminH = FloatMath.maybeResolve(cs.minHeight, innerH);
            float minW = FloatMath.maybeAdd(FloatMath.applyAspectRatioWidth(rminW, rminH, ar), adjW);
            float minH = FloatMath.maybeAdd(FloatMath.applyAspectRatioHeight(rminW, rminH, ar), adjH);

            float rmaxW = FloatMath.maybeResolve(cs.maxWidth, innerW);
            float rmaxH = FloatMath.maybeResolve(cs.maxHeight, innerH);
            float maxW = FloatMath.maybeAdd(FloatMath.applyAspectRatioWidth(rmaxW, rmaxH, ar), adjW);
            float maxH = FloatMath.maybeAdd(FloatMath.applyAspectRatioHeight(rmaxW, rmaxH, ar), adjH);

            float insetT = FloatMath.maybeResolve(cs.insetTop, innerH);
            float insetR = FloatMath.maybeResolve(cs.insetRight, innerW);
            float insetB = FloatMath.maybeResolve(cs.insetBottom, innerH);
            float insetL = FloatMath.maybeResolve(cs.insetLeft, innerW);

            Edges mar = FloatMath.resolveEdgesOrZero(cs.marginTop, cs.marginRight, cs.marginBottom, cs.marginLeft, innerW);
            Align alignSelf = cs.alignSelf == Align.AUTO ? constants.alignItems : cs.alignSelf;

            items.add(new FlexItem(
                child, index,
                sizeW, sizeH, minW, minH, maxW, maxH,
                alignSelf,
                cs.overflowX, cs.overflowY, cs.scrollbarWidth,
                cs.flexGrow, cs.flexShrink,
                insetT, insetR, insetB, insetL,
                mar.top(), mar.right(), mar.bottom(), mar.left(),
                cs.marginTop.isAuto(), cs.marginRight.isAuto(), cs.marginBottom.isAuto(), cs.marginLeft.isAuto(),
                pad.top(), pad.right(), pad.bottom(), pad.left(),
                brd.top(), brd.right(), brd.bottom(), brd.left()
            ));
        }
        return items;
    }

    private static void determineFlexBaseSize(
        LayoutTransaction tx,
        AlgoConstants constants,
        AvailableSpace availW,
        AvailableSpace availH,
        ArrayList<FlexItem> items
    ) {
        boolean isRow = constants.isRow;
        float crossAxisParentSize = constants.nodeInnerCross();
        float childParentW = isRow ? Float.NaN : crossAxisParentSize;
        float childParentH = isRow ? crossAxisParentSize : Float.NaN;
        float containerCrossMarginSum = constants.marginCrossSum();
        float containerInnerMain = constants.nodeInnerMain();
        AvailableSpace containerAvailMain = isRow ? availW : availH;
        AvailableSpace containerAvailCross = isRow ? availH : availW;

        for (int i = 0; i < items.size(); i++) {
            FlexItem child = items.get(i);
            MutableStyle cs = child.node.style;

            float childMinCross = FloatMath.maybeAdd(child.minCross(isRow), containerCrossMarginSum);
            float childMaxCross = FloatMath.maybeAdd(child.maxCross(isRow), containerCrossMarginSum);

            AvailableSpace crossAxisAvail;
            if (containerAvailCross instanceof AvailableSpace.Definite d) {
                crossAxisAvail = AvailableSpace.available(
                    FloatMath.maybeClamp(FloatMath.unwrapOr(crossAxisParentSize, d.value()), childMinCross, childMaxCross));
            } else if (containerAvailCross == AvailableSpace.Intrinsic.MIN_CONTENT) {
                crossAxisAvail = FloatMath.isDefined(childMinCross)
                    ? AvailableSpace.available(childMinCross)
                    : AvailableSpace.minContent();
            } else {
                crossAxisAvail = FloatMath.isDefined(childMaxCross)
                    ? AvailableSpace.available(childMaxCross)
                    : AvailableSpace.maxContent();
            }

            float knownChildW = isRow ? Float.NaN : child.sizeW;
            float knownChildH = isRow ? child.sizeH : Float.NaN;
            if (child.alignSelf == Align.STRETCH
                && !child.marginAutoCrossStart(isRow)
                && !child.marginAutoCrossEnd(isRow)
                && Float.isNaN(isRow ? knownChildH : knownChildW)) {
                float stretched = FloatMath.maybeSub(FloatMath.intoOption(crossAxisAvail), child.marginCrossSum(isRow));
                if (isRow) knownChildH = stretched; else knownChildW = stretched;
            }

            float boxSizingAdj = cs.boxSizing == BoxSizing.CONTENT_BOX ? child.paddingBorderMainSum(isRow) : 0.0f;
            float resolvedFlexBasis = FloatMath.maybeAdd(FloatMath.maybeResolve(cs.flexBasis, containerInnerMain), boxSizingAdj);

            float mainSize = child.sizeMain(isRow);
            float basis = FloatMath.or(resolvedFlexBasis, mainSize);
            if (Float.isNaN(basis)) {
                AvailableSpace mainAvail = containerAvailMain == AvailableSpace.Intrinsic.MIN_CONTENT
                    ? AvailableSpace.minContent()
                    : AvailableSpace.maxContent();
                LayoutOutput out = LayoutEngine.performChildLayout(tx, child.node, new LayoutInput(
                    LayoutInput.RunMode.COMPUTE_SIZE,
                    LayoutInput.SizingMode.CONTENT_SIZE,
                    isRow ? LayoutInput.RequestedAxis.HORIZONTAL : LayoutInput.RequestedAxis.VERTICAL,
                    knownChildW,
                    knownChildH,
                    childParentW,
                    childParentH,
                    isRow ? mainAvail : crossAxisAvail,
                    isRow ? crossAxisAvail : mainAvail,
                    false,
                    false,
                    child.node.style.direction == Direction.INHERIT ? constants.layoutDirection : child.node.style.direction
                ));
                basis = isRow ? out.width : out.height;
            }

            float pbMain = child.paddingBorderMainSum(isRow);
            child.flexBasis = FloatMath.f32Max(basis, pbMain);
            child.innerFlexBasis = child.flexBasis - pbMain;

            Overflow mainOverflow = isRow ? child.overflowX : child.overflowY;
            float autoMin = FloatMath.automaticMinSize(mainOverflow);
            float styleMinMain = FloatMath.or(child.minMain(isRow), autoMin);

            if (FloatMath.isDefined(styleMinMain)) {
                child.resolvedMinimumMainSize = styleMinMain;
            } else {
                LayoutOutput minOut = LayoutEngine.performChildLayout(tx, child.node, new LayoutInput(
                    LayoutInput.RunMode.COMPUTE_SIZE,
                    LayoutInput.SizingMode.CONTENT_SIZE,
                    isRow ? LayoutInput.RequestedAxis.HORIZONTAL : LayoutInput.RequestedAxis.VERTICAL,
                    knownChildW,
                    knownChildH,
                    childParentW,
                    childParentH,
                    isRow ? AvailableSpace.minContent() : crossAxisAvail,
                    isRow ? crossAxisAvail : AvailableSpace.minContent(),
                    false,
                    false,
                    child.node.style.direction == Direction.INHERIT ? constants.layoutDirection : child.node.style.direction
                ));
                float minContentMain = isRow ? minOut.width : minOut.height;
                float clampedMinContent = FloatMath.maybeMin(FloatMath.maybeMin(minContentMain, child.sizeMain(isRow)), child.maxMain(isRow));
                child.resolvedMinimumMainSize = FloatMath.f32Max(clampedMinContent, pbMain);
            }

            float hypoInnerMinMain = FloatMath.f32Max(child.resolvedMinimumMainSize, pbMain);
            float hypoInnerMain = FloatMath.maybeClamp(child.flexBasis, hypoInnerMinMain, child.maxMain(isRow));
            float hypoOuterMain = hypoInnerMain + child.marginMainSum(isRow);
            child.setHypoInnerMain(isRow, hypoInnerMain);
            child.setHypoOuterMain(isRow, hypoOuterMain);
        }
    }

    private static ArrayList<FlexLine> collectFlexLines(
        AlgoConstants constants,
        AvailableSpace availW,
        AvailableSpace availH,
        ArrayList<FlexItem> items
    ) {
        ArrayList<FlexLine> lines = new ArrayList<>();
        if (!constants.isWrap) {
            lines.add(new FlexLine(0, items.size()));
            return lines;
        }

        boolean isRow = constants.isRow;
        AvailableSpace rawMainAvail = isRow ? availW : availH;
        float maxMain = constants.maxMain();
        float minMain = constants.minMain();
        AvailableSpace mainAvail;
        if (FloatMath.isDefined(maxMain)) {
            float opt = FloatMath.unwrapOr(FloatMath.intoOption(rawMainAvail), maxMain);
            mainAvail = AvailableSpace.available(FloatMath.maybeMax(opt, minMain));
        } else {
            mainAvail = rawMainAvail;
        }

        if (mainAvail == AvailableSpace.Intrinsic.MAX_CONTENT) {
            lines.add(new FlexLine(0, items.size()));
        } else if (mainAvail == AvailableSpace.Intrinsic.MIN_CONTENT) {
            for (int i = 0; i < items.size(); i++) {
                lines.add(new FlexLine(i, i + 1));
            }
        } else if (mainAvail instanceof AvailableSpace.Definite d) {
            float limit = d.value();
            float gap = constants.gapMain();
            int start = 0;
            while (start < items.size()) {
                float lineLen = 0.0f;
                int end = items.size();
                for (int i = start; i < items.size(); i++) {
                    float gapContrib = (i == start) ? 0.0f : gap;
                    lineLen += items.get(i).hypoOuterMain(isRow) + gapContrib;
                    if (lineLen > limit && i != start) {
                        end = i;
                        break;
                    }
                }
                lines.add(new FlexLine(start, end));
                start = end;
            }
        }
        return lines;
    }

    private static void determineContainerMainSize(
        LayoutTransaction tx,
        AvailableSpace availW,
        AvailableSpace availH,
        ArrayList<FlexItem> items,
        ArrayList<FlexLine> lines,
        AlgoConstants constants
    ) {
        boolean isRow = constants.isRow;
        float mainInset = constants.insetMainSum();
        AvailableSpace availMain = isRow ? availW : availH;
        AvailableSpace availCross = isRow ? availH : availW;

        float outerMainSize = constants.nodeOuterMain();
        if (Float.isNaN(outerMainSize)) {
            if (availMain instanceof AvailableSpace.Definite d) {
                float longest = 0.0f;
                for (int l = 0; l < lines.size(); l++) {
                    FlexLine line = lines.get(l);
                    float lineGap = sumAxisGaps(constants.gapMain(), line.end - line.start);
                    float sum = 0.0f;
                    for (int i = line.start; i < line.end; i++) {
                        FlexItem child = items.get(i);
                        float pb = child.paddingBorderMainSum(isRow);
                        sum += FloatMath.f32Max(
                            FloatMath.maybeMax(child.flexBasis, child.minMain(isRow)) + child.marginMainSum(isRow),
                            pb
                        );
                    }
                    longest = FloatMath.f32Max(longest, sum + lineGap);
                }
                float size = longest + mainInset;
                outerMainSize = lines.size() > 1 ? FloatMath.f32Max(size, d.value()) : size;
            } else if (availMain == AvailableSpace.Intrinsic.MIN_CONTENT && constants.isWrap) {
                float longest = 0.0f;
                for (int l = 0; l < lines.size(); l++) {
                    FlexLine line = lines.get(l);
                    float lineGap = sumAxisGaps(constants.gapMain(), line.end - line.start);
                    float sum = 0.0f;
                    for (int i = line.start; i < line.end; i++) {
                        FlexItem child = items.get(i);
                        float pb = child.paddingBorderMainSum(isRow);
                        sum += FloatMath.f32Max(
                            FloatMath.maybeMax(child.flexBasis, child.minMain(isRow)) + child.marginMainSum(isRow),
                            pb
                        );
                    }
                    longest = FloatMath.f32Max(longest, sum + lineGap);
                }
                outerMainSize = longest + mainInset;
            } else {
                float mainSize = 0.0f;
                for (int l = 0; l < lines.size(); l++) {
                    FlexLine line = lines.get(l);
                    for (int i = line.start; i < line.end; i++) {
                        FlexItem item = items.get(i);
                        float styleMin = item.minMain(isRow);
                        float stylePref = item.sizeMain(isRow);
                        float styleMax = item.maxMain(isRow);

                        float clampingBasis = FloatMath.f32Max(item.flexBasis, Float.isNaN(stylePref) ? item.flexBasis : stylePref);
                        float flexBasisMin = item.flexShrink == 0.0f ? clampingBasis : Float.NaN;
                        float flexBasisMax = item.flexGrow == 0.0f ? clampingBasis : Float.NaN;

                        float minMainSize = FloatMath.f32Max(
                            FloatMath.unwrapOr(FloatMath.or(FloatMath.maybeMax(styleMin, flexBasisMin), flexBasisMin), item.resolvedMinimumMainSize),
                            item.resolvedMinimumMainSize
                        );
                        float maxMainSize = FloatMath.unwrapOr(
                            FloatMath.or(FloatMath.maybeMin(styleMax, flexBasisMax), flexBasisMax),
                            Float.POSITIVE_INFINITY
                        );

                        float contentContribution;
                        if (FloatMath.isDefined(stylePref) && (maxMainSize <= minMainSize || maxMainSize <= stylePref)) {
                            contentContribution = FloatMath.f32Max(FloatMath.f32Min(stylePref, maxMainSize), minMainSize) + item.marginMainSum(isRow);
                        } else if (maxMainSize <= minMainSize) {
                            contentContribution = minMainSize + item.marginMainSum(isRow);
                        } else if (item.isScrollContainer()) {
                            contentContribution = item.flexBasis + item.marginMainSum(isRow);
                        } else {
                            float crossParent = constants.nodeInnerCross();
                            float crossMarginSum = constants.marginCrossSum();
                            float childMinCross = FloatMath.maybeAdd(item.minCross(isRow), crossMarginSum);
                            float childMaxCross = FloatMath.maybeAdd(item.maxCross(isRow), crossMarginSum);
                            AvailableSpace crossAvail = availCross;
                            if (crossAvail instanceof AvailableSpace.Definite d) {
                                crossAvail = AvailableSpace.available(FloatMath.unwrapOr(crossParent, d.value()));
                            }
                            crossAvail = FloatMath.maybeClamp(crossAvail, childMinCross, childMaxCross);

                            float knownChildW = isRow ? Float.NaN : item.sizeW;
                            float knownChildH = isRow ? item.sizeH : Float.NaN;
                            if (item.alignSelf == Align.STRETCH && Float.isNaN(isRow ? knownChildH : knownChildW)) {
                                float stretched = FloatMath.maybeSub(FloatMath.intoOption(crossAvail), item.marginCrossSum(isRow));
                                if (isRow) knownChildH = stretched; else knownChildW = stretched;
                            }

                            LayoutOutput out = LayoutEngine.performChildLayout(tx, item.node, new LayoutInput(
                                LayoutInput.RunMode.COMPUTE_SIZE,
                                LayoutInput.SizingMode.INHERENT_SIZE,
                                isRow ? LayoutInput.RequestedAxis.HORIZONTAL : LayoutInput.RequestedAxis.VERTICAL,
                                knownChildW,
                                knownChildH,
                                constants.nodeInnerW,
                                constants.nodeInnerH,
                                isRow ? availMain : crossAvail,
                                isRow ? crossAvail : availMain,
                                false,
                                false,
                                item.node.style.direction == Direction.INHERIT ? constants.layoutDirection : item.node.style.direction
                            ));
                            float contentMain = (isRow ? out.width : out.height) + item.marginMainSum(isRow);
                            if (isRow) {
                                contentContribution = FloatMath.f32Max(FloatMath.maybeClamp(contentMain, styleMin, styleMax), mainInset);
                            } else {
                                contentContribution = FloatMath.f32Max(
                                    FloatMath.maybeClamp(FloatMath.f32Max(contentMain, item.flexBasis), styleMin, styleMax),
                                    mainInset
                                );
                            }
                        }

                        float diff = contentContribution - item.flexBasis;
                        if (diff > 0.0f) {
                            item.contentFlexFraction = diff / FloatMath.f32Max(1.0f, item.flexGrow);
                        } else if (diff < 0.0f) {
                            float scaledShrink = FloatMath.f32Max(1.0f, item.flexShrink * item.innerFlexBasis);
                            item.contentFlexFraction = diff / scaledShrink;
                        } else {
                            item.contentFlexFraction = 0.0f;
                        }
                    }

                    float itemMainSum = 0.0f;
                    for (int i = line.start; i < line.end; i++) {
                        FlexItem item = items.get(i);
                        float frac = item.contentFlexFraction;
                        float flexContrib;
                        if (frac > 0.0f) {
                            flexContrib = FloatMath.f32Max(1.0f, item.flexGrow) * frac;
                        } else if (frac < 0.0f) {
                            flexContrib = FloatMath.f32Max(1.0f, item.flexShrink) * item.innerFlexBasis * frac;
                        } else {
                            flexContrib = 0.0f;
                        }
                        float size = item.flexBasis + flexContrib;
                        item.setOuterTargetMain(isRow, size);
                        item.setTargetMain(isRow, size);
                        itemMainSum += size;
                    }
                    float gapSum = sumAxisGaps(constants.gapMain(), line.end - line.start);
                    mainSize = FloatMath.f32Max(mainSize, itemMainSum + gapSum);
                }
                outerMainSize = mainSize + mainInset;
            }
        }

        outerMainSize = FloatMath.f32Max(
            FloatMath.maybeClamp(outerMainSize, constants.minMain(), constants.maxMain()),
            mainInset - constants.scrollGutterMain()
        );
        float innerMainSize = FloatMath.f32Max(outerMainSize - mainInset, 0.0f);
        constants.setContainerMain(outerMainSize);
        constants.setInnerContainerMain(innerMainSize);
        constants.setNodeInnerMain(innerMainSize);
    }

    private static void resolveFlexibleLengths(ArrayList<FlexItem> items, FlexLine line, AlgoConstants constants) {
        boolean isRow = constants.isRow;
        float totalGap = sumAxisGaps(constants.gapMain(), line.end - line.start);
        float totalHypoOuterMain = 0.0f;
        for (int i = line.start; i < line.end; i++) {
            totalHypoOuterMain += items.get(i).hypoOuterMain(isRow);
        }
        float usedFlexFactor = totalGap + totalHypoOuterMain;
        float innerMain = FloatMath.unwrapOr(constants.nodeInnerMain(), 0.0f);
        boolean growing = usedFlexFactor < innerMain;
        boolean shrinking = usedFlexFactor > innerMain;
        boolean exactlySized = !growing && !shrinking;

        for (int i = line.start; i < line.end; i++) {
            FlexItem child = items.get(i);
            float innerTarget = child.hypoInnerMain(isRow);
            child.setTargetMain(isRow, innerTarget);
            if (exactlySized
                || (child.flexGrow == 0.0f && child.flexShrink == 0.0f)
                || (growing && child.flexBasis > innerTarget)
                || (shrinking && child.flexBasis < innerTarget)) {
                child.frozen = true;
                child.setOuterTargetMain(isRow, innerTarget + child.marginMainSum(isRow));
            }
        }

        if (exactlySized) {
            return;
        }

        float initialUsed = totalGap;
        for (int i = line.start; i < line.end; i++) {
            FlexItem child = items.get(i);
            initialUsed += child.frozen ? child.outerTargetMain(isRow) : (child.flexBasis + child.marginMainSum(isRow));
        }
        float initialFreeSpace = FloatMath.unwrapOr(FloatMath.maybeSub(constants.nodeInnerMain(), initialUsed), 0.0f);

        IntArrayList unfrozen = new IntArrayList(line.end - line.start);
        while (true) {
            unfrozen.clear();
            float usedSpace = totalGap;
            float sumGrow = 0.0f;
            float sumShrink = 0.0f;
            for (int i = line.start; i < line.end; i++) {
                FlexItem child = items.get(i);
                if (child.frozen) {
                    usedSpace += child.outerTargetMain(isRow);
                } else {
                    usedSpace += child.flexBasis + child.marginMainSum(isRow);
                    unfrozen.add(i);
                    sumGrow += child.flexGrow;
                    sumShrink += child.flexShrink;
                }
            }
            if (unfrozen.isEmpty()) {
                break;
            }

            float remaining = FloatMath.maybeSub(constants.nodeInnerMain(), usedSpace);
            float freeSpace;
            if (growing && sumGrow < 1.0f) {
                freeSpace = FloatMath.maybeMin(initialFreeSpace * sumGrow - totalGap, remaining);
            } else if (shrinking && sumShrink < 1.0f) {
                freeSpace = FloatMath.maybeMax(initialFreeSpace * sumShrink - totalGap, remaining);
            } else {
                freeSpace = FloatMath.unwrapOr(remaining, usedFlexFactor - usedSpace);
            }

            if (Float.isFinite(freeSpace) && freeSpace != 0.0f) {
                if (growing && sumGrow > 0.0f) {
                    for (int k = 0; k < unfrozen.size(); k++) {
                        FlexItem child = items.get(unfrozen.getInt(k));
                        child.setTargetMain(isRow, child.flexBasis + freeSpace * (child.flexGrow / sumGrow));
                    }
                } else if (shrinking && sumShrink > 0.0f) {
                    float sumScaledShrink = 0.0f;
                    for (int k = 0; k < unfrozen.size(); k++) {
                        FlexItem child = items.get(unfrozen.getInt(k));
                        sumScaledShrink += child.innerFlexBasis * child.flexShrink;
                    }
                    if (sumScaledShrink > 0.0f) {
                        for (int k = 0; k < unfrozen.size(); k++) {
                            FlexItem child = items.get(unfrozen.getInt(k));
                            float scaled = child.innerFlexBasis * child.flexShrink;
                            child.setTargetMain(isRow, child.flexBasis + freeSpace * (scaled / sumScaledShrink));
                        }
                    }
                }
            }

            float totalViolation = 0.0f;
            for (int k = 0; k < unfrozen.size(); k++) {
                FlexItem child = items.get(unfrozen.getInt(k));
                float rawTarget = child.targetMain(isRow);
                float clamped = FloatMath.f32Max(
                    FloatMath.maybeClamp(rawTarget, child.resolvedMinimumMainSize, child.maxMain(isRow)),
                    0.0f
                );
                child.violation = clamped - rawTarget;
                child.setTargetMain(isRow, clamped);
                child.setOuterTargetMain(isRow, clamped + child.marginMainSum(isRow));
                totalViolation += child.violation;
            }

            for (int k = 0; k < unfrozen.size(); k++) {
                FlexItem child = items.get(unfrozen.getInt(k));
                if (totalViolation > 0.0f) {
                    child.frozen = child.violation > 0.0f;
                } else if (totalViolation < 0.0f) {
                    child.frozen = child.violation < 0.0f;
                } else {
                    child.frozen = true;
                }
            }
        }
    }

    private static void determineHypotheticalCrossSize(
        LayoutTransaction tx,
        ArrayList<FlexItem> items,
        FlexLine line,
        AlgoConstants constants,
        AvailableSpace availW,
        AvailableSpace availH
    ) {
        boolean isRow = constants.isRow;
        AvailableSpace containerAvailCross = isRow ? availH : availW;
        AvailableSpace childKnownMain = AvailableSpace.available(constants.containerMain());

        for (int i = line.start; i < line.end; i++) {
            FlexItem child = items.get(i);
            float pbCross = child.paddingBorderCrossSum(isRow);
            float minCross = child.minCross(isRow);
            float maxCross = child.maxCross(isRow);

            float childCross = FloatMath.maybeMax(FloatMath.maybeClamp(child.sizeCross(isRow), minCross, maxCross), pbCross);
            float childInnerCross;
            if (FloatMath.isDefined(childCross)) {
                childInnerCross = childCross;
            } else {
                AvailableSpace childAvailCross = FloatMath.maybeMax(FloatMath.maybeClamp(containerAvailCross, minCross, maxCross), pbCross);
                LayoutOutput out = LayoutEngine.performChildLayout(tx, child.node, new LayoutInput(
                    LayoutInput.RunMode.COMPUTE_SIZE,
                    LayoutInput.SizingMode.CONTENT_SIZE,
                    isRow ? LayoutInput.RequestedAxis.VERTICAL : LayoutInput.RequestedAxis.HORIZONTAL,
                    isRow ? child.targetW : childCross,
                    isRow ? childCross : child.targetH,
                    constants.nodeInnerW,
                    constants.nodeInnerH,
                    isRow ? childKnownMain : childAvailCross,
                    isRow ? childAvailCross : childKnownMain,
                    false,
                    false,
                    child.node.style.direction == Direction.INHERIT ? constants.layoutDirection : child.node.style.direction
                ));
                float measured = isRow ? out.height : out.width;
                childInnerCross = FloatMath.f32Max(FloatMath.maybeClamp(measured, minCross, maxCross), pbCross);
            }
            child.setHypoInnerCross(isRow, childInnerCross);
            child.setHypoOuterCross(isRow, childInnerCross + child.marginCrossSum(isRow));
        }
    }

    private static void calculateChildrenBaselines(
        LayoutTransaction tx,
        float nodeW,
        float nodeH,
        AvailableSpace availW,
        AvailableSpace availH,
        ArrayList<FlexItem> items,
        ArrayList<FlexLine> lines,
        AlgoConstants constants
    ) {
        if (!constants.isRow) {
            return;
        }
        for (int l = 0; l < lines.size(); l++) {
            FlexLine line = lines.get(l);
            int baselineCount = 0;
            for (int i = line.start; i < line.end; i++) {
                if (items.get(i).alignSelf == Align.BASELINE) {
                    baselineCount++;
                }
            }
            if (baselineCount <= 1) {
                continue;
            }
            for (int i = line.start; i < line.end; i++) {
                FlexItem child = items.get(i);
                if (child.alignSelf != Align.BASELINE) {
                    continue;
                }
                LayoutOutput out = LayoutEngine.performChildLayout(tx, child.node, new LayoutInput(
                    LayoutInput.RunMode.PERFORM_LAYOUT,
                    LayoutInput.SizingMode.CONTENT_SIZE,
                    LayoutInput.RequestedAxis.BOTH,
                    child.targetW,
                    child.hypoInnerH,
                    constants.nodeInnerW,
                    constants.nodeInnerH,
                    AvailableSpace.available(constants.containerW),
                    FloatMath.maybeSet(availH, nodeH),
                    false,
                    false,
                    child.node.style.direction == Direction.INHERIT ? constants.layoutDirection : child.node.style.direction
                ));
                float baseline = FloatMath.unwrapOr(out.firstBaselineY, out.height);
                child.baseline = baseline + child.marginTop;
            }
        }
    }

    private static void calculateCrossSize(
        ArrayList<FlexItem> items,
        ArrayList<FlexLine> lines,
        float nodeCrossSize,
        AlgoConstants constants
    ) {
        boolean isRow = constants.isRow;
        if (!constants.isWrap && FloatMath.isDefined(nodeCrossSize)) {
            float pbCross = constants.insetCrossSum();
            float clamped = FloatMath.maybeClamp(nodeCrossSize, constants.minCross(), constants.maxCross());
            lines.get(0).crossSize = FloatMath.f32Max(clamped - pbCross, 0.0f);
        } else {
            for (int l = 0; l < lines.size(); l++) {
                FlexLine line = lines.get(l);
                float maxBaseline = 0.0f;
                for (int i = line.start; i < line.end; i++) {
                    maxBaseline = Math.max(maxBaseline, items.get(i).baseline);
                }
                float lineCross = 0.0f;
                for (int i = line.start; i < line.end; i++) {
                    FlexItem child = items.get(i);
                    float c;
                    if (child.alignSelf == Align.BASELINE
                        && !child.marginAutoCrossStart(isRow)
                        && !child.marginAutoCrossEnd(isRow)) {
                        c = maxBaseline - child.baseline + child.hypoOuterCross(isRow);
                    } else {
                        c = child.hypoOuterCross(isRow);
                    }
                    lineCross = Math.max(lineCross, c);
                }
                line.crossSize = lineCross;
            }
            if (!constants.isWrap) {
                float pbCross = constants.insetCrossSum();
                float minInner = FloatMath.maybeSub(constants.minCross(), pbCross);
                float maxInner = FloatMath.maybeSub(constants.maxCross(), pbCross);
                lines.get(0).crossSize = FloatMath.maybeClamp(lines.get(0).crossSize, minInner, maxInner);
            }
        }
    }

    private static void handleAlignContentStretch(
        ArrayList<FlexItem> items,
        ArrayList<FlexLine> lines,
        float nodeCrossSize,
        AlgoConstants constants
    ) {
        if (constants.alignContent == Justify.STRETCH && !lines.isEmpty()) {
            float pbCross = constants.insetCrossSum();
            float minCross = constants.minCross();
            float maxCross = constants.maxCross();
            float base = FloatMath.or(nodeCrossSize, minCross);
            float clamped = FloatMath.maybeClamp(base, minCross, maxCross);
            float containerMinInnerCross = Float.isNaN(clamped) ? 0.0f : FloatMath.f32Max(clamped - pbCross, 0.0f);

            float totalGap = sumAxisGaps(constants.gapCross(), lines.size());
            float linesTotal = totalGap;
            for (int i = 0; i < lines.size(); i++) {
                linesTotal += lines.get(i).crossSize;
            }
            if (linesTotal < containerMinInnerCross) {
                float add = (containerMinInnerCross - linesTotal) / lines.size();
                for (int i = 0; i < lines.size(); i++) {
                    lines.get(i).crossSize += add;
                }
            }
        }
    }

    private static void determineUsedCrossSize(
        ArrayList<FlexItem> items,
        ArrayList<FlexLine> lines,
        AlgoConstants constants
    ) {
        boolean isRow = constants.isRow;
        for (int l = 0; l < lines.size(); l++) {
            FlexLine line = lines.get(l);
            float lineCross = line.crossSize;
            for (int i = line.start; i < line.end; i++) {
                FlexItem child = items.get(i);
                MutableStyle cs = child.node.style;
                Length crossStyleLen = isRow ? cs.height : cs.width;
                float targetCross;
                if (child.alignSelf == Align.STRETCH
                    && !child.marginAutoCrossStart(isRow)
                    && !child.marginAutoCrossEnd(isRow)
                    && crossStyleLen.isAuto()) {
                    float boxAdj = cs.boxSizing == BoxSizing.CONTENT_BOX ? child.paddingBorderCrossSum(isRow) : 0.0f;
                    float maxIgnoringAr = FloatMath.maybeAdd(
                        FloatMath.maybeResolve(isRow ? cs.maxHeight : cs.maxWidth, isRow ? constants.nodeInnerH : constants.nodeInnerW),
                        boxAdj
                    );
                    targetCross = FloatMath.maybeClamp(
                        lineCross - child.marginCrossSum(isRow),
                        child.minCross(isRow),
                        maxIgnoringAr
                    );
                } else {
                    targetCross = child.hypoInnerCross(isRow);
                }
                child.setTargetCross(isRow, targetCross);
                child.setOuterTargetCross(isRow, targetCross + child.marginCrossSum(isRow));
            }
        }
    }

    private static void distributeRemainingFreeSpace(
        ArrayList<FlexItem> items,
        ArrayList<FlexLine> lines,
        AlgoConstants constants
    ) {
        boolean isRow = constants.isRow;
        FlexDirection dir = constants.dir;
        for (int l = 0; l < lines.size(); l++) {
            FlexLine line = lines.get(l);
            int numItems = line.end - line.start;
            float totalGap = sumAxisGaps(constants.gapMain(), numItems);
            float usedSpace = totalGap;
            int numAutoMargins = 0;
            for (int i = line.start; i < line.end; i++) {
                FlexItem child = items.get(i);
                usedSpace += child.outerTargetMain(isRow);
                if (child.marginAutoMainStart(dir)) numAutoMargins++;
                if (child.marginAutoMainEnd(dir)) numAutoMargins++;
            }
            float freeSpace = constants.innerContainerMain() - usedSpace;
            if (freeSpace > 0.0f && numAutoMargins > 0) {
                float margin = freeSpace / numAutoMargins;
                for (int i = line.start; i < line.end; i++) {
                    FlexItem child = items.get(i);
                    if (child.marginAutoMainStart(dir)) {
                        if (isRow) child.marginLeft = margin; else child.marginTop = margin;
                    }
                    if (child.marginAutoMainEnd(dir)) {
                        if (isRow) child.marginRight = margin; else child.marginBottom = margin;
                    }
                }
            }

            Justify rawJustify = constants.justifyContent == Justify.AUTO ? Justify.FLEX_START : constants.justifyContent;
            Justify mode = Alignment.applyAlignmentFallback(freeSpace, numItems, rawJustify);
            float gap = constants.gapMain();
            if (constants.isReverse) {
                for (int idx = 0; idx < numItems; idx++) {
                    FlexItem child = items.get(line.end - 1 - idx);
                    child.offsetMain = Alignment.computeAlignmentOffset(freeSpace, numItems, gap, mode, true, idx == 0);
                }
            } else {
                for (int idx = 0; idx < numItems; idx++) {
                    FlexItem child = items.get(line.start + idx);
                    child.offsetMain = Alignment.computeAlignmentOffset(freeSpace, numItems, gap, mode, false, idx == 0);
                }
            }
        }
    }

    private static void resolveCrossAxisAutoMargins(
        ArrayList<FlexItem> items,
        ArrayList<FlexLine> lines,
        AlgoConstants constants
    ) {
        boolean isRow = constants.isRow;
        for (int l = 0; l < lines.size(); l++) {
            FlexLine line = lines.get(l);
            float lineCross = line.crossSize;
            float maxBaseline = 0.0f;
            for (int i = line.start; i < line.end; i++) {
                maxBaseline = Math.max(maxBaseline, items.get(i).baseline);
            }
            for (int i = line.start; i < line.end; i++) {
                FlexItem child = items.get(i);
                float freeSpace = lineCross - child.outerTargetCross(isRow);
                boolean autoStart = child.marginAutoCrossStart(isRow);
                boolean autoEnd = child.marginAutoCrossEnd(isRow);
                if (autoStart && autoEnd) {
                    if (isRow) {
                        child.marginTop = freeSpace / 2.0f;
                        child.marginBottom = freeSpace / 2.0f;
                    } else {
                        child.marginLeft = freeSpace / 2.0f;
                        child.marginRight = freeSpace / 2.0f;
                    }
                } else if (autoStart) {
                    if (isRow) child.marginTop = freeSpace; else child.marginLeft = freeSpace;
                } else if (autoEnd) {
                    if (isRow) child.marginBottom = freeSpace; else child.marginRight = freeSpace;
                } else {
                    child.offsetCross = alignFlexItemAlongCrossAxis(child, freeSpace, maxBaseline, constants);
                }
            }
        }
    }

    private static float alignFlexItemAlongCrossAxis(
        FlexItem child,
        float freeSpace,
        float maxBaseline,
        AlgoConstants constants
    ) {
        boolean crossShouldReverse = constants.isColumn && constants.layoutDirection == Direction.RTL;
        Align kw = Alignment.resolveSelfAlignmentSafety(child.alignSelf, freeSpace < 0.0f);
        return switch (kw) {
            case START -> crossShouldReverse ? freeSpace : 0.0f;
            case FLEX_START -> (constants.isWrapReverse ^ crossShouldReverse) ? freeSpace : 0.0f;
            case END -> crossShouldReverse ? 0.0f : freeSpace;
            case FLEX_END -> (constants.isWrapReverse ^ crossShouldReverse) ? 0.0f : freeSpace;
            case CENTER -> freeSpace / 2.0f;
            case BASELINE -> {
                if (constants.isRow) {
                    yield maxBaseline - child.baseline;
                } else {
                    boolean baselineColRev = crossShouldReverse && !constants.isWrap;
                    yield (constants.isWrapReverse ^ baselineColRev) ? freeSpace : 0.0f;
                }
            }
            case STRETCH -> (constants.isWrapReverse ^ crossShouldReverse) ? freeSpace : 0.0f;
            default -> 0.0f;
        };
    }

    private static float determineContainerCrossSize(
        ArrayList<FlexLine> lines,
        float nodeCrossSize,
        AlgoConstants constants
    ) {
        float totalGap = sumAxisGaps(constants.gapCross(), lines.size());
        float totalLineCross = 0.0f;
        for (int i = 0; i < lines.size(); i++) {
            totalLineCross += lines.get(i).crossSize;
        }
        float pbCross = constants.insetCrossSum();
        float gutterCross = constants.scrollGutterCross();
        float base = FloatMath.unwrapOr(nodeCrossSize, totalLineCross + totalGap + pbCross);
        float outer = FloatMath.f32Max(
            FloatMath.maybeClamp(base, constants.minCross(), constants.maxCross()),
            pbCross - gutterCross
        );
        float inner = FloatMath.f32Max(outer - pbCross, 0.0f);
        constants.setContainerCross(outer);
        constants.setInnerContainerCross(inner);
        return totalLineCross;
    }

    private static void alignFlexLinesPerAlignContent(
        ArrayList<FlexLine> lines,
        AlgoConstants constants,
        float totalCrossSize
    ) {
        int numLines = lines.size();
        float gap = constants.gapCross();
        float totalGap = sumAxisGaps(gap, numLines);
        float freeSpace = constants.innerContainerCross() - totalCrossSize - totalGap;
        Justify mode = Alignment.applyAlignmentFallback(freeSpace, numLines, constants.alignContent);

        if (constants.isWrapReverse) {
            for (int i = 0; i < numLines; i++) {
                lines.get(numLines - 1 - i).offsetCross =
                    Alignment.computeAlignmentOffset(freeSpace, numLines, gap, mode, true, i == 0);
            }
        } else {
            for (int i = 0; i < numLines; i++) {
                lines.get(i).offsetCross =
                    Alignment.computeAlignmentOffset(freeSpace, numLines, gap, mode, false, i == 0);
            }
        }
    }

    private static Size finalLayoutPass(
        LayoutTransaction tx,
        ArrayList<FlexItem> items,
        ArrayList<FlexLine> lines,
        AlgoConstants constants
    ) {
        boolean isRtlColumn = constants.isColumn && constants.layoutDirection == Direction.RTL;
        float totalOffsetCross = isRtlColumn
            ? (constants.containerW - constants.insetCrossEnd())
            : constants.insetCrossStart();

        float contentW = 0.0f;
        float contentH = 0.0f;

        int lineCount = lines.size();
        for (int idx = 0; idx < lineCount; idx++) {
            FlexLine line = constants.isWrapReverse ? lines.get(lineCount - 1 - idx) : lines.get(idx);

            boolean isRtlRow = constants.isRow && constants.layoutDirection == Direction.RTL;
            float totalOffsetMain = isRtlRow
                ? (constants.containerW - constants.insetMainEnd())
                : constants.insetMainStart();
            float lineOffsetCross = line.offsetCross;
            if (isRtlColumn) {
                totalOffsetCross -= lineOffsetCross + line.crossSize;
            }

            int numItems = line.end - line.start;
            for (int k = 0; k < numItems; k++) {
                FlexItem item = constants.isReverse
                    ? items.get(line.end - 1 - k)
                    : items.get(line.start + k);

                LayoutOutput out = LayoutEngine.performChildLayout(tx, item.node, new LayoutInput(
                    LayoutInput.RunMode.PERFORM_LAYOUT,
                    LayoutInput.SizingMode.CONTENT_SIZE,
                    LayoutInput.RequestedAxis.BOTH,
                    item.targetW,
                    item.targetH,
                    constants.nodeInnerW,
                    constants.nodeInnerH,
                    AvailableSpace.available(constants.containerW),
                    AvailableSpace.available(constants.containerH),
                    false,
                    false,
                    item.node.style.direction == Direction.INHERIT ? constants.layoutDirection : item.node.style.direction
                ));

                float mainRelInset = isRtlRow
                    ? FloatMath.unwrapOr(FloatMath.or(item.insetMainEnd(constants.dir), -item.insetMainStart(constants.dir)), 0.0f)
                    : FloatMath.unwrapOr(FloatMath.or(item.insetMainStart(constants.dir), -item.insetMainEnd(constants.dir)), 0.0f);
                float crossRelInset = isRtlColumn
                    ? FloatMath.unwrapOr(FloatMath.or(-item.insetCrossEnd(constants.isRow), item.insetCrossStart(constants.isRow)), 0.0f)
                    : FloatMath.unwrapOr(FloatMath.or(item.insetCrossStart(constants.isRow), -item.insetCrossEnd(constants.isRow)), 0.0f);
                float effLineOffsetCross = isRtlColumn ? 0.0f : lineOffsetCross;

                float offMain = isRtlRow
                    ? (totalOffsetMain - item.offsetMain - item.marginMainEnd(constants.dir) - mainRelInset - out.width)
                    : (totalOffsetMain + item.offsetMain + item.marginMainStart(constants.dir) + mainRelInset);
                float offCross = totalOffsetCross
                    + item.offsetCross
                    + effLineOffsetCross
                    + item.marginCrossStart(constants.isRow)
                    + crossRelInset;

                if (constants.isRow) {
                    float baseCross = totalOffsetCross + item.offsetCross + effLineOffsetCross + item.marginCrossStart(true);
                    item.baseline = baseCross + FloatMath.unwrapOr(out.firstBaselineY, out.height);
                } else {
                    float baseMain = totalOffsetMain + item.offsetMain + item.marginMainStart(constants.dir);
                    item.baseline = baseMain + FloatMath.unwrapOr(out.firstBaselineY, out.height);
                }

                float locX = constants.isRow ? offMain : offCross;
                float locY = constants.isRow ? offCross : offMain;
                float scrollW = item.overflowY == Overflow.SCROLL ? item.scrollbarWidth : 0.0f;
                float scrollH = item.overflowX == Overflow.SCROLL ? item.scrollbarWidth : 0.0f;

                tx.stageUnrounded(item.node, new Layout(
                    item.order,
                    locX,
                    locY,
                    out.width,
                    out.height,
                    out.contentWidth,
                    out.contentHeight,
                    scrollW,
                    scrollH,
                    new Edges(item.paddingTop, item.paddingRight, item.paddingBottom, item.paddingLeft),
                    new Edges(item.borderTop, item.borderRight, item.borderBottom, item.borderLeft),
                    new Edges(item.marginTop, item.marginRight, item.marginBottom, item.marginLeft)
                ));

                float step = item.offsetMain + item.marginMainSum(constants.isRow) + (constants.isRow ? out.width : out.height);
                if (isRtlRow) {
                    totalOffsetMain -= step;
                } else {
                    totalOffsetMain += step;
                }

                float contribLocX = constants.layoutDirection == Direction.RTL
                    ? (constants.containerW - (locX + out.width))
                    : locX;
                Size contrib = ContentSize.computeContentSizeContribution(
                    contribLocX, locY, out.width, out.height, out.contentWidth, out.contentHeight,
                    item.overflowX, item.overflowY
                );
                contentW = FloatMath.f32Max(contentW, contrib.width());
                contentH = FloatMath.f32Max(contentH, contrib.height());
            }

            if (!isRtlColumn) {
                totalOffsetCross += lineOffsetCross + line.crossSize;
            }
        }

        contentW += constants.layoutDirection == Direction.RTL
            ? (constants.insetLeft - constants.borderLeft - constants.scrollGutterX)
            : (constants.insetRight - constants.borderRight - constants.scrollGutterX);
        contentH += constants.insetBottom - constants.borderBottom - constants.scrollGutterY;
        return new Size(contentW, contentH);
    }

    private static Size performAbsoluteLayout(
        LayoutTransaction tx,
        NodeState node,
        AlgoConstants constants
    ) {
        float containerW = constants.containerW;
        float containerH = constants.containerH;
        float insetRelW = containerW - (constants.borderLeft + constants.borderRight) - constants.scrollGutterX;
        float insetRelH = containerH - (constants.borderTop + constants.borderBottom) - constants.scrollGutterY;

        float contentW = 0.0f;
        float contentH = 0.0f;

        for (int order = 0; order < node.children.size(); order++) {
            NodeState child = node.children.get(order);
            MutableStyle cs = child.style;
            if (cs.display == Display.NONE || cs.position != Position.ABSOLUTE) {
                continue;
            }

            float ar = cs.aspectRatio;
            Align alignSelf = cs.alignSelf == Align.AUTO ? constants.alignItems : cs.alignSelf;
            float mTop = FloatMath.maybeResolve(cs.marginTop, insetRelW);
            float mRight = FloatMath.maybeResolve(cs.marginRight, insetRelW);
            float mBottom = FloatMath.maybeResolve(cs.marginBottom, insetRelW);
            float mLeft = FloatMath.maybeResolve(cs.marginLeft, insetRelW);

            Edges pad = FloatMath.resolveEdgesOrZero(cs.paddingTop, cs.paddingRight, cs.paddingBottom, cs.paddingLeft, insetRelW);
            Edges brd = FloatMath.resolveEdgesOrZero(cs.borderTop, cs.borderRight, cs.borderBottom, cs.borderLeft, insetRelW);
            float pbW = pad.horizontalSum() + brd.horizontalSum();
            float pbH = pad.verticalSum() + brd.verticalSum();
            boolean contentBox = cs.boxSizing == BoxSizing.CONTENT_BOX;
            float adjW = contentBox ? pbW : 0.0f;
            float adjH = contentBox ? pbH : 0.0f;

            float left = FloatMath.maybeResolve(cs.insetLeft, insetRelW);
            float right = FloatMath.maybeResolve(cs.insetRight, insetRelW);
            float top = FloatMath.maybeResolve(cs.insetTop, insetRelH);
            float bottom = FloatMath.maybeResolve(cs.insetBottom, insetRelH);

            float rw = FloatMath.maybeResolve(cs.width, insetRelW);
            float rh = FloatMath.maybeResolve(cs.height, insetRelH);
            float styleW = FloatMath.maybeAdd(FloatMath.applyAspectRatioWidth(rw, rh, ar), adjW);
            float styleH = FloatMath.maybeAdd(FloatMath.applyAspectRatioHeight(rw, rh, ar), adjH);

            float rminW = FloatMath.maybeResolve(cs.minWidth, insetRelW);
            float rminH = FloatMath.maybeResolve(cs.minHeight, insetRelH);
            float minW = FloatMath.maybeMax(FloatMath.or(FloatMath.maybeAdd(FloatMath.applyAspectRatioWidth(rminW, rminH, ar), adjW), pbW), pbW);
            float minH = FloatMath.maybeMax(FloatMath.or(FloatMath.maybeAdd(FloatMath.applyAspectRatioHeight(rminW, rminH, ar), adjH), pbH), pbH);

            float rmaxW = FloatMath.maybeResolve(cs.maxWidth, insetRelW);
            float rmaxH = FloatMath.maybeResolve(cs.maxHeight, insetRelH);
            float maxW = FloatMath.maybeAdd(FloatMath.applyAspectRatioWidth(rmaxW, rmaxH, ar), adjW);
            float maxH = FloatMath.maybeAdd(FloatMath.applyAspectRatioHeight(rmaxW, rmaxH, ar), adjH);

            float knownW = FloatMath.maybeClamp(styleW, minW, maxW);
            float knownH = FloatMath.maybeClamp(styleH, minH, maxH);

            if (Float.isNaN(knownW) && FloatMath.isDefined(left) && FloatMath.isDefined(right)) {
                float raw = FloatMath.maybeSub(FloatMath.maybeSub(insetRelW, mLeft), mRight) - left - right;
                knownW = FloatMath.f32Max(raw, 0.0f);
                knownW = FloatMath.maybeClamp(FloatMath.applyAspectRatioWidth(knownW, knownH, ar), minW, maxW);
                knownH = FloatMath.maybeClamp(FloatMath.applyAspectRatioHeight(knownW, knownH, ar), minH, maxH);
            }
            if (Float.isNaN(knownH) && FloatMath.isDefined(top) && FloatMath.isDefined(bottom)) {
                float raw = FloatMath.maybeSub(FloatMath.maybeSub(insetRelH, mTop), mBottom) - top - bottom;
                knownH = FloatMath.f32Max(raw, 0.0f);
                knownW = FloatMath.maybeClamp(FloatMath.applyAspectRatioWidth(knownW, knownH, ar), minW, maxW);
                knownH = FloatMath.maybeClamp(FloatMath.applyAspectRatioHeight(knownW, knownH, ar), minH, maxH);
            }

            AvailableSpace childAvailW = AvailableSpace.available(FloatMath.maybeClamp(containerW, minW, maxW));
            AvailableSpace childAvailH = AvailableSpace.available(FloatMath.maybeClamp(containerH, minH, maxH));
            Direction childDir = cs.direction == Direction.INHERIT ? constants.layoutDirection : cs.direction;

            LayoutOutput measured = LayoutEngine.performChildLayout(tx, child, new LayoutInput(
                LayoutInput.RunMode.COMPUTE_SIZE,
                LayoutInput.SizingMode.INHERENT_SIZE,
                LayoutInput.RequestedAxis.BOTH,
                knownW, knownH,
                constants.nodeInnerW, constants.nodeInnerH,
                childAvailW, childAvailH,
                false, false, childDir
            ));
            float finalW = FloatMath.maybeClamp(FloatMath.unwrapOr(knownW, measured.width), minW, maxW);
            float finalH = FloatMath.maybeClamp(FloatMath.unwrapOr(knownH, measured.height), minH, maxH);

            LayoutOutput out = LayoutEngine.performChildLayout(tx, child, new LayoutInput(
                LayoutInput.RunMode.PERFORM_LAYOUT,
                LayoutInput.SizingMode.INHERENT_SIZE,
                LayoutInput.RequestedAxis.BOTH,
                finalW, finalH,
                constants.nodeInnerW, constants.nodeInnerH,
                childAvailW, childAvailH,
                false, false, childDir
            ));

            float nonAutoW = FloatMath.unwrapOr(mLeft, 0.0f) + FloatMath.unwrapOr(mRight, 0.0f);
            float nonAutoH = FloatMath.unwrapOr(mTop, 0.0f) + FloatMath.unwrapOr(mBottom, 0.0f);
            float freeW = FloatMath.f32Max(containerW - finalW - nonAutoW, 0.0f);
            float freeH = FloatMath.f32Max(containerH - finalH - nonAutoH, 0.0f);
            int autoCountW = (Float.isNaN(mLeft) ? 1 : 0) + (Float.isNaN(mRight) ? 1 : 0);
            int autoCountH = (Float.isNaN(mTop) ? 1 : 0) + (Float.isNaN(mBottom) ? 1 : 0);
            float autoMarginW = autoCountW > 0 ? freeW / autoCountW : 0.0f;
            float autoMarginH = autoCountH > 0 ? freeH / autoCountH : 0.0f;

            float resMLeft = FloatMath.unwrapOr(mLeft, autoMarginW);
            float resMRight = FloatMath.unwrapOr(mRight, autoMarginW);
            float resMTop = FloatMath.unwrapOr(mTop, autoMarginH);
            float resMBottom = FloatMath.unwrapOr(mBottom, autoMarginH);

            boolean isRow = constants.isRow;
            float startMain = isRow ? left : top;
            float endMain = isRow ? right : bottom;
            float startCross = isRow ? top : left;
            float endCross = isRow ? bottom : right;

            boolean mainIsRtl = isRow && constants.layoutDirection == Direction.RTL;
            boolean crossIsRtl = !isRow && constants.layoutDirection == Direction.RTL;
            boolean mainFlexStartRev = constants.isReverse ^ mainIsRtl;
            boolean crossFlexStartRev = constants.isWrapReverse ^ crossIsRtl;

            float mainStartScrollOff = mainIsRtl ? constants.scrollGutterMain() : 0.0f;
            float crossStartScrollOff = crossIsRtl ? constants.scrollGutterCross() : 0.0f;
            float mainEndScrollOff = mainIsRtl ? 0.0f : constants.scrollGutterMain();
            float crossEndScrollOff = crossIsRtl ? 0.0f : constants.scrollGutterCross();

            float finalMain = isRow ? finalW : finalH;
            float finalCross = isRow ? finalH : finalW;
            float resMMainStart = switch (constants.dir) {
                case ROW -> resMLeft;
                case ROW_REVERSE -> resMRight;
                case COLUMN -> resMTop;
                case COLUMN_REVERSE -> resMBottom;
            };
            float resMMainEnd = switch (constants.dir) {
                case ROW -> resMRight;
                case ROW_REVERSE -> resMLeft;
                case COLUMN -> resMBottom;
                case COLUMN_REVERSE -> resMTop;
            };
            float resMCrossStart = isRow ? resMTop : resMLeft;
            float resMCrossEnd = isRow ? resMBottom : resMRight;

            float offsetMain;
            if (FloatMath.isDefined(startMain) || FloatMath.isDefined(endMain)) {
                if (mainIsRtl && FloatMath.isDefined(endMain)) {
                    offsetMain = constants.containerMain() - constants.borderMainEnd() - mainEndScrollOff - finalMain - endMain - resMMainEnd;
                } else if (FloatMath.isDefined(startMain)) {
                    offsetMain = startMain + constants.borderMainStart() + mainStartScrollOff + resMMainStart;
                } else {
                    offsetMain = constants.containerMain() - constants.borderMainEnd() - mainEndScrollOff - finalMain - endMain - resMMainEnd;
                }
            } else {
                Justify jk = Alignment.bareKeyword(constants.justifyContent == Justify.AUTO ? Justify.START : constants.justifyContent);
                offsetMain = switch (jk) {
                    case SPACE_BETWEEN -> constants.insetMainStart() + resMMainStart;
                    case STRETCH, FLEX_START -> mainFlexStartRev
                        ? (constants.containerMain() - constants.insetMainEnd() - finalMain - resMMainEnd)
                        : (constants.insetMainStart() + resMMainStart);
                    case FLEX_END -> mainFlexStartRev
                        ? (constants.insetMainStart() + resMMainStart)
                        : (constants.containerMain() - constants.insetMainEnd() - finalMain - resMMainEnd);
                    case START -> mainFlexStartRev
                        ? (constants.containerMain() - constants.insetMainEnd() - finalMain - resMMainEnd)
                        : (constants.insetMainStart() + resMMainStart);
                    case END -> mainFlexStartRev
                        ? (constants.insetMainStart() + resMMainStart)
                        : (constants.containerMain() - constants.insetMainEnd() - finalMain - resMMainEnd);
                    case SPACE_EVENLY, SPACE_AROUND, CENTER -> (constants.containerMain()
                        + constants.insetMainStart() - constants.insetMainEnd()
                        - finalMain + resMMainStart - resMMainEnd) / 2.0f;
                    default -> constants.insetMainStart() + resMMainStart;
                };
            }

            float containerCross = isRow ? containerH : containerW;
            float offsetCross;
            if (FloatMath.isDefined(startCross) || FloatMath.isDefined(endCross)) {
                if (crossIsRtl && FloatMath.isDefined(endCross)) {
                    offsetCross = containerCross - constants.borderCrossEnd() - crossEndScrollOff - finalCross - endCross - resMCrossEnd;
                } else if (FloatMath.isDefined(startCross)) {
                    offsetCross = startCross + constants.borderCrossStart() + crossStartScrollOff + resMCrossStart;
                } else {
                    offsetCross = containerCross - constants.borderCrossEnd() - crossEndScrollOff - finalCross - endCross - resMCrossEnd;
                }
            } else {
                boolean crossOverflows = finalCross + resMCrossStart + resMCrossEnd > containerCross - constants.insetCrossSum();
                Align ck = Alignment.resolveSelfAlignmentSafety(alignSelf, crossOverflows);
                offsetCross = switch (ck) {
                    case START -> crossFlexStartRev
                        ? (containerCross - constants.insetCrossEnd() - finalCross - resMCrossEnd)
                        : (constants.insetCrossStart() + resMCrossStart);
                    case END -> crossFlexStartRev
                        ? (constants.insetCrossStart() + resMCrossStart)
                        : (containerCross - constants.insetCrossEnd() - finalCross - resMCrossEnd);
                    case BASELINE, STRETCH, FLEX_START -> crossFlexStartRev
                        ? (containerCross - constants.insetCrossEnd() - finalCross - resMCrossEnd)
                        : (constants.insetCrossStart() + resMCrossStart);
                    case FLEX_END -> crossFlexStartRev
                        ? (constants.insetCrossStart() + resMCrossStart)
                        : (containerCross - constants.insetCrossEnd() - finalCross - resMCrossEnd);
                    case CENTER -> (containerCross
                        + constants.insetCrossStart() - constants.insetCrossEnd()
                        - finalCross + resMCrossStart - resMCrossEnd) / 2.0f;
                    default -> constants.insetCrossStart() + resMCrossStart;
                };
            }

            float locX = isRow ? offsetMain : offsetCross;
            float locY = isRow ? offsetCross : offsetMain;
            float scrollW = cs.overflowY == Overflow.SCROLL ? cs.scrollbarWidth : 0.0f;
            float scrollH = cs.overflowX == Overflow.SCROLL ? cs.scrollbarWidth : 0.0f;

            tx.stageUnrounded(child, new Layout(
                order,
                locX,
                locY,
                finalW,
                finalH,
                out.contentWidth,
                out.contentHeight,
                scrollW,
                scrollH,
                pad,
                brd,
                new Edges(resMTop, resMRight, resMBottom, resMLeft)
            ));

            float contribLocX = constants.layoutDirection == Direction.RTL
                ? (containerW - (locX + finalW))
                : locX;
            Size contrib = ContentSize.computeContentSizeContribution(
                contribLocX, locY, finalW, finalH, out.contentWidth, out.contentHeight,
                cs.overflowX, cs.overflowY
            );
            contentW = FloatMath.f32Max(contentW, contrib.width());
            contentH = FloatMath.f32Max(contentH, contrib.height());
        }

        return new Size(contentW, contentH);
    }

    private static float sumAxisGaps(float gap, int numItems) {
        return numItems <= 1 ? 0.0f : gap * (numItems - 1);
    }
}
