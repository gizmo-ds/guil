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
        final boolean isInSameBfc;
        final float sizeW, sizeH;
        final float minW, minH;
        final float maxW, maxH;
        final Edges padding;
        final Edges border;
        final float pbW;

        float staticY;
        boolean canBeCollapsedThrough;
        Layout pendingLayout;

        BlockItem(NodeState node, int order, float innerW, float innerH) {
            MutableStyle cs = node.style;
            this.node = node;
            this.order = order;
            float ar = cs.aspectRatio;
            this.padding = FloatMath.resolveEdgesOrZero(cs.paddingTop, cs.paddingRight, cs.paddingBottom, cs.paddingLeft, innerW);
            this.border = FloatMath.resolveEdgesOrZero(cs.borderTop, cs.borderRight, cs.borderBottom, cs.borderLeft, innerW);
            this.pbW = padding.horizontalSum() + border.horizontalSum();
            float pbH = padding.verticalSum() + border.verticalSum();
            boolean contentBox = cs.boxSizing == BoxSizing.CONTENT_BOX;
            float adjW = contentBox ? pbW : 0.0f;
            float adjH = contentBox ? pbH : 0.0f;

            float rw = FloatMath.maybeResolve(cs.width, innerW);
            float rh = FloatMath.maybeResolve(cs.height, innerH);
            this.sizeW = FloatMath.arAddW(rw, rh, ar, adjW);
            this.sizeH = FloatMath.arAddH(rw, rh, ar, adjH);

            float rminW = FloatMath.maybeResolve(cs.minWidth, innerW);
            float rminH = FloatMath.maybeResolve(cs.minHeight, innerH);
            this.minW = FloatMath.arAddW(rminW, rminH, ar, adjW);
            this.minH = FloatMath.arAddH(rminW, rminH, ar, adjH);

            float rmaxW = FloatMath.maybeResolve(cs.maxWidth, innerW);
            float rmaxH = FloatMath.maybeResolve(cs.maxHeight, innerH);
            this.maxW = FloatMath.arAddW(rmaxW, rmaxH, ar, adjW);
            this.maxH = FloatMath.arAddH(rmaxW, rmaxH, ar, adjH);

            boolean isScroll = FloatMath.isScrollContainer(cs.overflowX) || FloatMath.isScrollContainer(cs.overflowY);
            this.isInSameBfc = cs.display == Display.BLOCK && !cs.itemIsTable && cs.position != Position.ABSOLUTE && !isScroll;
        }
    }

    public static LayoutOutput compute(LayoutTransaction tx, NodeState node, LayoutInput inputs, boolean isBfcRoot) {
        MutableStyle style = node.style;
        float parentW = inputs.parentWidth;
        float parentH = inputs.parentHeight;
        float ar = style.aspectRatio;
        Direction direction = inputs.resolvedDirection;

        boolean isScrollContainer = FloatMath.isScrollContainer(style.overflowX) || FloatMath.isScrollContainer(style.overflowY);
        Edges padding = FloatMath.resolveEdgesOrZero(style.paddingTop, style.paddingRight, style.paddingBottom, style.paddingLeft, parentW);
        Edges border = FloatMath.resolveEdgesOrZero(style.borderTop, style.borderRight, style.borderBottom, style.borderLeft, parentW);
        float pbW = padding.horizontalSum() + border.horizontalSum();
        float pbH = padding.verticalSum() + border.verticalSum();
        boolean contentBox = style.boxSizing == BoxSizing.CONTENT_BOX;
        float adjW = contentBox ? pbW : 0.0f;
        float adjH = contentBox ? pbH : 0.0f;

        float rawW = FloatMath.maybeResolve(style.width, parentW);
        float rawH = FloatMath.maybeResolve(style.height, parentH);
        float sizeW = FloatMath.arAddW(rawW, rawH, ar, adjW);
        float sizeH = FloatMath.arAddH(rawW, rawH, ar, adjH);

        float rawMinW = FloatMath.maybeResolve(style.minWidth, parentW);
        float rawMinH = FloatMath.maybeResolve(style.minHeight, parentH);
        float minW = FloatMath.arAddW(rawMinW, rawMinH, ar, adjW);
        float minH = FloatMath.arAddH(rawMinW, rawMinH, ar, adjH);

        float rawMaxW = FloatMath.maybeResolve(style.maxWidth, parentW);
        float rawMaxH = FloatMath.maybeResolve(style.maxHeight, parentH);
        float maxW = FloatMath.arAddW(rawMaxW, rawMaxH, ar, adjW);
        float maxH = FloatMath.arAddH(rawMaxW, rawMaxH, ar, adjH);

        float clampedStyleW = inputs.sizingMode == LayoutInput.SIZE_INHERENT ? FloatMath.maybeClamp(sizeW, minW, maxW) : Float.NaN;
        float clampedStyleH = inputs.sizingMode == LayoutInput.SIZE_INHERENT ? FloatMath.maybeClamp(sizeH, minH, maxH) : Float.NaN;

        float minMaxDefW = (FloatMath.isDefined(minW) && FloatMath.isDefined(maxW) && maxW <= minW) ? minW : Float.NaN;
        float minMaxDefH = (FloatMath.isDefined(minH) && FloatMath.isDefined(maxH) && maxH <= minH) ? minH : Float.NaN;

        float incomingKnownW = FloatMath.maybeMax(FloatMath.or(FloatMath.or(inputs.knownWidth, minMaxDefW), clampedStyleW), pbW);
        float incomingKnownH = FloatMath.maybeMax(FloatMath.or(FloatMath.or(inputs.knownHeight, minMaxDefH), clampedStyleH), pbH);

        if (inputs.runMode == LayoutInput.RUN_COMPUTE_SIZE) {
            if (FloatMath.isDefined(incomingKnownW) && FloatMath.isDefined(incomingKnownH)) {
                return LayoutOutput.fromOuterSize(incomingKnownW, incomingKnownH);
            }
            if (inputs.axis == LayoutInput.AXIS_HORIZONTAL && FloatMath.isDefined(incomingKnownW)) {
                return LayoutOutput.fromOuterSize(incomingKnownW, 0.0f);
            }
        }

        boolean effectiveBfcRoot = isBfcRoot || isScrollContainer;
        float scrollGutterX = style.overflowY == Overflow.SCROLL ? style.scrollbarWidth : 0.0f;
        float scrollGutterY = style.overflowX == Overflow.SCROLL ? style.scrollbarWidth : 0.0f;
        float gutterLeft = direction == Direction.RTL ? scrollGutterX : 0.0f;
        float gutterRight = direction == Direction.LTR ? scrollGutterX : 0.0f;

        float insetTop = padding.top() + border.top();
        float insetRight = padding.right() + border.right() + gutterRight;
        float insetBottom = padding.bottom() + border.bottom() + scrollGutterY;
        float insetLeft = padding.left() + border.left() + gutterLeft;

        float knownW = FloatMath.or(incomingKnownW, FloatMath.maybeClamp(FloatMath.applyAspectRatioWidth(incomingKnownW, incomingKnownH, ar), minW, maxW));
        float knownH = FloatMath.or(incomingKnownH, FloatMath.maybeClamp(FloatMath.applyAspectRatioHeight(incomingKnownW, incomingKnownH, ar), minH, maxH));

        boolean heightMeasuredFromContent = FloatMath.isDefined(inputs.knownHeight) && !inputs.knownHeightIsDefinite;
        float containerContentW = FloatMath.maybeSub(knownW, insetLeft + insetRight);
        float containerContentH = heightMeasuredFromContent ? Float.NaN : FloatMath.maybeSub(knownH, insetTop + insetBottom);

        // Whether a child's margins could collapse through each block-axis edge of this box
        boolean childrenAdjoinTop = inputs.verticalMarginTopCollapsible
            && !isScrollContainer && style.position == Position.RELATIVE
            && padding.top() == 0.0f && border.top() == 0.0f;
        boolean childrenAdjoinBottom = inputs.verticalMarginBottomCollapsible
            && !isScrollContainer && style.position == Position.RELATIVE
            && padding.bottom() == 0.0f && border.bottom() == 0.0f;
        boolean ownCollapseStart = childrenAdjoinTop;
        boolean ownCollapseEnd = childrenAdjoinBottom && Float.isNaN(sizeH);

        boolean preventsCollapse =
            style.display != Display.BLOCK || effectiveBfcRoot || isScrollContainer
                || style.position == Position.ABSOLUTE
                || padding.top() > 0.0f || padding.bottom() > 0.0f
                || border.top() > 0.0f || border.bottom() > 0.0f
                || (FloatMath.isDefined(sizeH) && sizeH > 0.0f)
                || (FloatMath.isDefined(minH) && minH > 0.0f);

        ArrayList<BlockItem> items = new ArrayList<>(node.children.size());
        int itemOrder = 0;
        for (NodeState child : node.children) {
            if (child.style.display != Display.NONE) {
                items.add(new BlockItem(child, itemOrder++, containerContentW, containerContentH));
            }
        }

        float containerOuterW;
        if (FloatMath.isDefined(knownW)) {
            containerOuterW = knownW;
        } else {
            AvailableSpace availW = FloatMath.maybeSub(inputs.availableWidth, insetLeft + insetRight);
            float intrinsicW = determineContentBasedContainerWidth(tx, items, availW, direction) + (insetLeft + insetRight);
            containerOuterW = FloatMath.maybeMax(FloatMath.maybeClamp(intrinsicW, minW, maxW), pbW);
        }

        if (inputs.runMode == LayoutInput.RUN_COMPUTE_SIZE) {
            if (FloatMath.isDefined(knownH)) {
                return LayoutOutput.fromOuterSize(containerOuterW, knownH);
            }
            if (inputs.axis == LayoutInput.AXIS_HORIZONTAL) {
                return LayoutOutput.fromOuterSize(containerOuterW, 0.0f);
            }
        }

        float containerPctResH = heightMeasuredFromContent ? Float.NaN
            : FloatMath.or(knownH, FloatMath.or(FloatMath.maybeMax(sizeH, minH), minH));

        Edges resPadding = FloatMath.resolveEdgesOrZero(style.paddingTop, style.paddingRight, style.paddingBottom, style.paddingLeft, containerOuterW);
        Edges resBorder = FloatMath.resolveEdgesOrZero(style.borderTop, style.borderRight, style.borderBottom, style.borderLeft, containerOuterW);
        float resInsetTop = resPadding.top() + resBorder.top();
        float resInsetRight = resPadding.right() + resBorder.right() + gutterRight;
        float resInsetBottom = resPadding.bottom() + resBorder.bottom() + scrollGutterY;
        float resInsetLeft = resPadding.left() + resBorder.left() + gutterLeft;

        float containerInnerW = containerOuterW - (resInsetLeft + resInsetRight);
        float parentPctH = FloatMath.maybeSub(containerPctResH, resInsetTop + resInsetBottom);
        float relativeInsetHeight = FloatMath.maybeMax(FloatMath.maybeSub(knownH, resInsetTop + resInsetBottom), 0.0f);

        float inflowContentW = 0.0f;
        float inflowContentH = 0.0f;
        float committedY = resInsetTop;
        float yForAbsolute = resInsetTop;
        CollapsibleMarginSet firstChildTopMargin = CollapsibleMarginSet.ZERO;
        CollapsibleMarginSet activeMargin = CollapsibleMarginSet.ZERO;
        boolean collapsingWithFirst = true;

        for (BlockItem item : items) {
            MutableStyle cs = item.node.style;
            if (cs.position == Position.ABSOLUTE) {
                item.staticY = yForAbsolute;
                continue;
            }

            float mTop = FloatMath.maybeResolve(cs.marginTop, containerOuterW);
            float mRight = FloatMath.maybeResolve(cs.marginRight, containerOuterW);
            float mBottom = FloatMath.maybeResolve(cs.marginBottom, containerOuterW);
            float mLeft = FloatMath.maybeResolve(cs.marginLeft, containerOuterW);

            float nonAutoMTop = FloatMath.or(mTop, 0.0f);
            float stretchWidth = containerInnerW - (FloatMath.or(mLeft, 0.0f) + FloatMath.or(mRight, 0.0f));
            float yMarginOffset = (!item.isInSameBfc && (!collapsingWithFirst || !ownCollapseStart))
                ? activeMargin.collapseWithMargin(nonAutoMTop).resolve() : 0.0f;

            Align justifySelf = cs.justifySelf == Align.AUTO ? style.justifyItems : cs.justifySelf;
            boolean stretch = Alignment.usesStretchSize(justifySelf);
            Direction childDir = cs.direction == Direction.INHERIT ? direction : cs.direction;
            float childKnownW;
            float childKnownH;
            if (cs.itemIsTable && justifySelf != Align.STRETCH) {
                // Tables resolve their own sizes unless stretched
                childKnownW = Float.NaN;
                childKnownH = Float.NaN;
            } else {
                childKnownW = FloatMath.maybeClamp(
                    FloatMath.or(FloatMath.or(item.sizeW, resolveKeywordWidth(
                        tx, item, justifySelf, stretchWidth, containerInnerW, parentPctH, childDir)), stretchWidth),
                    item.minW, item.maxW);
                childKnownH = cs.itemIsTable ? Float.NaN
                    : FloatMath.maybeClamp(FloatMath.or(item.sizeH, resolveStretchHeight(
                        cs, parentPctH, nonAutoMTop, FloatMath.or(mBottom, 0.0f),
                        childrenAdjoinTop, childrenAdjoinBottom)), item.minH, item.maxH);
            }
            LayoutInput childInput = new LayoutInput(
                inputs.runMode, LayoutInput.SIZE_INHERENT, LayoutInput.AXIS_BOTH,
                childKnownW, childKnownH, containerInnerW, parentPctH,
                AvailableSpace.available(stretchWidth), AvailableSpace.maxContent(),
                item.isInSameBfc, item.isInSameBfc, childDir
            );
            LayoutOutput itemOut = LayoutEngine.performChildLayout(tx, item.node, childInput, !item.isInSameBfc);

            CollapsibleMarginSet topMarginSet = itemOut.topMargin.collapseWithMargin(nonAutoMTop);
            CollapsibleMarginSet bottomMarginSet = itemOut.bottomMargin.collapseWithMargin(FloatMath.or(mBottom, 0.0f));

            float freeX = FloatMath.f32Max(0.0f, stretchWidth - itemOut.width);
            int autoXCount = (Float.isNaN(mLeft) ? 1 : 0) + (Float.isNaN(mRight) ? 1 : 0);
            float autoXMargin = autoXCount > 0 ? freeX / autoXCount : 0.0f;
            Edges resolvedMargin = new Edges(
                topMarginSet.resolve(),
                FloatMath.or(mRight, autoXMargin),
                bottomMarginSet.resolve(),
                FloatMath.or(mLeft, autoXMargin)
            );

            float insetL = FloatMath.maybeResolve(cs.insetLeft, containerInnerW);
            float insetR = FloatMath.maybeResolve(cs.insetRight, containerInnerW);
            float insetT = FloatMath.maybeResolve(cs.insetTop, relativeInsetHeight);
            float insetB = FloatMath.maybeResolve(cs.insetBottom, relativeInsetHeight);
            float insetOffX = direction == Direction.RTL
                ? FloatMath.or(FloatMath.or(-insetR, insetL), 0.0f)
                : FloatMath.or(FloatMath.or(insetL, -insetR), 0.0f);
            float insetOffY = FloatMath.or(FloatMath.or(insetT, -insetB), 0.0f);

            if (item.isInSameBfc && (!collapsingWithFirst || !ownCollapseStart)) {
                yMarginOffset = activeMargin.collapseWithMargin(resolvedMargin.top()).resolve();
            }

            item.canBeCollapsedThrough = itemOut.marginsCanCollapseThrough;
            float locX = direction == Direction.LTR
                ? (resInsetLeft + resolvedMargin.left() + insetOffX)
                : (containerOuterW - resInsetRight - itemOut.width - resolvedMargin.right() + insetOffX);
            float locY = committedY + yMarginOffset + insetOffY;

            float itemOuterW = itemOut.width + resolvedMargin.horizontalSum();
            if (!stretch && autoXCount == 0) {
                Align alignment = Alignment.resolveSelfRelative(justifySelf, childDir, direction, true);
                locX = resInsetLeft + resolvedMargin.left() + insetOffX
                    + Alignment.selfAlignmentOffset(alignment, containerInnerW - itemOuterW, direction == Direction.RTL);
            } else if (stretch && itemOuterW < containerInnerW) {
                float freeSpaceX = containerInnerW - itemOuterW;
                TextAlign ta = style.textAlign;
                if (ta == TextAlign.LEGACY_LEFT) {
                    if (direction == Direction.RTL) locX -= freeSpaceX;
                } else if (ta == TextAlign.LEGACY_RIGHT) {
                    if (direction == Direction.LTR) locX += freeSpaceX;
                } else if (ta == TextAlign.LEGACY_CENTER) {
                    locX += direction == Direction.LTR ? freeSpaceX / 2.0f : -freeSpaceX / 2.0f;
                }
            }

            float scrollW = cs.overflowY == Overflow.SCROLL ? cs.scrollbarWidth : 0.0f;
            float scrollH = cs.overflowX == Overflow.SCROLL ? cs.scrollbarWidth : 0.0f;
            item.pendingLayout = new Layout(
                item.order, locX, locY, itemOut.width, itemOut.height,
                itemOut.contentWidth, itemOut.contentHeight, scrollW, scrollH,
                item.padding, item.border, resolvedMargin
            );

            Size contrib = FloatMath.computeContentSizeContribution(
                locX - resInsetLeft, locY - resInsetTop,
                itemOut.width, itemOut.height, itemOut.contentWidth, itemOut.contentHeight,
                cs.overflowX, cs.overflowY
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
        committedY += resInsetBottom + (ownCollapseEnd ? 0.0f : lastChildBottomMargin.resolve());
        float intrinsicOuterH = FloatMath.f32Max(0.0f, committedY);
        float containerOuterH = FloatMath.maybeMax(FloatMath.or(knownH, FloatMath.maybeClamp(intrinsicOuterH, minH, maxH)), pbH);

        if (style.alignContent != Justify.AUTO) {
            boolean anyInFlow = false;
            for (BlockItem item : items) {
                if (item.pendingLayout != null) { anyInFlow = true; break; }
            }
            if (anyInFlow) {
                float freeSpace = containerOuterH - intrinsicOuterH;
                Justify kw = Alignment.applyAlignmentFallback(freeSpace, 1, style.alignContent);
                float groupOffset = Alignment.computeAlignmentOffset(freeSpace, 1, 0.0f, kw, false, true);
                inflowContentW = 0.0f;
                inflowContentH = 0.0f;
                for (BlockItem item : items) {
                    Layout l = item.pendingLayout;
                    if (l != null) {
                        Layout shifted = new Layout(
                            l.order(), l.x(), l.y() + groupOffset, l.width(), l.height(),
                            l.contentWidth(), l.contentHeight(), l.scrollbarWidth(), l.scrollbarHeight(),
                            l.padding(), l.border(), l.margin()
                        );
                        item.pendingLayout = shifted;
                        MutableStyle cs = item.node.style;
                        Size contrib = FloatMath.computeContentSizeContribution(
                            shifted.x() - resInsetLeft, shifted.y() - resInsetTop,
                            shifted.width(), shifted.height(), shifted.contentWidth(), shifted.contentHeight(),
                            cs.overflowX, cs.overflowY
                        );
                        inflowContentW = FloatMath.f32Max(inflowContentW, contrib.width());
                        inflowContentH = FloatMath.f32Max(inflowContentH, contrib.height());
                    }
                }
            }
        }

        boolean allCollapseThrough = true;
        for (BlockItem item : items) {
            if (item.node.style.position != Position.ABSOLUTE && !item.canBeCollapsedThrough) {
                allCollapseThrough = false;
                break;
            }
        }
        boolean canCollapseThrough = !preventsCollapse && allCollapseThrough;

        CollapsibleMarginSet outTopMargin = ownCollapseStart
            ? firstChildTopMargin : CollapsibleMarginSet.fromMargin(FloatMath.resolveOrZero(style.marginTop, parentW));
        CollapsibleMarginSet outBottomMargin = ownCollapseEnd
            ? lastChildBottomMargin : CollapsibleMarginSet.fromMargin(FloatMath.resolveOrZero(style.marginBottom, parentW));

        if (inputs.runMode == LayoutInput.RUN_COMPUTE_SIZE) {
            return new LayoutOutput(
                containerOuterW, containerOuterH, 0.0f, 0.0f,
                Float.NaN, outTopMargin, outBottomMargin, canCollapseThrough
            );
        }

        for (BlockItem item : items) {
            if (item.pendingLayout != null) {
                tx.stageUnrounded(item.node, item.pendingLayout);
            }
        }

        float absAreaW = containerOuterW - (resBorder.horizontalSum() + scrollGutterX);
        float absAreaH = containerOuterH - (resBorder.verticalSum() + scrollGutterY);
        Size absContent = performAbsoluteLayout(tx, items, absAreaW, absAreaH, resBorder.left() + gutterLeft,
            resBorder.top(), resInsetLeft, containerInnerW, style.justifyItems, direction);

        LayoutEngine.stageHiddenChildren(tx, node);

        return new LayoutOutput(
            containerOuterW, containerOuterH,
            FloatMath.f32Max(inflowContentW, absContent.width()),
            FloatMath.f32Max(inflowContentH, absContent.height()),
            Float.NaN, outTopMargin, outBottomMargin, canCollapseThrough
        );
    }

    /**
     * Resolve the known width contributed by a sizing keyword on an in-flow block-level item, either
     * directly ({@code stretch}) or by measuring the item under the keyword's available space.
     * Returns {@code NaN} when the width style is not a resolvable sizing keyword.
     */
    private static float resolveKeywordWidth(
        LayoutTransaction tx, BlockItem item, Align justifySelf, float stretchWidth,
        float containerInnerWidth, float containerPercentResolutionHeight, Direction childDir
    ) {
        MutableStyle cs = item.node.style;
        Length widthStyle = cs.width;
        // The automatic width of a box whose justify-self is neither normal nor stretch behaves as fit-content
        if (widthStyle.isAuto() && justifySelf != Align.AUTO && justifySelf != Align.STRETCH) {
            widthStyle = Length.fitContent();
        }
        if (widthStyle.kind() == Length.Kind.STRETCH) {
            return stretchWidth;
        }
        AvailableSpace space = SizingKeywords.measureSpace(widthStyle, stretchWidth, containerInnerWidth);
        if (space == null) {
            return Float.NaN;
        }
        return LayoutEngine.performChildLayout(tx, item.node, new LayoutInput(
            LayoutInput.RUN_COMPUTE_SIZE, LayoutInput.SIZE_INHERENT, LayoutInput.AXIS_HORIZONTAL,
            Float.NaN, Float.NaN, containerInnerWidth, containerPercentResolutionHeight,
            space, AvailableSpace.maxContent(),
            item.isInSameBfc, item.isInSameBfc, childDir
        )).width;
    }

    /**
     * Resolve a {@code height: stretch} item's height against the container's inner height. A block-axis
     * margin that could collapse through the corresponding edge of the containing block is treated as zero.
     */
    private static float resolveStretchHeight(
        MutableStyle cs, float containerInnerHeight, float marginTop, float marginBottom,
        boolean childrenAdjoinTop, boolean childrenAdjoinBottom
    ) {
        if (cs.height.kind() != Length.Kind.STRETCH) {
            return Float.NaN;
        }
        if (Float.isNaN(containerInnerHeight)) {
            return Float.NaN;
        }
        float height = containerInnerHeight;
        if (!childrenAdjoinTop) {
            height -= marginTop;
        }
        if (!childrenAdjoinBottom) {
            height -= marginBottom;
        }
        return height;
    }

    private static float determineContentBasedContainerWidth(
        LayoutTransaction tx, ArrayList<BlockItem> items, AvailableSpace availW, Direction parentDirection
    ) {
        float availWOpt = FloatMath.intoOption(availW);
        float maxChildW = 0.0f;
        for (BlockItem item : items) {
            MutableStyle cs = item.node.style;
            if (cs.position == Position.ABSOLUTE) continue;
            float knownW = FloatMath.maybeClamp(item.sizeW, item.minW, item.maxW);
            float knownH = FloatMath.maybeClamp(item.sizeH, item.minH, item.maxH);
            float xMarginSum = FloatMath.resolveOrZero(cs.marginLeft, availWOpt) + FloatMath.resolveOrZero(cs.marginRight, availWOpt);
            float w = knownW;
            if (Float.isNaN(w)) {
                Direction childDir = cs.direction == Direction.INHERIT ? parentDirection : cs.direction;
                AvailableSpace itemAvailableWidth = FloatMath.maybeSub(availW, xMarginSum);
                // A sizing keyword resolves by measuring the item under the corresponding
                // available space constraint instead of the space left by its margins.
                AvailableSpace keywordSpace = SizingKeywords.measureSpace(cs.width, Float.NaN, Float.NaN);
                if (keywordSpace != null) {
                    itemAvailableWidth = keywordSpace;
                }
                w = LayoutEngine.performChildLayout(tx, item.node, new LayoutInput(
                    LayoutInput.RUN_COMPUTE_SIZE, LayoutInput.SIZE_INHERENT, LayoutInput.AXIS_HORIZONTAL,
                    knownW, knownH, Float.NaN, Float.NaN,
                    itemAvailableWidth, AvailableSpace.minContent(),
                    true, true, childDir
                )).width;
            }
            maxChildW = FloatMath.f32Max(maxChildW, FloatMath.f32Max(w, item.pbW) + xMarginSum);
        }
        return maxChildW;
    }

    private static Size performAbsoluteLayout(
        LayoutTransaction tx, ArrayList<BlockItem> items,
        float areaW, float areaH, float areaOffX, float areaOffY,
        float contentLeft, float contentWidth, Align justifyItems, Direction direction
    ) {
        float absContentW = 0.0f;
        float absContentH = 0.0f;
        Edges[] padBrd = new Edges[2];
        float[] m = new float[12];

        for (BlockItem item : items) {
            MutableStyle cs = item.node.style;
            if (cs.position != Position.ABSOLUTE || cs.display == Display.NONE) continue;

            Direction childDir = cs.direction == Direction.INHERIT ? direction : cs.direction;
            Align justifySelf = Alignment.resolveSelfRelative(cs.justifySelf, childDir, direction, true);
            Align alignSelf = Alignment.resolveSelfRelative(cs.alignSelf, childDir, direction, false);
            LayoutOutput out = LayoutEngine.layoutAbsolute(
                tx, item.node, childDir, areaW, areaH, areaW, areaH, areaW, areaH, padBrd, m
            );
            Edges pad = padBrd[0], brd = padBrd[1];
            float mTop = m[0], mRight = m[1], mBottom = m[2], mLeft = m[3];
            float left = m[4], right = m[5], top = m[6], bottom = m[7];
            float styleW = m[8], styleH = m[9], finalW = m[10], finalH = m[11];

            float autoMarginW = absAutoMargin(mLeft, mRight, left, right, areaW, finalW, styleW);
            float autoMarginH = absAutoMargin(mTop, mBottom, top, bottom, areaH, finalH, styleH);
            Edges resolvedMargin = new Edges(
                FloatMath.or(mTop, autoMarginH), FloatMath.or(mRight, autoMarginW),
                FloatMath.or(mBottom, autoMarginH), FloatMath.or(mLeft, autoMarginW)
            );

            float xOffset;
            if (FloatMath.isDefined(left) && FloatMath.isDefined(right)) {
                float free = areaW - left - right - finalW - resolvedMargin.horizontalSum();
                Align alignment = Float.isNaN(mLeft) || Float.isNaN(mRight) ? Align.AUTO : justifySelf;
                xOffset = left + resolvedMargin.left() + Alignment.selfAlignmentOffset(alignment, free, direction == Direction.RTL);
            } else if (FloatMath.isDefined(left)) {
                xOffset = left + resolvedMargin.left();
            } else if (FloatMath.isDefined(right)) {
                xOffset = areaW - finalW - right - resolvedMargin.right();
            } else {
                Align alignment = justifySelf == Align.AUTO
                    ? Alignment.resolveSelfRelative(justifyItems, childDir, direction, true) : justifySelf;
                xOffset = contentLeft - areaOffX + resolvedMargin.left() + Alignment.selfAlignmentOffset(
                    alignment, contentWidth - finalW - resolvedMargin.horizontalSum(), direction == Direction.RTL);
            }

            float locX = xOffset + areaOffX;
            float locY;
            if (FloatMath.isDefined(top)) {
                locY = top + resolvedMargin.top() + areaOffY;
                if (FloatMath.isDefined(bottom) && !Float.isNaN(mTop) && !Float.isNaN(mBottom)) {
                    locY += Alignment.selfAlignmentOffset(alignSelf,
                        areaH - top - bottom - finalH - resolvedMargin.verticalSum(), false);
                }
            } else if (FloatMath.isDefined(bottom)) {
                locY = areaH - finalH - bottom - resolvedMargin.bottom() + areaOffY;
            } else {
                locY = item.staticY + resolvedMargin.top() + Alignment.selfAlignmentOffset(
                    alignSelf, -finalH - resolvedMargin.verticalSum(), false);
            }

            float scrollW = cs.overflowY == Overflow.SCROLL ? cs.scrollbarWidth : 0.0f;
            float scrollH = cs.overflowX == Overflow.SCROLL ? cs.scrollbarWidth : 0.0f;

            tx.stageUnrounded(item.node, new Layout(
                item.order, locX, locY, finalW, finalH,
                out.contentWidth, out.contentHeight, scrollW, scrollH, pad, brd, resolvedMargin
            ));

            Size contrib = FloatMath.computeContentSizeContribution(
                locX - areaOffX, locY - areaOffY, finalW, finalH,
                out.contentWidth, out.contentHeight, cs.overflowX, cs.overflowY
            );
            absContentW = FloatMath.f32Max(absContentW, contrib.width());
            absContentH = FloatMath.f32Max(absContentH, contrib.height());
        }
        return new Size(absContentW, absContentH);
    }

    private static float absAutoMargin(
        float mStart, float mEnd, float insetStart, float insetEnd,
        float area, float finalDim, float styleDim
    ) {
        float nonAuto = (FloatMath.isDefined(insetStart) ? FloatMath.or(mStart, 0.0f) : 0.0f)
            + (FloatMath.isDefined(insetEnd) ? FloatMath.or(mEnd, 0.0f) : 0.0f);
        float autoSpace = FloatMath.isDefined(insetEnd) ? (area - insetEnd - FloatMath.or(insetStart, 0.0f)) : finalDim;
        float free = autoSpace - finalDim - nonAuto;
        int autoCount = (Float.isNaN(mStart) ? 1 : 0) + (Float.isNaN(mEnd) ? 1 : 0);
        if (autoCount == 2 && (Float.isNaN(styleDim) || styleDim >= free)) return 0.0f;
        return autoCount > 0 ? free / autoCount : 0.0f;
    }
}
