package dev.aika.guil.internal;

import dev.aika.guil.*;

/**
 * Root layout, dispatch, caching, rounding, and hidden-subtree handling.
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
        Direction rootDirection = root.resolveDirection();
        if (rootStyle.display != Display.NONE && rootStyle.position.isOutOfFlow()
            && FloatMath.isDefined(parentW) && FloatMath.isDefined(parentH)) {
            PositionedLayout.layoutRoot(tx, root, rootDirection, parentW, parentH);
            publish(tx, root, round);
            return;
        }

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

        if (rootStyle.display == Display.GRID && !root.children.isEmpty()) {
            availableWidth = FloatMath.maybeSub(availableWidth, margin.horizontalSum());
            availableHeight = FloatMath.maybeSub(availableHeight, margin.verticalSum());
        }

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
        boolean rtl = rootDirection == Direction.RTL;
        float rootX = rtl && FloatMath.isDefined(parentW) ? parentW - output.width - margin.right() : margin.left();
        float rootY = margin.top();
        if (rootStyle.position == Position.RELATIVE) {
            float left = FloatMath.maybeResolve(rootStyle.insetLeft, parentW);
            float right = FloatMath.maybeResolve(rootStyle.insetRight, parentW);
            float top = FloatMath.maybeResolve(rootStyle.insetTop, parentH);
            float bottom = FloatMath.maybeResolve(rootStyle.insetBottom, parentH);
            rootX += FloatMath.or(rtl ? FloatMath.or(-right, left) : FloatMath.or(left, -right), 0f);
            rootY += FloatMath.or(FloatMath.or(top, -bottom), 0f);
        }

        Layout layout = new Layout(
            0, rootX, rootY,
            output.width, output.height,
            output.contentWidth, output.contentHeight,
            scrollW, scrollH, padding, border, margin
        );
        tx.stageUnrounded(root, layout);
        PositionedLayout.resolveInitial(tx, root, rootDirection, output, layout, parentW, parentH);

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

        // Every pass that does not run the Grid algorithm (leaf measured nodes, non-Grid display
        // types, hidden subtrees) must drop any previously published Grid snapshot, otherwise a
        // former Grid keeps describing tracks it no longer has. Compute-size passes only measure,
        // so they leave the last committed snapshot alone.
        if (input.runMode == LayoutInput.RUN_PERFORM_LAYOUT
            && (node.style.display != Display.GRID || node.children.isEmpty())) {
            tx.stageDetailedGridInfo(node, null);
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
            output = BlockLayout.compute(tx, node, input,
                isBfcRoot || display == Display.FLOW_ROOT || node.style.contain != Contain.NONE);
        } else {
            output = dev.aika.guil.internal.grid.GridLayout.compute(tx, node, input);
        }

        if (node.style.contain == Contain.LAYOUT || node.style.contain == Contain.CONTENT) {
            output = output.withoutBaselines();
        }
        node.cache.store(input, node.measureEpoch, output);
        tx.markCacheWritten(node);
        return output;
    }

    public static LayoutOutput computeHiddenLayout(LayoutTransaction tx, NodeState node) {
        node.cache.clear();
        // Hidden subtrees publish a zero layout, so any previously committed Grid snapshot goes too.
        tx.stageDetailedGridInfo(node, null);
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
