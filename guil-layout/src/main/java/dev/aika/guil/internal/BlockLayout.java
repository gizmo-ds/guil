package dev.aika.guil.internal;

import dev.aika.guil.*;

import java.util.ArrayList;

/**
 * Block layout algorithm matching Taffy v0.12.2 {@code src/compute/block.rs} (without {@code float_layout}).
 */
public final class BlockLayout {

    private BlockLayout() {
    }

    private static final class BlockItem {
        final NodeState node;
        final int order;
        final boolean isTable;
        final boolean isInSameBfc;

        final float sizeW, sizeH;
        final float minW, minH;
        final float maxW, maxH;

        final Overflow overflowX, overflowY;
        final float scrollbarWidth;
        final Position position;
        final Edges padding;
        final Edges border;
        final float pbW, pbH;

        float staticX, staticY;
        boolean canBeCollapsedThrough;
        Layout pendingLayout;

        BlockItem(
            NodeState node,
            int order,
            boolean isTable,
            boolean isInSameBfc,
            float sizeW, float sizeH,
            float minW, float minH,
            float maxW, float maxH,
            Overflow overflowX, Overflow overflowY,
            float scrollbarWidth,
            Position position,
            Edges padding,
            Edges border
        ) {
            this.node = node;
            this.order = order;
            this.isTable = isTable;
            this.isInSameBfc = isInSameBfc;
            this.sizeW = sizeW;
            this.sizeH = sizeH;
            this.minW = minW;
            this.minH = minH;
            this.maxW = maxW;
            this.maxH = maxH;
            this.overflowX = overflowX;
            this.overflowY = overflowY;
            this.scrollbarWidth = scrollbarWidth;
            this.position = position;
            this.padding = padding;
            this.border = border;
            this.pbW = padding.horizontalSum() + border.horizontalSum();
            this.pbH = padding.verticalSum() + border.verticalSum();
        }
    }

    public static LayoutOutput compute(LayoutTransaction tx, NodeState node, LayoutInput inputs, boolean isBfcRoot) {
        MutableStyle style = node.style;
        float parentW = inputs.parentWidth;
        float parentH = inputs.parentHeight;
        float ar = style.aspectRatio;

        boolean isScrollContainer = FloatMath.isScrollContainer(style.overflowX) || FloatMath.isScrollContainer(style.overflowY);
        Edges padding = FloatMath.resolveEdgesOrZero(style.paddingTop, style.paddingRight, style.paddingBottom, style.paddingLeft, parentW);
        Edges border = FloatMath.resolveEdgesOrZero(style.borderTop, style.borderRight, style.borderBottom, style.borderLeft, parentW);
        float pbW = padding.horizontalSum() + border.horizontalSum();
        float pbH = padding.verticalSum() + border.verticalSum();
        boolean contentBox = style.boxSizing == BoxSizing.CONTENT_BOX;
        float adjW = contentBox ? pbW : 0.0f;
        float adjH = contentBox ? pbH : 0.0f;

        float rawMinW = FloatMath.maybeResolve(style.minWidth, parentW);
        float rawMinH = FloatMath.maybeResolve(style.minHeight, parentH);
        float minW = FloatMath.maybeAdd(FloatMath.applyAspectRatioWidth(rawMinW, rawMinH, ar), adjW);
        float minH = FloatMath.maybeAdd(FloatMath.applyAspectRatioHeight(rawMinW, rawMinH, ar), adjH);

        float rawMaxW = FloatMath.maybeResolve(style.maxWidth, parentW);
        float rawMaxH = FloatMath.maybeResolve(style.maxHeight, parentH);
        float maxW = FloatMath.maybeAdd(FloatMath.applyAspectRatioWidth(rawMaxW, rawMaxH, ar), adjW);
        float maxH = FloatMath.maybeAdd(FloatMath.applyAspectRatioHeight(rawMaxW, rawMaxH, ar), adjH);

        float clampedStyleW = Float.NaN;
        float clampedStyleH = Float.NaN;
        if (inputs.sizingMode == LayoutInput.SizingMode.INHERENT_SIZE) {
            float rawW = FloatMath.maybeResolve(style.width, parentW);
            float rawH = FloatMath.maybeResolve(style.height, parentH);
            clampedStyleW = FloatMath.maybeClamp(FloatMath.maybeAdd(FloatMath.applyAspectRatioWidth(rawW, rawH, ar), adjW), minW, maxW);
            clampedStyleH = FloatMath.maybeClamp(FloatMath.maybeAdd(FloatMath.applyAspectRatioHeight(rawW, rawH, ar), adjH), minH, maxH);
        }

        float minMaxDefW = (FloatMath.isDefined(minW) && FloatMath.isDefined(maxW) && maxW <= minW) ? minW : Float.NaN;
        float minMaxDefH = (FloatMath.isDefined(minH) && FloatMath.isDefined(maxH) && maxH <= minH) ? minH : Float.NaN;

        float styledKnownW = FloatMath.maybeMax(FloatMath.or(FloatMath.or(inputs.knownWidth, minMaxDefW), clampedStyleW), pbW);
        float styledKnownH = FloatMath.maybeMax(FloatMath.or(FloatMath.or(inputs.knownHeight, minMaxDefH), clampedStyleH), pbH);

        if (inputs.runMode == LayoutInput.RunMode.COMPUTE_SIZE) {
            if (FloatMath.isDefined(styledKnownW) && FloatMath.isDefined(styledKnownH)) {
                return LayoutOutput.fromOuterSize(styledKnownW, styledKnownH);
            }
            if (inputs.axis == LayoutInput.RequestedAxis.HORIZONTAL && FloatMath.isDefined(styledKnownW)) {
                return LayoutOutput.fromOuterSize(styledKnownW, 0.0f);
            }
        }

        boolean effectiveBfcRoot = isBfcRoot || isScrollContainer;
        return computeInner(tx, node, inputs, styledKnownW, styledKnownH, effectiveBfcRoot);
    }

    private static LayoutOutput computeInner(
        LayoutTransaction tx,
        NodeState node,
        LayoutInput inputs,
        float incomingKnownW,
        float incomingKnownH,
        boolean isBfcRoot
    ) {
        MutableStyle style = node.style;
        float parentW = inputs.parentWidth;
        float parentH = inputs.parentHeight;
        float ar = style.aspectRatio;
        Direction direction = inputs.resolvedDirection;

        Edges padding = FloatMath.resolveEdgesOrZero(style.paddingTop, style.paddingRight, style.paddingBottom, style.paddingLeft, parentW);
        Edges border = FloatMath.resolveEdgesOrZero(style.borderTop, style.borderRight, style.borderBottom, style.borderLeft, parentW);

        float scrollGutterX = style.overflowY == Overflow.SCROLL ? style.scrollbarWidth : 0.0f;
        float scrollGutterY = style.overflowX == Overflow.SCROLL ? style.scrollbarWidth : 0.0f;
        float gutterLeft = direction == Direction.RTL ? scrollGutterX : 0.0f;
        float gutterRight = direction == Direction.LTR ? scrollGutterX : 0.0f;

        float pbW = padding.horizontalSum() + border.horizontalSum();
        float pbH = padding.verticalSum() + border.verticalSum();
        float insetTop = padding.top() + border.top();
        float insetRight = padding.right() + border.right() + gutterRight;
        float insetBottom = padding.bottom() + border.bottom() + scrollGutterY;
        float insetLeft = padding.left() + border.left() + gutterLeft;

        boolean contentBox = style.boxSizing == BoxSizing.CONTENT_BOX;
        float adjW = contentBox ? pbW : 0.0f;
        float adjH = contentBox ? pbH : 0.0f;

        float rawW = FloatMath.maybeResolve(style.width, parentW);
        float rawH = FloatMath.maybeResolve(style.height, parentH);
        float sizeW = FloatMath.maybeAdd(FloatMath.applyAspectRatioWidth(rawW, rawH, ar), adjW);
        float sizeH = FloatMath.maybeAdd(FloatMath.applyAspectRatioHeight(rawW, rawH, ar), adjH);

        float rawMinW = FloatMath.maybeResolve(style.minWidth, parentW);
        float rawMinH = FloatMath.maybeResolve(style.minHeight, parentH);
        float minW = FloatMath.maybeAdd(FloatMath.applyAspectRatioWidth(rawMinW, rawMinH, ar), adjW);
        float minH = FloatMath.maybeAdd(FloatMath.applyAspectRatioHeight(rawMinW, rawMinH, ar), adjH);

        float rawMaxW = FloatMath.maybeResolve(style.maxWidth, parentW);
        float rawMaxH = FloatMath.maybeResolve(style.maxHeight, parentH);
        float maxW = FloatMath.maybeAdd(FloatMath.applyAspectRatioWidth(rawMaxW, rawMaxH, ar), adjW);
        float maxH = FloatMath.maybeAdd(FloatMath.applyAspectRatioHeight(rawMaxW, rawMaxH, ar), adjH);

        float derivedW = FloatMath.maybeClamp(FloatMath.applyAspectRatioWidth(incomingKnownW, incomingKnownH, ar), minW, maxW);
        float derivedH = FloatMath.maybeClamp(FloatMath.applyAspectRatioHeight(incomingKnownW, incomingKnownH, ar), minH, maxH);
        float knownW = FloatMath.or(incomingKnownW, derivedW);
        float knownH = FloatMath.or(incomingKnownH, derivedH);

        float containerContentW = FloatMath.maybeSub(knownW, insetLeft + insetRight);
        float containerContentH = FloatMath.maybeSub(knownH, insetTop + insetBottom);

        boolean isScrollContainer = FloatMath.isScrollContainer(style.overflowX) || FloatMath.isScrollContainer(style.overflowY);
        boolean ownCollapseStart = inputs.verticalMarginTopCollapsible
            && !isScrollContainer
            && style.position == Position.RELATIVE
            && padding.top() == 0.0f
            && border.top() == 0.0f;
        boolean ownCollapseEnd = inputs.verticalMarginBottomCollapsible
            && !isScrollContainer
            && style.position == Position.RELATIVE
            && padding.bottom() == 0.0f
            && border.bottom() == 0.0f
            && Float.isNaN(sizeH);

        boolean hasStylesPreventingCollapseThrough =
            style.display != Display.BLOCK
                || isBfcRoot
                || isScrollContainer
                || style.position == Position.ABSOLUTE
                || padding.top() > 0.0f
                || padding.bottom() > 0.0f
                || border.top() > 0.0f
                || border.bottom() > 0.0f
                || (FloatMath.isDefined(sizeH) && sizeH > 0.0f)
                || (FloatMath.isDefined(minH) && minH > 0.0f);

        ArrayList<BlockItem> items = generateItemList(node, containerContentW, containerContentH);

        float containerOuterW;
        if (FloatMath.isDefined(knownW)) {
            containerOuterW = knownW;
        } else {
            AvailableSpace availW = FloatMath.maybeSub(inputs.availableWidth, insetLeft + insetRight);
            float intrinsicW = determineContentBasedContainerWidth(tx, items, availW, direction) + (insetLeft + insetRight);
            containerOuterW = FloatMath.maybeMax(FloatMath.maybeClamp(intrinsicW, minW, maxW), pbW);
        }

        if (inputs.runMode == LayoutInput.RunMode.COMPUTE_SIZE) {
            if (FloatMath.isDefined(knownH)) {
                return LayoutOutput.fromOuterSize(containerOuterW, knownH);
            }
            if (inputs.axis == LayoutInput.RequestedAxis.HORIZONTAL) {
                return LayoutOutput.fromOuterSize(containerOuterW, 0.0f);
            }
        }

        float containerPctResH = FloatMath.or(knownH, FloatMath.or(FloatMath.maybeMax(sizeH, minH), minH));

        Edges resPadding = FloatMath.resolveEdgesOrZero(style.paddingTop, style.paddingRight, style.paddingBottom, style.paddingLeft, containerOuterW);
        Edges resBorder = FloatMath.resolveEdgesOrZero(style.borderTop, style.borderRight, style.borderBottom, style.borderLeft, containerOuterW);
        float resInsetTop = resPadding.top() + resBorder.top();
        float resInsetRight = resPadding.right() + resBorder.right() + gutterRight;
        float resInsetBottom = resPadding.bottom() + resBorder.bottom() + scrollGutterY;
        float resInsetLeft = resPadding.left() + resBorder.left() + gutterLeft;

        // Pass in-flow layout
        float containerInnerW = containerOuterW - (resInsetLeft + resInsetRight);
        float parentPctH = FloatMath.maybeSub(containerPctResH, resInsetTop + resInsetBottom);

        float inflowContentW = 0.0f;
        float inflowContentH = 0.0f;
        float committedY = resInsetTop;
        float yForAbsolute = resInsetTop;
        CollapsibleMarginSet firstChildTopMargin = CollapsibleMarginSet.ZERO;
        CollapsibleMarginSet activeMargin = CollapsibleMarginSet.ZERO;
        boolean collapsingWithFirst = true;

        for (int i = 0; i < items.size(); i++) {
            BlockItem item = items.get(i);
            MutableStyle cs = item.node.style;
            if (item.position == Position.ABSOLUTE) {
                item.staticX = direction == Direction.LTR ? resInsetLeft : (containerOuterW - resInsetRight);
                item.staticY = yForAbsolute;
                continue;
            }

            float mTop = FloatMath.maybeResolve(cs.marginTop, containerOuterW);
            float mRight = FloatMath.maybeResolve(cs.marginRight, containerOuterW);
            float mBottom = FloatMath.maybeResolve(cs.marginBottom, containerOuterW);
            float mLeft = FloatMath.maybeResolve(cs.marginLeft, containerOuterW);

            float nonAutoMLeft = FloatMath.unwrapOr(mLeft, 0.0f);
            float nonAutoMRight = FloatMath.unwrapOr(mRight, 0.0f);
            float nonAutoMTop = FloatMath.unwrapOr(mTop, 0.0f);
            float nonAutoXSum = nonAutoMLeft + nonAutoMRight;

            float scrollW = item.overflowY == Overflow.SCROLL ? item.scrollbarWidth : 0.0f;
            float scrollH = item.overflowX == Overflow.SCROLL ? item.scrollbarWidth : 0.0f;

            float yMarginOffset = 0.0f;
            float stretchWidth = containerInnerW - nonAutoXSum;
            float floatAvoidX = 0.0f;
            float floatAvoidY = 0.0f;
            float floatAvoidW = 0.0f;

            if (!item.isInSameBfc) {
                if (!collapsingWithFirst || !ownCollapseStart) {
                    yMarginOffset = activeMargin.collapseWithMargin(nonAutoMTop).resolve();
                }
                floatAvoidX = resInsetLeft;
                floatAvoidY = committedY + yMarginOffset;
                floatAvoidW = containerInnerW;
            }

            float childKnownW = Float.NaN;
            float childKnownH = Float.NaN;
            if (!item.isTable) {
                float w = FloatMath.unwrapOr(item.sizeW, stretchWidth);
                childKnownW = FloatMath.maybeClamp(w, item.minW, item.maxW);
                childKnownH = FloatMath.maybeClamp(item.sizeH, item.minH, item.maxH);
            }

            Direction childDir = cs.direction == Direction.INHERIT ? direction : cs.direction;
            LayoutInput childInput = new LayoutInput(
                inputs.runMode,
                LayoutInput.SizingMode.INHERENT_SIZE,
                LayoutInput.RequestedAxis.BOTH,
                childKnownW,
                childKnownH,
                containerInnerW,
                parentPctH,
                AvailableSpace.available(stretchWidth),
                AvailableSpace.maxContent(),
                item.isInSameBfc,
                item.isInSameBfc,
                childDir
            );

            LayoutOutput itemOut;
            if (item.isInSameBfc) {
                itemOut = computeChildSameBfc(tx, item.node, childInput);
            } else {
                itemOut = LayoutEngine.performChildLayout(tx, item.node, childInput);
            }

            CollapsibleMarginSet topMarginSet = itemOut.topMargin.collapseWithMargin(FloatMath.unwrapOr(mTop, 0.0f));
            CollapsibleMarginSet bottomMarginSet = itemOut.bottomMargin.collapseWithMargin(FloatMath.unwrapOr(mBottom, 0.0f));

            float freeX = FloatMath.f32Max(0.0f, stretchWidth - itemOut.width);
            int autoXCount = (Float.isNaN(mLeft) ? 1 : 0) + (Float.isNaN(mRight) ? 1 : 0);
            float autoXMargin = autoXCount > 0 ? freeX / autoXCount : 0.0f;
            Edges resolvedMargin = new Edges(
                topMarginSet.resolve(),
                FloatMath.unwrapOr(mRight, autoXMargin),
                bottomMarginSet.resolve(),
                FloatMath.unwrapOr(mLeft, autoXMargin)
            );

            float insetL = FloatMath.maybeResolve(cs.insetLeft, containerInnerW);
            float insetR = FloatMath.maybeResolve(cs.insetRight, containerInnerW);
            float insetT = FloatMath.maybeResolve(cs.insetTop, 0.0f);
            float insetB = FloatMath.maybeResolve(cs.insetBottom, 0.0f);
            float insetOffX = direction == Direction.RTL
                ? FloatMath.unwrapOr(FloatMath.or(-insetR, insetL), 0.0f)
                : FloatMath.unwrapOr(FloatMath.or(insetL, -insetR), 0.0f);
            float insetOffY = FloatMath.unwrapOr(FloatMath.or(insetT, -insetB), 0.0f);

            if (item.isInSameBfc && (!collapsingWithFirst || !ownCollapseStart)) {
                yMarginOffset = activeMargin.collapseWithMargin(resolvedMargin.top()).resolve();
            }

            item.canBeCollapsedThrough = itemOut.marginsCanCollapseThrough;
            if (item.isInSameBfc) {
                item.staticX = direction == Direction.LTR ? resInsetLeft : (containerOuterW - resInsetRight - itemOut.width);
                item.staticY = committedY + activeMargin.resolve();
            } else {
                item.staticX = direction == Direction.LTR ? floatAvoidX : (floatAvoidX + floatAvoidW - itemOut.width);
                item.staticY = floatAvoidY;
            }

            float locX;
            float locY;
            if (item.isInSameBfc) {
                locX = direction == Direction.LTR
                    ? (resInsetLeft + insetOffX + resolvedMargin.left())
                    : (containerOuterW - resInsetRight - itemOut.width - resolvedMargin.right() + insetOffX);
                locY = committedY + yMarginOffset + insetOffY;
            } else {
                locX = direction == Direction.LTR
                    ? (floatAvoidX + resolvedMargin.left() + insetOffX)
                    : (floatAvoidX + floatAvoidW - itemOut.width - resolvedMargin.right() + insetOffX);
                locY = floatAvoidY + insetOffY;
            }

            float itemOuterW = itemOut.width + resolvedMargin.horizontalSum();
            if (itemOuterW < containerInnerW) {
                float freeSpaceX = containerInnerW - itemOuterW;
                switch (style.textAlign) {
                    case LEGACY_LEFT -> {
                        if (direction == Direction.RTL) locX -= freeSpaceX;
                    }
                    case LEGACY_RIGHT -> {
                        if (direction == Direction.LTR) locX += freeSpaceX;
                    }
                    case LEGACY_CENTER -> {
                        if (direction == Direction.LTR) locX += freeSpaceX / 2.0f;
                        else locX -= freeSpaceX / 2.0f;
                    }
                    case AUTO -> {
                    }
                }
            }

            item.pendingLayout = new Layout(
                item.order,
                locX,
                locY,
                itemOut.width,
                itemOut.height,
                itemOut.contentWidth,
                itemOut.contentHeight,
                scrollW,
                scrollH,
                item.padding,
                item.border,
                resolvedMargin
            );

            Size contrib = ContentSize.computeContentSizeContribution(
                locX - resInsetLeft, locY - resInsetTop,
                itemOut.width, itemOut.height,
                itemOut.contentWidth, itemOut.contentHeight,
                item.overflowX, item.overflowY
            );
            inflowContentW = FloatMath.f32Max(inflowContentW, contrib.width());
            inflowContentH = FloatMath.f32Max(inflowContentH, contrib.height());

            if (collapsingWithFirst) {
                if (item.canBeCollapsedThrough) {
                    firstChildTopMargin = firstChildTopMargin.collapseWithSet(topMarginSet).collapseWithSet(bottomMarginSet);
                } else {
                    firstChildTopMargin = firstChildTopMargin.collapseWithSet(topMarginSet);
                    collapsingWithFirst = false;
                }
            }

            if (item.canBeCollapsedThrough) {
                activeMargin = activeMargin.collapseWithSet(topMarginSet).collapseWithSet(bottomMarginSet);
                yForAbsolute = committedY + itemOut.height + yMarginOffset;
            } else {
                committedY = locY - insetOffY + itemOut.height;
                activeMargin = bottomMarginSet;
                yForAbsolute = committedY + activeMargin.resolve();
            }
        }

        CollapsibleMarginSet lastChildBottomMargin = activeMargin;
        float bottomYMarginOffset = ownCollapseEnd ? 0.0f : lastChildBottomMargin.resolve();
        committedY += resInsetBottom + bottomYMarginOffset;
        float intrinsicOuterH = FloatMath.f32Max(0.0f, committedY);

        float containerOuterH = FloatMath.maybeMax(
            FloatMath.unwrapOr(knownH, FloatMath.maybeClamp(intrinsicOuterH, minH, maxH)),
            pbH
        );

        if (style.alignContent != Justify.AUTO) {
            float innerH = containerOuterH - (resInsetTop + resInsetBottom);
            float inflowH = intrinsicOuterH - (resInsetTop + resInsetBottom);
            float freeSpace = innerH - inflowH;
            boolean anyInFlow = false;
            for (int i = 0; i < items.size(); i++) {
                if (items.get(i).pendingLayout != null) {
                    anyInFlow = true;
                    break;
                }
            }
            if (anyInFlow) {
                Justify kw = Alignment.applyAlignmentFallback(freeSpace, 1, style.alignContent);
                float groupOffset = Alignment.computeAlignmentOffset(freeSpace, 1, 0.0f, kw, false, true);
                inflowContentW = 0.0f;
                inflowContentH = 0.0f;
                for (int i = 0; i < items.size(); i++) {
                    BlockItem item = items.get(i);
                    if (item.pendingLayout != null) {
                        Layout l = item.pendingLayout;
                        Layout shifted = new Layout(
                            l.order(), l.x(), l.y() + groupOffset, l.width(), l.height(),
                            l.contentWidth(), l.contentHeight(), l.scrollbarWidth(), l.scrollbarHeight(),
                            l.padding(), l.border(), l.margin()
                        );
                        item.pendingLayout = shifted;
                        Size contrib = ContentSize.computeContentSizeContribution(
                            shifted.x() - resInsetLeft, shifted.y() - resInsetTop,
                            shifted.width(), shifted.height(),
                            shifted.contentWidth(), shifted.contentHeight(),
                            item.overflowX, item.overflowY
                        );
                        inflowContentW = FloatMath.f32Max(inflowContentW, contrib.width());
                        inflowContentH = FloatMath.f32Max(inflowContentH, contrib.height());
                    }
                }
            }
        }

        boolean allCollapseThrough = true;
        for (int i = 0; i < items.size(); i++) {
            BlockItem item = items.get(i);
            if (item.position != Position.ABSOLUTE && !item.canBeCollapsedThrough) {
                allCollapseThrough = false;
                break;
            }
        }
        boolean canCollapseThrough = !hasStylesPreventingCollapseThrough && allCollapseThrough;

        CollapsibleMarginSet outTopMargin = ownCollapseStart
            ? firstChildTopMargin
            : CollapsibleMarginSet.fromMargin(FloatMath.resolveOrZero(style.marginTop, parentW));
        CollapsibleMarginSet outBottomMargin = ownCollapseEnd
            ? lastChildBottomMargin
            : CollapsibleMarginSet.fromMargin(FloatMath.resolveOrZero(style.marginBottom, parentW));

        if (inputs.runMode == LayoutInput.RunMode.COMPUTE_SIZE) {
            return new LayoutOutput(
                containerOuterW, containerOuterH, 0.0f, 0.0f,
                Float.NaN, Float.NaN, outTopMargin, outBottomMargin, canCollapseThrough
            );
        }

        for (int i = 0; i < items.size(); i++) {
            BlockItem item = items.get(i);
            if (item.pendingLayout != null) {
                tx.stageUnrounded(item.node, item.pendingLayout);
            }
        }

        float absInsetLeft = resBorder.left() + gutterLeft;
        float absInsetTop = resBorder.top();
        float absAreaW = containerOuterW - (resBorder.horizontalSum() + scrollGutterX);
        float absAreaH = containerOuterH - (resBorder.verticalSum() + scrollGutterY);
        Size absContent = performAbsoluteLayout(tx, items, absAreaW, absAreaH, absInsetLeft, absInsetTop, direction);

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

        return new LayoutOutput(
            containerOuterW,
            containerOuterH,
            FloatMath.f32Max(inflowContentW, absContent.width()),
            FloatMath.f32Max(inflowContentH, absContent.height()),
            Float.NaN,
            Float.NaN,
            outTopMargin,
            outBottomMargin,
            canCollapseThrough
        );
    }

    private static LayoutOutput computeChildSameBfc(LayoutTransaction tx, NodeState child, LayoutInput input) {
        if (input.runMode == LayoutInput.RunMode.PERFORM_HIDDEN_LAYOUT) {
            return LayoutEngine.computeHiddenLayout(tx, child);
        }
        LayoutOutput cached = child.cache.get(input, child.measureEpoch);
        if (cached != null) {
            return cached;
        }
        LayoutOutput output;
        if (child.style.display == Display.NONE) {
            output = LayoutEngine.computeHiddenLayout(tx, child);
        } else if (child.children.isEmpty()) {
            output = LeafLayout.compute(input, child);
        } else if (child.style.display == Display.BLOCK) {
            output = compute(tx, child, input, false);
        } else {
            output = LayoutEngine.performChildLayout(tx, child, input);
        }
        child.cache.store(input, child.measureEpoch, output);
        tx.markCacheWritten(child);
        return output;
    }

    private static ArrayList<BlockItem> generateItemList(NodeState node, float innerW, float innerH) {
        ArrayList<BlockItem> items = new ArrayList<>(node.children.size());
        int order = 0;
        for (int i = 0; i < node.children.size(); i++) {
            NodeState child = node.children.get(i);
            MutableStyle cs = child.style;
            if (cs.display == Display.NONE) {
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

            boolean isScroll = FloatMath.isScrollContainer(cs.overflowX) || FloatMath.isScrollContainer(cs.overflowY);
            boolean isSameBfc = cs.display == Display.BLOCK && !cs.itemIsTable && cs.position != Position.ABSOLUTE && !isScroll;

            items.add(new BlockItem(
                child, order++, cs.itemIsTable, isSameBfc,
                sizeW, sizeH, minW, minH, maxW, maxH,
                cs.overflowX, cs.overflowY, cs.scrollbarWidth,
                cs.position, pad, brd
            ));
        }
        return items;
    }

    private static float determineContentBasedContainerWidth(
        LayoutTransaction tx,
        ArrayList<BlockItem> items,
        AvailableSpace availW,
        Direction parentDirection
    ) {
        float availWOpt = FloatMath.intoOption(availW);
        float maxChildW = 0.0f;
        for (int i = 0; i < items.size(); i++) {
            BlockItem item = items.get(i);
            if (item.position == Position.ABSOLUTE) {
                continue;
            }
            MutableStyle cs = item.node.style;
            float knownW = FloatMath.maybeClamp(item.sizeW, item.minW, item.maxW);
            float knownH = FloatMath.maybeClamp(item.sizeH, item.minH, item.maxH);

            float mLeft = FloatMath.resolveOrZero(cs.marginLeft, availWOpt);
            float mRight = FloatMath.resolveOrZero(cs.marginRight, availWOpt);
            float xMarginSum = mLeft + mRight;

            float w;
            if (FloatMath.isDefined(knownW)) {
                w = knownW;
            } else {
                Direction childDir = cs.direction == Direction.INHERIT ? parentDirection : cs.direction;
                LayoutOutput out = LayoutEngine.performChildLayout(tx, item.node, new LayoutInput(
                    LayoutInput.RunMode.COMPUTE_SIZE,
                    LayoutInput.SizingMode.INHERENT_SIZE,
                    LayoutInput.RequestedAxis.HORIZONTAL,
                    knownW, knownH,
                    Float.NaN, Float.NaN,
                    FloatMath.maybeSub(availW, xMarginSum),
                    AvailableSpace.minContent(),
                    true, true, childDir
                ));
                w = out.width;
            }
            w = FloatMath.f32Max(w, item.pbW) + xMarginSum;
            maxChildW = FloatMath.f32Max(maxChildW, w);
        }
        return maxChildW;
    }

    private static Size performAbsoluteLayout(
        LayoutTransaction tx,
        ArrayList<BlockItem> items,
        float areaW,
        float areaH,
        float areaOffX,
        float areaOffY,
        Direction direction
    ) {
        float absContentW = 0.0f;
        float absContentH = 0.0f;

        for (int i = 0; i < items.size(); i++) {
            BlockItem item = items.get(i);
            if (item.position != Position.ABSOLUTE) {
                continue;
            }
            MutableStyle cs = item.node.style;
            if (cs.display == Display.NONE) {
                continue;
            }

            float ar = cs.aspectRatio;
            float mTop = FloatMath.maybeResolve(cs.marginTop, areaW);
            float mRight = FloatMath.maybeResolve(cs.marginRight, areaW);
            float mBottom = FloatMath.maybeResolve(cs.marginBottom, areaW);
            float mLeft = FloatMath.maybeResolve(cs.marginLeft, areaW);

            Edges pad = FloatMath.resolveEdgesOrZero(cs.paddingTop, cs.paddingRight, cs.paddingBottom, cs.paddingLeft, areaW);
            Edges brd = FloatMath.resolveEdgesOrZero(cs.borderTop, cs.borderRight, cs.borderBottom, cs.borderLeft, areaW);
            float pbW = pad.horizontalSum() + brd.horizontalSum();
            float pbH = pad.verticalSum() + brd.verticalSum();
            boolean contentBox = cs.boxSizing == BoxSizing.CONTENT_BOX;
            float adjW = contentBox ? pbW : 0.0f;
            float adjH = contentBox ? pbH : 0.0f;

            float left = FloatMath.maybeResolve(cs.insetLeft, areaW);
            float right = FloatMath.maybeResolve(cs.insetRight, areaW);
            float top = FloatMath.maybeResolve(cs.insetTop, areaH);
            float bottom = FloatMath.maybeResolve(cs.insetBottom, areaH);

            float rw = FloatMath.maybeResolve(cs.width, areaW);
            float rh = FloatMath.maybeResolve(cs.height, areaH);
            float styleW = FloatMath.maybeAdd(FloatMath.applyAspectRatioWidth(rw, rh, ar), adjW);
            float styleH = FloatMath.maybeAdd(FloatMath.applyAspectRatioHeight(rw, rh, ar), adjH);

            float rminW = FloatMath.maybeResolve(cs.minWidth, areaW);
            float rminH = FloatMath.maybeResolve(cs.minHeight, areaH);
            float minW = FloatMath.maybeMax(FloatMath.or(FloatMath.maybeAdd(FloatMath.applyAspectRatioWidth(rminW, rminH, ar), adjW), pbW), pbW);
            float minH = FloatMath.maybeMax(FloatMath.or(FloatMath.maybeAdd(FloatMath.applyAspectRatioHeight(rminW, rminH, ar), adjH), pbH), pbH);

            float rmaxW = FloatMath.maybeResolve(cs.maxWidth, areaW);
            float rmaxH = FloatMath.maybeResolve(cs.maxHeight, areaH);
            float maxW = FloatMath.maybeAdd(FloatMath.applyAspectRatioWidth(rmaxW, rmaxH, ar), adjW);
            float maxH = FloatMath.maybeAdd(FloatMath.applyAspectRatioHeight(rmaxW, rmaxH, ar), adjH);

            float knownW = FloatMath.maybeClamp(styleW, minW, maxW);
            float knownH = FloatMath.maybeClamp(styleH, minH, maxH);

            if (Float.isNaN(knownW) && FloatMath.isDefined(left) && FloatMath.isDefined(right)) {
                float raw = FloatMath.maybeSub(FloatMath.maybeSub(areaW, mLeft), mRight) - left - right;
                knownW = FloatMath.f32Max(raw, 0.0f);
                knownW = FloatMath.maybeClamp(FloatMath.applyAspectRatioWidth(knownW, knownH, ar), minW, maxW);
                knownH = FloatMath.maybeClamp(FloatMath.applyAspectRatioHeight(knownW, knownH, ar), minH, maxH);
            }
            if (Float.isNaN(knownH) && FloatMath.isDefined(top) && FloatMath.isDefined(bottom)) {
                float raw = FloatMath.maybeSub(FloatMath.maybeSub(areaH, mTop), mBottom) - top - bottom;
                knownH = FloatMath.f32Max(raw, 0.0f);
                knownW = FloatMath.maybeClamp(FloatMath.applyAspectRatioWidth(knownW, knownH, ar), minW, maxW);
                knownH = FloatMath.maybeClamp(FloatMath.applyAspectRatioHeight(knownW, knownH, ar), minH, maxH);
            }

            AvailableSpace availW = AvailableSpace.available(FloatMath.maybeClamp(areaW, minW, maxW));
            AvailableSpace availH = AvailableSpace.available(FloatMath.maybeClamp(areaH, minH, maxH));
            Direction childDir = cs.direction == Direction.INHERIT ? direction : cs.direction;

            LayoutOutput measured = LayoutEngine.performChildLayout(tx, item.node, new LayoutInput(
                LayoutInput.RunMode.COMPUTE_SIZE,
                LayoutInput.SizingMode.INHERENT_SIZE,
                LayoutInput.RequestedAxis.BOTH,
                knownW, knownH, areaW, areaH, availW, availH, false, false, childDir
            ));
            float finalW = FloatMath.maybeClamp(FloatMath.unwrapOr(knownW, measured.width), minW, maxW);
            float finalH = FloatMath.maybeClamp(FloatMath.unwrapOr(knownH, measured.height), minH, maxH);

            LayoutOutput out = LayoutEngine.performChildLayout(tx, item.node, new LayoutInput(
                LayoutInput.RunMode.PERFORM_LAYOUT,
                LayoutInput.SizingMode.INHERENT_SIZE,
                LayoutInput.RequestedAxis.BOTH,
                finalW, finalH, areaW, areaH, availW, availH, false, false, childDir
            ));

            float nonAutoL = FloatMath.isDefined(left) ? FloatMath.unwrapOr(mLeft, 0.0f) : 0.0f;
            float nonAutoR = FloatMath.isDefined(right) ? FloatMath.unwrapOr(mRight, 0.0f) : 0.0f;
            float nonAutoT = FloatMath.isDefined(top) ? FloatMath.unwrapOr(mTop, 0.0f) : 0.0f;
            float nonAutoB = FloatMath.isDefined(bottom) ? FloatMath.unwrapOr(mBottom, 0.0f) : 0.0f;

            float autoSpaceX = FloatMath.isDefined(right) ? (areaW - right - FloatMath.unwrapOr(left, 0.0f)) : finalW;
            float autoSpaceY = FloatMath.isDefined(bottom) ? (areaH - bottom - FloatMath.unwrapOr(top, 0.0f)) : finalH;
            float freeW = autoSpaceX - finalW - (nonAutoL + nonAutoR);
            float freeH = autoSpaceY - finalH - (nonAutoT + nonAutoB);

            int autoCountW = (Float.isNaN(mLeft) ? 1 : 0) + (Float.isNaN(mRight) ? 1 : 0);
            float autoMarginW;
            if (autoCountW == 2 && (Float.isNaN(styleW) || styleW >= freeW)) {
                autoMarginW = 0.0f;
            } else if (autoCountW > 0) {
                autoMarginW = freeW / autoCountW;
            } else {
                autoMarginW = 0.0f;
            }

            int autoCountH = (Float.isNaN(mTop) ? 1 : 0) + (Float.isNaN(mBottom) ? 1 : 0);
            float autoMarginH;
            if (autoCountH == 2 && (Float.isNaN(styleH) || styleH >= freeH)) {
                autoMarginH = 0.0f;
            } else if (autoCountH > 0) {
                autoMarginH = freeH / autoCountH;
            } else {
                autoMarginH = 0.0f;
            }

            Edges resolvedMargin = new Edges(
                FloatMath.unwrapOr(mTop, autoMarginH),
                FloatMath.unwrapOr(mRight, autoMarginW),
                FloatMath.unwrapOr(mBottom, autoMarginH),
                FloatMath.unwrapOr(mLeft, autoMarginW)
            );

            float xOffset;
            if (FloatMath.isDefined(left) && FloatMath.isDefined(right)) {
                xOffset = direction == Direction.RTL
                    ? (areaW - finalW - right - resolvedMargin.right())
                    : (left + resolvedMargin.left());
            } else if (FloatMath.isDefined(left)) {
                xOffset = left + resolvedMargin.left();
            } else if (FloatMath.isDefined(right)) {
                xOffset = areaW - finalW - right - resolvedMargin.right();
            } else {
                xOffset = direction == Direction.RTL
                    ? (item.staticX - finalW - resolvedMargin.right() - areaOffX)
                    : (item.staticX + resolvedMargin.left() - areaOffX);
            }

            float locX = xOffset + areaOffX;
            float locY;
            if (FloatMath.isDefined(top)) {
                locY = top + resolvedMargin.top() + areaOffY;
            } else if (FloatMath.isDefined(bottom)) {
                locY = areaH - finalH - bottom - resolvedMargin.bottom() + areaOffY;
            } else {
                locY = item.staticY + resolvedMargin.top();
            }

            float scrollW = item.overflowY == Overflow.SCROLL ? item.scrollbarWidth : 0.0f;
            float scrollH = item.overflowX == Overflow.SCROLL ? item.scrollbarWidth : 0.0f;

            tx.stageUnrounded(item.node, new Layout(
                item.order, locX, locY, finalW, finalH,
                out.contentWidth, out.contentHeight, scrollW, scrollH,
                pad, brd, resolvedMargin
            ));

            Size contrib = ContentSize.computeContentSizeContribution(
                locX - areaOffX, locY - areaOffY, finalW, finalH,
                out.contentWidth, out.contentHeight, item.overflowX, item.overflowY
            );
            absContentW = FloatMath.f32Max(absContentW, contrib.width());
            absContentH = FloatMath.f32Max(absContentH, contrib.height());
        }
        return new Size(absContentW, absContentH);
    }
}
