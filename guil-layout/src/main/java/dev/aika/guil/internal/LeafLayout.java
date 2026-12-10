package dev.aika.guil.internal;

import dev.aika.guil.*;

import java.util.Objects;
import java.util.OptionalDouble;

/**
 * Leaf node layout computation based on Taffy's {@code src/compute/leaf.rs}.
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
        float adjW = 0.0f;
        float adjH = 0.0f;

        if (inputs.sizingMode != LayoutInput.SIZE_CONTENT) {
            boolean contentBox = style.boxSizing == BoxSizing.CONTENT_BOX;
            adjW = contentBox ? pbWidth : 0.0f;
            adjH = contentBox ? pbHeight : 0.0f;
            aspectRatio = style.aspectRatio;

            float rawW = FloatMath.maybeResolve(style.width, parentW);
            float rawH = FloatMath.maybeResolve(style.height, parentH);
            nodeW = FloatMath.or(knownW, FloatMath.maybeAdd(rawW, adjW));
            nodeH = FloatMath.or(knownH, FloatMath.maybeAdd(rawH, adjH));

            float rawMinW = FloatMath.maybeResolve(style.minWidth, parentW);
            float rawMinH = FloatMath.maybeResolve(style.minHeight, parentH);
            minW = FloatMath.arAddW(rawMinW, rawMinH, aspectRatio, adjW);
            minH = FloatMath.arAddH(rawMinW, rawMinH, aspectRatio, adjH);

            maxW = FloatMath.maybeAdd(FloatMath.maybeResolve(style.maxWidth, parentW), adjW);
            maxH = FloatMath.maybeAdd(FloatMath.maybeResolve(style.maxHeight, parentH), adjH);

            if (FloatMath.isDefined(aspectRatio)) {
                if (Float.isNaN(nodeH) && FloatMath.isDefined(rawW)) {
                    float width = FloatMath.f32Max(FloatMath.maybeClamp(nodeW, minW, maxW), pbWidth);
                    nodeH = (width - adjW) / aspectRatio + adjH;
                } else if (Float.isNaN(nodeW) && FloatMath.isDefined(rawH)) {
                    float height = FloatMath.f32Max(FloatMath.maybeClamp(nodeH, minH, maxH), pbHeight);
                    nodeW = (height - adjH) * aspectRatio + adjW;
                }
            }
        }

        float contentBoxInsetX = pbWidth + (style.overflowY == Overflow.SCROLL ? style.scrollbarWidth : 0.0f);
        float contentBoxInsetY = pbHeight + (style.overflowX == Overflow.SCROLL ? style.scrollbarWidth : 0.0f);

        boolean preventsCollapse =
            style.display != Display.BLOCK
                || style.contain != Contain.NONE
                || FloatMath.isScrollContainer(style.overflowX)
                || FloatMath.isScrollContainer(style.overflowY)
                || style.position.isOutOfFlow()
                || padding.top() > 0.0f
                || padding.bottom() > 0.0f
                || border.top() > 0.0f
                || border.bottom() > 0.0f
                || (FloatMath.isDefined(nodeH) && nodeH > 0.0f)
                || (FloatMath.isDefined(minH) && minH > 0.0f);

        boolean skipMeasure = inputs.runMode == LayoutInput.RUN_COMPUTE_SIZE
            && preventsCollapse
            && FloatMath.isDefined(nodeW)
            && FloatMath.isDefined(nodeH);

        Size measuredSize = Size.ZERO;
        MeasureInput measureInput = null;
        if (!skipMeasure && node.measure != null) {
            Edges margin = FloatMath.resolveEdgesOrZero(
                style.marginTop, style.marginRight, style.marginBottom, style.marginLeft, parentW);
            AvailableSpace avW = leafAvail(nodeW, inputs.availableWidth, margin.horizontalSum(), minW, maxW, contentBoxInsetX);
            AvailableSpace avH = leafAvail(nodeH, inputs.availableHeight, margin.verticalSum(), minH, maxH, contentBoxInsetY);
            boolean isCompute = inputs.runMode == LayoutInput.RUN_COMPUTE_SIZE;
            OptionalDouble passedW = isCompute && FloatMath.isDefined(knownW) ? OptionalDouble.of(knownW) : OptionalDouble.empty();
            OptionalDouble passedH = isCompute && FloatMath.isDefined(knownH) ? OptionalDouble.of(knownH) : OptionalDouble.empty();
            measureInput = new MeasureInput(passedW, passedH, avW, avH);
            measuredSize = node.measure.measure(measureInput);
            if (measuredSize == null) {
                throw new IllegalArgumentException("Measure callback must not return null");
            }
            if (!Float.isFinite(measuredSize.width()) || measuredSize.width() < 0.0f
                || !Float.isFinite(measuredSize.height()) || measuredSize.height() < 0.0f) {
                throw new IllegalArgumentException("Measure callback returned invalid Size: " + measuredSize);
            }
        }

        float width = FloatMath.or(nodeW, measuredSize.width() + contentBoxInsetX);
        float finalW = FloatMath.f32Max(FloatMath.maybeClamp(width, minW, maxW), pbWidth);
        float height = measuredSize.height() + contentBoxInsetY;
        if (Float.isNaN(nodeH) && FloatMath.isDefined(aspectRatio)) {
            height = FloatMath.f32Max(height, (finalW - adjW) / aspectRatio + adjH);
        }
        float finalH = FloatMath.f32Max(FloatMath.maybeClamp(FloatMath.or(nodeH, height), minH, maxH), pbHeight);

        if (skipMeasure) {
            return LayoutOutput.fromOuterSize(finalW, finalH);
        }

        Baselines baselines = measureInput != null && inputs.runMode == LayoutInput.RUN_PERFORM_LAYOUT
            ? Objects.requireNonNull(node.measure.baselines(measureInput,
                new Size(Math.max(0.0f, finalW - contentBoxInsetX), Math.max(0.0f, finalH - contentBoxInsetY))),
                "Measure.baselines must not return null")
            : Baselines.NONE;
        float contentTop = border.top() + padding.top();

        return new LayoutOutput(
            finalW,
            finalH,
            measuredSize.width() + padding.horizontalSum(),
            measuredSize.height() + padding.verticalSum(),
            baselines.first() + contentTop,
            baselines.last() + contentTop,
            CollapsibleMarginSet.ZERO,
            CollapsibleMarginSet.ZERO,
            !preventsCollapse && finalH == 0.0f && measuredSize.height() == 0.0f
        );
    }

    private static AvailableSpace leafAvail(
        float nodeDim, AvailableSpace avail, float marginSum,
        float min, float max, float contentInset
    ) {
        AvailableSpace av = FloatMath.maybeSet(FloatMath.maybeSub(avail, marginSum), nodeDim);
        return av instanceof AvailableSpace.Definite d
            ? AvailableSpace.available(FloatMath.maybeClamp(d.value(), min, max) - contentInset)
            : av;
    }
}
