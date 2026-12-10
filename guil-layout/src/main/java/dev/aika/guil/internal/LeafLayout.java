package dev.aika.guil.internal;

import dev.aika.guil.*;

import java.util.OptionalDouble;

/**
 * Leaf node layout computation matching Taffy v0.12.2 {@code src/compute/leaf.rs}.
 */
public final class LeafLayout {

    private LeafLayout() {
    }

    public static LayoutOutput compute(LayoutInput inputs, NodeState node) {
        MutableStyle style = node.style;
        float knownW = inputs.knownWidth;
        float knownH = inputs.knownHeight;
        float parentW = inputs.parentWidth;
        float parentH = inputs.parentHeight;

        Edges padding = FloatMath.resolveEdgesOrZero(
            style.paddingTop, style.paddingRight, style.paddingBottom, style.paddingLeft, parentW);
        Edges border = FloatMath.resolveEdgesOrZero(
            style.borderTop, style.borderRight, style.borderBottom, style.borderLeft, parentW);

        float pbWidth = padding.horizontalSum() + border.horizontalSum();
        float pbHeight = padding.verticalSum() + border.verticalSum();

        float nodeW = knownW;
        float nodeH = knownH;
        float minW = Float.NaN;
        float minH = Float.NaN;
        float maxW = Float.NaN;
        float maxH = Float.NaN;
        float aspectRatio = Float.NaN;

        if (inputs.sizingMode != LayoutInput.SizingMode.CONTENT_SIZE) {
            boolean contentBox = style.boxSizing == BoxSizing.CONTENT_BOX;
            float adjW = contentBox ? pbWidth : 0.0f;
            float adjH = contentBox ? pbHeight : 0.0f;
            aspectRatio = style.aspectRatio;

            float rawW = FloatMath.maybeResolve(style.width, parentW);
            float rawH = FloatMath.maybeResolve(style.height, parentH);
            nodeW = FloatMath.or(knownW, FloatMath.arAddW(rawW, rawH, aspectRatio, adjW));
            nodeH = FloatMath.or(knownH, FloatMath.arAddH(rawW, rawH, aspectRatio, adjH));

            float rawMinW = FloatMath.maybeResolve(style.minWidth, parentW);
            float rawMinH = FloatMath.maybeResolve(style.minHeight, parentH);
            minW = FloatMath.arAddW(rawMinW, rawMinH, aspectRatio, adjW);
            minH = FloatMath.arAddH(rawMinW, rawMinH, aspectRatio, adjH);

            maxW = FloatMath.maybeAdd(FloatMath.maybeResolve(style.maxWidth, parentW), adjW);
            maxH = FloatMath.maybeAdd(FloatMath.maybeResolve(style.maxHeight, parentH), adjH);
        }

        float contentBoxInsetX = pbWidth + (style.overflowY == Overflow.SCROLL ? style.scrollbarWidth : 0.0f);
        float contentBoxInsetY = pbHeight + (style.overflowX == Overflow.SCROLL ? style.scrollbarWidth : 0.0f);

        boolean preventsCollapse =
            style.display != Display.BLOCK
                || FloatMath.isScrollContainer(style.overflowX)
                || FloatMath.isScrollContainer(style.overflowY)
                || style.position == Position.ABSOLUTE
                || padding.top() > 0.0f
                || padding.bottom() > 0.0f
                || border.top() > 0.0f
                || border.bottom() > 0.0f
                || (FloatMath.isDefined(nodeH) && nodeH > 0.0f)
                || (FloatMath.isDefined(minH) && minH > 0.0f);

        if (inputs.runMode == LayoutInput.RunMode.COMPUTE_SIZE
            && preventsCollapse
            && FloatMath.isDefined(nodeW)
            && FloatMath.isDefined(nodeH)) {
            return LayoutOutput.fromOuterSize(
                FloatMath.maybeMax(FloatMath.maybeClamp(nodeW, minW, maxW), pbWidth),
                FloatMath.maybeMax(FloatMath.maybeClamp(nodeH, minH, maxH), pbHeight)
            );
        }

        Size measuredSize = Size.ZERO;
        if (node.measure != null) {
            Edges margin = FloatMath.resolveEdgesOrZero(
                style.marginTop, style.marginRight, style.marginBottom, style.marginLeft, parentW);
            AvailableSpace avW = leafAvail(knownW, nodeW, inputs.availableWidth, margin.horizontalSum(), minW, maxW, contentBoxInsetX);
            AvailableSpace avH = leafAvail(knownH, nodeH, inputs.availableHeight, margin.verticalSum(), minH, maxH, contentBoxInsetY);
            boolean isCompute = inputs.runMode == LayoutInput.RunMode.COMPUTE_SIZE;
            OptionalDouble passedW = isCompute && FloatMath.isDefined(knownW) ? OptionalDouble.of(knownW) : OptionalDouble.empty();
            OptionalDouble passedH = isCompute && FloatMath.isDefined(knownH) ? OptionalDouble.of(knownH) : OptionalDouble.empty();
            measuredSize = node.measure.measure(new MeasureInput(passedW, passedH, avW, avH));
            if (measuredSize == null) {
                throw new IllegalArgumentException("Measure callback must not return null");
            }
            if (!Float.isFinite(measuredSize.width()) || measuredSize.width() < 0.0f
                || !Float.isFinite(measuredSize.height()) || measuredSize.height() < 0.0f) {
                throw new IllegalArgumentException("Measure callback returned invalid Size: " + measuredSize);
            }
        }

        float clampedW = FloatMath.maybeClamp(FloatMath.or(FloatMath.or(knownW, nodeW), measuredSize.width() + contentBoxInsetX), minW, maxW);
        float clampedH = FloatMath.maybeClamp(FloatMath.or(FloatMath.or(knownH, nodeH), measuredSize.height() + contentBoxInsetY), minH, maxH);

        float finalW = FloatMath.maybeMax(clampedW, pbWidth);
        float arHeight = FloatMath.isDefined(aspectRatio) ? (clampedW / aspectRatio) : 0.0f;
        float finalH = FloatMath.maybeMax(FloatMath.f32Max(clampedH, arHeight), pbHeight);

        return new LayoutOutput(
            finalW,
            finalH,
            measuredSize.width() + padding.horizontalSum(),
            measuredSize.height() + padding.verticalSum(), Float.NaN,
            Float.NaN,
            CollapsibleMarginSet.ZERO,
            CollapsibleMarginSet.ZERO,
            !preventsCollapse && finalH == 0.0f && measuredSize.height() == 0.0f
        );
    }

    private static AvailableSpace leafAvail(
        float known, float nodeDim, AvailableSpace avail, float marginSum,
        float min, float max, float contentInset
    ) {
        AvailableSpace av = FloatMath.maybeSet(
            FloatMath.maybeSet(FloatMath.maybeSub(FloatMath.fromOption(known, avail), marginSum), known),
            nodeDim
        );
        return av instanceof AvailableSpace.Definite d
            ? AvailableSpace.available(FloatMath.maybeClamp(d.value(), min, max) - contentInset)
            : av;
    }
}
