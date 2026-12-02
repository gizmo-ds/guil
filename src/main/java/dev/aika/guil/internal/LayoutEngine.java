package dev.aika.guil.internal;

import dev.aika.guil.*;

/**
 * Core layout entry point, dispatch, caching, and hidden-subtree handling
 * matching Taffy v0.12.2 {@code src/compute/mod.rs} and {@code src/tree/taffy_tree.rs}.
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

        if (rootStyle.display == Display.BLOCK) {
            float aspectRatio = rootStyle.aspectRatio;
            Edges margin = FloatMath.resolveEdgesOrZero(
                rootStyle.marginTop, rootStyle.marginRight, rootStyle.marginBottom, rootStyle.marginLeft, parentW);
            Edges padding = FloatMath.resolveEdgesOrZero(
                rootStyle.paddingTop, rootStyle.paddingRight, rootStyle.paddingBottom, rootStyle.paddingLeft, parentW);
            Edges border = FloatMath.resolveEdgesOrZero(
                rootStyle.borderTop, rootStyle.borderRight, rootStyle.borderBottom, rootStyle.borderLeft, parentW);

            float pbW = padding.horizontalSum() + border.horizontalSum();
            float pbH = padding.verticalSum() + border.verticalSum();
            boolean contentBox = rootStyle.boxSizing == BoxSizing.CONTENT_BOX;
            float adjW = contentBox ? pbW : 0.0f;
            float adjH = contentBox ? pbH : 0.0f;

            float rawMinW = FloatMath.maybeResolve(rootStyle.minWidth, parentW);
            float rawMinH = FloatMath.maybeResolve(rootStyle.minHeight, parentH);
            float minW = FloatMath.maybeAdd(FloatMath.applyAspectRatioWidth(rawMinW, rawMinH, aspectRatio), adjW);
            float minH = FloatMath.maybeAdd(FloatMath.applyAspectRatioHeight(rawMinW, rawMinH, aspectRatio), adjH);

            float rawMaxW = FloatMath.maybeResolve(rootStyle.maxWidth, parentW);
            float rawMaxH = FloatMath.maybeResolve(rootStyle.maxHeight, parentH);
            float maxW = FloatMath.maybeAdd(FloatMath.applyAspectRatioWidth(rawMaxW, rawMaxH, aspectRatio), adjW);
            float maxH = FloatMath.maybeAdd(FloatMath.applyAspectRatioHeight(rawMaxW, rawMaxH, aspectRatio), adjH);

            float rawW = FloatMath.maybeResolve(rootStyle.width, parentW);
            float rawH = FloatMath.maybeResolve(rootStyle.height, parentH);
            float clampedW = FloatMath.maybeClamp(
                FloatMath.maybeAdd(FloatMath.applyAspectRatioWidth(rawW, rawH, aspectRatio), adjW), minW, maxW);
            float clampedH = FloatMath.maybeClamp(
                FloatMath.maybeAdd(FloatMath.applyAspectRatioHeight(rawW, rawH, aspectRatio), adjH), minH, maxH);

            float minMaxDefW = (FloatMath.isDefined(minW) && FloatMath.isDefined(maxW) && maxW <= minW) ? minW : Float.NaN;
            float minMaxDefH = (FloatMath.isDefined(minH) && FloatMath.isDefined(maxH) && maxH <= minH) ? minH : Float.NaN;

            float availBasedW = FloatMath.maybeSub(parentW, margin.horizontalSum());

            knownW = FloatMath.maybeMax(FloatMath.or(minMaxDefW, FloatMath.or(clampedW, availBasedW)), pbW);
            knownH = FloatMath.maybeMax(FloatMath.or(minMaxDefH, clampedH), pbH);
        }

        Direction rootDirection = root.resolveDirection();
        LayoutInput rootInput = new LayoutInput(
            LayoutInput.RunMode.PERFORM_LAYOUT,
            LayoutInput.SizingMode.INHERENT_SIZE,
            LayoutInput.RequestedAxis.BOTH,
            knownW,
            knownH,
            parentW,
            parentH,
            availableWidth,
            availableHeight,
            false,
            false,
            rootDirection
        );

        LayoutOutput output = performChildLayout(tx, root, rootInput);

        Edges padding = FloatMath.resolveEdgesOrZero(
            rootStyle.paddingTop, rootStyle.paddingRight, rootStyle.paddingBottom, rootStyle.paddingLeft, parentW);
        Edges border = FloatMath.resolveEdgesOrZero(
            rootStyle.borderTop, rootStyle.borderRight, rootStyle.borderBottom, rootStyle.borderLeft, parentW);
        Edges margin = FloatMath.resolveEdgesOrZero(
            rootStyle.marginTop, rootStyle.marginRight, rootStyle.marginBottom, rootStyle.marginLeft, parentW);
        float scrollW = rootStyle.overflowY == Overflow.SCROLL ? rootStyle.scrollbarWidth : 0.0f;
        float scrollH = rootStyle.overflowX == Overflow.SCROLL ? rootStyle.scrollbarWidth : 0.0f;
        float rootX = (rootDirection == Direction.RTL && FloatMath.isDefined(parentW))
            ? (parentW - output.width)
            : 0.0f;

        tx.stageUnrounded(root, new Layout(
            0,
            rootX,
            0.0f,
            output.width,
            output.height,
            output.contentWidth,
            output.contentHeight,
            scrollW,
            scrollH,
            padding,
            border,
            margin
        ));

        Rounding.publish(tx, root, round);
    }

    public static LayoutOutput performChildLayout(LayoutTransaction tx, NodeState node, LayoutInput input) {
        if (input.runMode == LayoutInput.RunMode.PERFORM_HIDDEN_LAYOUT) {
            return computeHiddenLayout(tx, node);
        }

        LayoutOutput cached = node.cache.get(input, node.measureEpoch);
        if (cached != null) {
            return cached;
        }

        Display display = node.style.display;
        boolean hasChildren = !node.children.isEmpty();

        LayoutOutput output;
        if (display == Display.NONE) {
            output = computeHiddenLayout(tx, node);
        } else if (!hasChildren) {
            output = LeafLayout.compute(input, node);
        } else {
            output = switch (display) {
                case FLEX -> throw new UnsupportedOperationException("FlexboxLayout not implemented yet");
                case BLOCK -> throw new UnsupportedOperationException("BlockLayout not implemented yet");
                case GRID -> throw new UnsupportedOperationException("GridLayout not implemented yet");
                case NONE -> computeHiddenLayout(tx, node);
            };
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
        for (int i = 0; i < node.children.size(); i++) {
            performChildLayout(tx, node.children.get(i), LayoutInput.HIDDEN);
        }
        return LayoutOutput.HIDDEN;
    }
}
