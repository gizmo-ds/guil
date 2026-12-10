package dev.aika.guil.internal;

import dev.aika.guil.*;

/**
 * Core layout entry point, dispatch, caching, rounding, and hidden-subtree handling
 * matching Taffy v0.12.2 {@code src/compute/mod.rs} and {@code round_layout}.
 */
public final class LayoutEngine {

    private LayoutEngine() {
    }

    public static void computeRootLayout(
        LayoutTransaction tx,
        NodeState root,
        AvailableSpace availableWidth,
        AvailableSpace availableHeight,
        boolean round
    ) {
        float knownW = Float.NaN;
        float knownH = Float.NaN;

        float parentW = FloatMath.intoOption(availableWidth);
        float parentH = FloatMath.intoOption(availableHeight);
        MutableStyle rootStyle = root.style;

        Edges margin = FloatMath.resolveEdgesOrZero(
            rootStyle.marginTop, rootStyle.marginRight, rootStyle.marginBottom, rootStyle.marginLeft, parentW);
        Edges padding = FloatMath.resolveEdgesOrZero(
            rootStyle.paddingTop, rootStyle.paddingRight, rootStyle.paddingBottom, rootStyle.paddingLeft, parentW);
        Edges border = FloatMath.resolveEdgesOrZero(
            rootStyle.borderTop, rootStyle.borderRight, rootStyle.borderBottom, rootStyle.borderLeft, parentW);

        if (rootStyle.display == Display.BLOCK) {
            float aspectRatio = rootStyle.aspectRatio;
            float pbW = padding.horizontalSum() + border.horizontalSum();
            float pbH = padding.verticalSum() + border.verticalSum();
            boolean contentBox = rootStyle.boxSizing == BoxSizing.CONTENT_BOX;
            float adjW = contentBox ? pbW : 0.0f;
            float adjH = contentBox ? pbH : 0.0f;

            float rawMinW = FloatMath.maybeResolve(rootStyle.minWidth, parentW);
            float rawMinH = FloatMath.maybeResolve(rootStyle.minHeight, parentH);
            float minW = FloatMath.arAddW(rawMinW, rawMinH, aspectRatio, adjW);
            float minH = FloatMath.arAddH(rawMinW, rawMinH, aspectRatio, adjH);

            float rawMaxW = FloatMath.maybeResolve(rootStyle.maxWidth, parentW);
            float rawMaxH = FloatMath.maybeResolve(rootStyle.maxHeight, parentH);
            float maxW = FloatMath.arAddW(rawMaxW, rawMaxH, aspectRatio, adjW);
            float maxH = FloatMath.arAddH(rawMaxW, rawMaxH, aspectRatio, adjH);

            float rawW = FloatMath.maybeResolve(rootStyle.width, parentW);
            float rawH = FloatMath.maybeResolve(rootStyle.height, parentH);
            float clampedW = FloatMath.maybeClamp(FloatMath.arAddW(rawW, rawH, aspectRatio, adjW), minW, maxW);
            float clampedH = FloatMath.maybeClamp(FloatMath.arAddH(rawW, rawH, aspectRatio, adjH), minH, maxH);

            float minMaxDefW = (FloatMath.isDefined(minW) && FloatMath.isDefined(maxW) && maxW <= minW) ? minW : Float.NaN;
            float minMaxDefH = (FloatMath.isDefined(minH) && FloatMath.isDefined(maxH) && maxH <= minH) ? minH : Float.NaN;

            float fillWidth = rootStyle.width.isSizingKeyword() ? Float.NaN : FloatMath.maybeSub(parentW, margin.horizontalSum());
            knownW = FloatMath.maybeMax(FloatMath.or(minMaxDefW, FloatMath.or(clampedW, fillWidth)), pbW);
            knownH = FloatMath.maybeMax(FloatMath.or(minMaxDefH, clampedH), pbH);
        }

        if (rootStyle.width.isSizingKeyword()) {
            float fill = FloatMath.maybeSub(parentW, margin.horizontalSum());
            if (rootStyle.width.kind() == Length.Kind.STRETCH && FloatMath.isDefined(fill)) {
                knownW = Math.max(0.0f, fill);
            } else {
                AvailableSpace space = SizingKeywords.measureSpace(rootStyle.width, fill, parentW);
                if (space != null) availableWidth = FloatMath.maybeAdd(space, margin.horizontalSum());
            }
        }
        if (rootStyle.height.isSizingKeyword()) {
            float fill = FloatMath.maybeSub(parentH, margin.verticalSum());
            if (rootStyle.height.kind() == Length.Kind.STRETCH && FloatMath.isDefined(fill)) {
                knownH = Math.max(0.0f, fill);
            } else {
                AvailableSpace space = SizingKeywords.measureSpace(rootStyle.height, fill, parentH);
                if (space != null) availableHeight = FloatMath.maybeAdd(space, margin.verticalSum());
            }
        }

        Direction rootDirection = root.resolveDirection();
        LayoutInput rootInput = new LayoutInput(
            LayoutInput.RUN_PERFORM_LAYOUT,
            LayoutInput.SIZE_INHERENT,
            LayoutInput.AXIS_BOTH,
            knownW, knownH, parentW, parentH,
            availableWidth, availableHeight,
            false, false, rootDirection
        );

        LayoutOutput output = performChildLayout(tx, root, rootInput);

        float scrollW = rootStyle.overflowY == Overflow.SCROLL ? rootStyle.scrollbarWidth : 0.0f;
        float scrollH = rootStyle.overflowX == Overflow.SCROLL ? rootStyle.scrollbarWidth : 0.0f;
        float rootX = (rootDirection == Direction.RTL && FloatMath.isDefined(parentW))
            ? (parentW - output.width) : 0.0f;

        tx.stageUnrounded(root, new Layout(
            0, rootX, 0.0f,
            output.width, output.height,
            output.contentWidth, output.contentHeight,
            scrollW, scrollH, padding, border, margin
        ));

        publish(tx, root, round);
    }

    public static LayoutOutput performChildLayout(LayoutTransaction tx, NodeState node, LayoutInput input) {
        return performChildLayout(tx, node, input, true);
    }

    public static LayoutOutput performChildLayout(LayoutTransaction tx, NodeState node, LayoutInput input, boolean isBfcRoot) {
        if (input.runMode == LayoutInput.RUN_HIDDEN) {
            return computeHiddenLayout(tx, node);
        }

        LayoutOutput cached = node.cache.get(input, node.measureEpoch);
        if (cached != null) {
            return cached;
        }

        Display display = node.style.display;
        LayoutOutput output;
        if (display == Display.NONE) {
            output = computeHiddenLayout(tx, node);
        } else if (node.children.isEmpty()) {
            output = LeafLayout.compute(input, node);
        } else if (display == Display.FLEX) {
            output = FlexboxLayout.compute(tx, node, input);
        } else if (display == Display.BLOCK || display == Display.FLOW_ROOT) {
            output = BlockLayout.compute(tx, node, input, isBfcRoot || display == Display.FLOW_ROOT);
        } else {
            output = dev.aika.guil.internal.grid.GridLayout.compute(tx, node, input);
        }

        node.cache.store(input, node.measureEpoch, output);
        tx.markCacheWritten(node);
        return output;
    }

    public static LayoutOutput computeHiddenLayout(LayoutTransaction tx, NodeState node) {
        node.cache.clear();
        tx.stageUnrounded(node, new Layout(
            0, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f,
            Edges.ZERO, Edges.ZERO, Edges.ZERO
        ));
        for (NodeState child : node.children) {
            performChildLayout(tx, child, LayoutInput.HIDDEN);
        }
        return LayoutOutput.HIDDEN;
    }

    public static void stageHiddenChildren(LayoutTransaction tx, NodeState node) {
        int n = node.children.size();
        for (int i = 0; i < n; i++) {
            NodeState child = node.children.get(i);
            if (child.style.display == Display.NONE) {
                tx.stageUnrounded(child, new Layout(
                    i, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f,
                    Edges.ZERO, Edges.ZERO, Edges.ZERO
                ));
                performChildLayout(tx, child, LayoutInput.HIDDEN);
            }
        }
    }

    public static LayoutOutput layoutAbsolute(
        LayoutTransaction tx, NodeState child, Direction childDir,
        float insetRelW, float insetRelH, float availBaseW, float availBaseH,
        float parentW, float parentH, Edges[] padBrdOut, float[] m
    ) {
        MutableStyle cs = child.style;
        float ar = cs.aspectRatio;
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
        float styleW = FloatMath.arAddW(rw, rh, ar, adjW);
        float styleH = FloatMath.arAddH(rw, rh, ar, adjH);

        float rminW = FloatMath.maybeResolve(cs.minWidth, insetRelW);
        float rminH = FloatMath.maybeResolve(cs.minHeight, insetRelH);
        float minW = FloatMath.maybeMax(FloatMath.or(FloatMath.arAddW(rminW, rminH, ar, adjW), pbW), pbW);
        float minH = FloatMath.maybeMax(FloatMath.or(FloatMath.arAddH(rminW, rminH, ar, adjH), pbH), pbH);

        float rmaxW = FloatMath.maybeResolve(cs.maxWidth, insetRelW);
        float rmaxH = FloatMath.maybeResolve(cs.maxHeight, insetRelH);
        float maxW = FloatMath.arAddW(rmaxW, rmaxH, ar, adjW);
        float maxH = FloatMath.arAddH(rmaxW, rmaxH, ar, adjH);

        float knownW = FloatMath.maybeClamp(styleW, minW, maxW);
        float knownH = FloatMath.maybeClamp(styleH, minH, maxH);

        boolean keywordW = cs.width.isSizingKeyword();
        boolean keywordH = cs.height.isSizingKeyword();
        if (Float.isNaN(knownW) && !keywordW && Alignment.usesStretchSize(cs.justifySelf)
            && FloatMath.isDefined(left) && FloatMath.isDefined(right)) {
            knownW = FloatMath.f32Max(FloatMath.maybeSub(FloatMath.maybeSub(insetRelW, mLeft), mRight) - left - right, 0.0f);
            knownW = FloatMath.maybeClamp(FloatMath.applyAspectRatioWidth(knownW, knownH, ar), minW, maxW);
            knownH = FloatMath.maybeClamp(FloatMath.applyAspectRatioHeight(knownW, knownH, ar), minH, maxH);
        }
        if (Float.isNaN(knownH) && !keywordH && Alignment.usesStretchSize(cs.alignSelf)
            && FloatMath.isDefined(top) && FloatMath.isDefined(bottom)) {
            knownH = FloatMath.f32Max(FloatMath.maybeSub(FloatMath.maybeSub(insetRelH, mTop), mBottom) - top - bottom, 0.0f);
            knownW = FloatMath.maybeClamp(FloatMath.applyAspectRatioWidth(knownW, knownH, ar), minW, maxW);
            knownH = FloatMath.maybeClamp(FloatMath.applyAspectRatioHeight(knownW, knownH, ar), minH, maxH);
        }

        float insetAvailW = FloatMath.maybeSub(FloatMath.maybeSub(availBaseW, left), right);
        float insetAvailH = FloatMath.maybeSub(FloatMath.maybeSub(availBaseH, top), bottom);
        AvailableSpace availW = AvailableSpace.available(FloatMath.maybeClamp(insetAvailW, minW, maxW));
        AvailableSpace availH = AvailableSpace.available(FloatMath.maybeClamp(insetAvailH, minH, maxH));

        if (keywordW && Float.isNaN(knownW)) {
            float margins = FloatMath.or(mLeft, 0.0f) + FloatMath.or(mRight, 0.0f);
            float stretch = Math.max(0.0f, insetRelW - margins - FloatMath.or(left, 0.0f) - FloatMath.or(right, 0.0f));
            if (cs.width.kind() == Length.Kind.STRETCH) {
                knownW = FloatMath.maybeClamp(stretch, minW, maxW);
            } else {
                AvailableSpace space = SizingKeywords.measureSpace(cs.width, stretch, insetRelW);
                if (space != null) availW = FloatMath.maybeAdd(space, margins);
            }
        }
        if (keywordH && Float.isNaN(knownH)) {
            float margins = FloatMath.or(mTop, 0.0f) + FloatMath.or(mBottom, 0.0f);
            float stretch = Math.max(0.0f, insetRelH - margins - FloatMath.or(top, 0.0f) - FloatMath.or(bottom, 0.0f));
            if (cs.height.kind() == Length.Kind.STRETCH) {
                knownH = FloatMath.maybeClamp(stretch, minH, maxH);
            } else {
                AvailableSpace space = SizingKeywords.measureSpace(cs.height, stretch, insetRelH);
                if (space != null) availH = FloatMath.maybeAdd(space, margins);
            }
        }

        float finalW = knownW;
        float finalH = knownH;
        if (Float.isNaN(knownW) || Float.isNaN(knownH)) {
            LayoutOutput measured = performChildLayout(tx, child, new LayoutInput(
                LayoutInput.RUN_COMPUTE_SIZE, LayoutInput.SIZE_INHERENT, LayoutInput.AXIS_BOTH,
                knownW, knownH, parentW, parentH, availW, availH, false, false, childDir
            ));
            finalW = FloatMath.maybeClamp(FloatMath.or(knownW, measured.width), minW, maxW);
            finalH = FloatMath.maybeClamp(FloatMath.or(knownH, measured.height), minH, maxH);
        }

        padBrdOut[0] = pad;
        padBrdOut[1] = brd;
        m[0] = mTop; m[1] = mRight; m[2] = mBottom; m[3] = mLeft;
        m[4] = left; m[5] = right; m[6] = top; m[7] = bottom;
        m[8] = styleW; m[9] = styleH; m[10] = finalW; m[11] = finalH;

        return performChildLayout(tx, child, new LayoutInput(
            LayoutInput.RUN_PERFORM_LAYOUT, LayoutInput.SIZE_INHERENT, LayoutInput.AXIS_BOTH,
            finalW, finalH, parentW, parentH, availW, availH, false, false, childDir, FloatMath.isDefined(knownH)
        ));
    }

    public static void publish(LayoutTransaction tx, NodeState root, boolean round) {
        Direction direction = root.resolveDirection();
        if (round) {
            roundInner(tx, root, direction, 0.0f, 0.0f, 0.0f, 0.0f);
        } else {
            publishUnroundedInner(tx, root, direction);
        }
    }

    private static void publishUnroundedInner(LayoutTransaction tx, NodeState node, Direction direction) {
        for (NodeState child : node.children) {
            publishUnroundedInner(tx, child, childDirection(child, direction));
        }
        tx.stageFinal(node, OverflowLayout.update(tx, node, direction));
    }

    private static void roundInner(
        LayoutTransaction tx, NodeState node, Direction direction, float cumulativeX, float cumulativeY,
        float parentRCumX, float parentRCumY
    ) {
        Layout u = tx.getUnroundedForRounding(node);
        float cumX = cumulativeX + u.x();
        float cumY = cumulativeY + u.y();
        float rCumX = FloatMath.round(cumX);
        float rCumY = FloatMath.round(cumY);
        for (NodeState child : node.children) {
            roundInner(tx, child, childDirection(child, direction), cumX, cumY, rCumX, rCumY);
        }
        u = OverflowLayout.update(tx, node, direction);
        float uw = u.width();
        float uh = u.height();
        float rRight = FloatMath.round(cumX + uw);
        float rBottom = FloatMath.round(cumY + uh);

        tx.stageFinal(node, new Layout(
            u.order(),
            rCumX - parentRCumX,
            rCumY - parentRCumY,
            rRight - rCumX,
            rBottom - rCumY,
            FloatMath.round(cumX + u.contentWidth()) - rCumX,
            FloatMath.round(cumY + u.contentHeight()) - rCumY,
            FloatMath.round(u.scrollbarWidth()),
            FloatMath.round(u.scrollbarHeight()),
            roundEdges(u.padding(), cumX, cumY, rCumX, rCumY, uw, uh, rRight, rBottom),
            roundEdges(u.border(), cumX, cumY, rCumX, rCumY, uw, uh, rRight, rBottom),
            u.margin(),
            OverflowLayout.round(u.scrollableOverflow(), cumX, cumY, rCumX, rCumY)
        ));
    }

    private static Direction childDirection(NodeState child, Direction parentDirection) {
        return child.style.direction == Direction.INHERIT ? parentDirection : child.style.direction;
    }

    private static Edges roundEdges(
        Edges e, float cumX, float cumY, float rCumX, float rCumY,
        float uw, float uh, float rRight, float rBottom
    ) {
        if (e.top() == 0.0f && e.right() == 0.0f && e.bottom() == 0.0f && e.left() == 0.0f) {
            return Edges.ZERO;
        }
        return new Edges(
            FloatMath.round(cumY + e.top()) - rCumY,
            rRight - FloatMath.round(cumX + uw - e.right()),
            rBottom - FloatMath.round(cumY + uh - e.bottom()),
            FloatMath.round(cumX + e.left()) - rCumX
        );
    }
}
