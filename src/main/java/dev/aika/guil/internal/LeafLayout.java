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

        Edges margin = FloatMath.resolveEdgesOrZero(
            style.marginTop, style.marginRight, style.marginBottom, style.marginLeft, parentW);
        Edges padding = FloatMath.resolveEdgesOrZero(
            style.paddingTop, style.paddingRight, style.paddingBottom, style.paddingLeft, parentW);
        Edges border = FloatMath.resolveEdgesOrZero(
            style.borderTop, style.borderRight, style.borderBottom, style.borderLeft, parentW);

        float pbWidth = padding.horizontalSum() + border.horizontalSum();
        float pbHeight = padding.verticalSum() + border.verticalSum();
        boolean contentBox = style.boxSizing == BoxSizing.CONTENT_BOX;
        float adjW = contentBox ? pbWidth : 0.0f;
        float adjH = contentBox ? pbHeight : 0.0f;

        float nodeW;
        float nodeH;
        float minW;
        float minH;
        float maxW;
        float maxH;
        float aspectRatio;

        if (inputs.sizingMode == LayoutInput.SizingMode.CONTENT_SIZE) {
            nodeW = knownW;
            nodeH = knownH;
            minW = Float.NaN;
            minH = Float.NaN;
            maxW = Float.NaN;
            maxH = Float.NaN;
            aspectRatio = Float.NaN;
        } else {
            aspectRatio = style.aspectRatio;
            float rawW = FloatMath.maybeResolve(style.width, parentW);
            float rawH = FloatMath.maybeResolve(style.height, parentH);
            float styleW = FloatMath.maybeAdd(FloatMath.applyAspectRatioWidth(rawW, rawH, aspectRatio), adjW);
            float styleH = FloatMath.maybeAdd(FloatMath.applyAspectRatioHeight(rawW, rawH, aspectRatio), adjH);

            float rawMinW = FloatMath.maybeResolve(style.minWidth, parentW);
            float rawMinH = FloatMath.maybeResolve(style.minHeight, parentH);
            minW = FloatMath.maybeAdd(FloatMath.applyAspectRatioWidth(rawMinW, rawMinH, aspectRatio), adjW);
            minH = FloatMath.maybeAdd(FloatMath.applyAspectRatioHeight(rawMinW, rawMinH, aspectRatio), adjH);

            maxW = FloatMath.maybeAdd(FloatMath.maybeResolve(style.maxWidth, parentW), adjW);
            maxH = FloatMath.maybeAdd(FloatMath.maybeResolve(style.maxHeight, parentH), adjH);

            nodeW = FloatMath.or(knownW, styleW);
            nodeH = FloatMath.or(knownH, styleH);
        }

        // Scrollbar gutters are transposed (overflowY reserves width, overflowX reserves height)
        float gutterX = style.overflowY == Overflow.SCROLL ? style.scrollbarWidth : 0.0f;
        float gutterY = style.overflowX == Overflow.SCROLL ? style.scrollbarWidth : 0.0f;

        float contentBoxInsetX = pbWidth + gutterX;
        float contentBoxInsetY = pbHeight + gutterY;

        boolean hasStylesPreventingCollapseThrough =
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
            && hasStylesPreventingCollapseThrough
            && FloatMath.isDefined(nodeW)
            && FloatMath.isDefined(nodeH)) {
            float w = FloatMath.maybeMax(FloatMath.maybeClamp(nodeW, minW, maxW), pbWidth);
            float h = FloatMath.maybeMax(FloatMath.maybeClamp(nodeH, minH, maxH), pbHeight);
            return new LayoutOutput(
                w, h, 0.0f, 0.0f,
                Float.NaN, Float.NaN,
                CollapsibleMarginSet.ZERO, CollapsibleMarginSet.ZERO,
                false
            );
        }

        AvailableSpace avW = FloatMath.maybeSet(
            FloatMath.maybeSet(
                FloatMath.maybeSub(
                    FloatMath.fromOption(knownW, inputs.availableWidth),
                    margin.horizontalSum()
                ),
                knownW
            ),
            nodeW
        );
        if (avW instanceof AvailableSpace.Definite d) {
            avW = AvailableSpace.available(FloatMath.maybeClamp(d.value(), minW, maxW) - contentBoxInsetX);
        }

        AvailableSpace avH = FloatMath.maybeSet(
            FloatMath.maybeSet(
                FloatMath.maybeSub(
                    FloatMath.fromOption(knownH, inputs.availableHeight),
                    margin.verticalSum()
                ),
                knownH
            ),
            nodeH
        );
        if (avH instanceof AvailableSpace.Definite d) {
            avH = AvailableSpace.available(FloatMath.maybeClamp(d.value(), minH, maxH) - contentBoxInsetY);
        }

        Size measuredSize;
        if (node.measure == null) {
            measuredSize = Size.ZERO;
        } else {
            OptionalDouble passedKnownW = inputs.runMode == LayoutInput.RunMode.COMPUTE_SIZE && FloatMath.isDefined(knownW)
                ? OptionalDouble.of(knownW)
                : OptionalDouble.empty();
            OptionalDouble passedKnownH = inputs.runMode == LayoutInput.RunMode.COMPUTE_SIZE && FloatMath.isDefined(knownH)
                ? OptionalDouble.of(knownH)
                : OptionalDouble.empty();
            measuredSize = node.measure.measure(new MeasureInput(passedKnownW, passedKnownH, avW, avH));
            if (measuredSize == null) {
                throw new IllegalArgumentException("Measure callback must not return null");
            }
            if (!Float.isFinite(measuredSize.width()) || measuredSize.width() < 0.0f
                || !Float.isFinite(measuredSize.height()) || measuredSize.height() < 0.0f) {
                throw new IllegalArgumentException("Measure callback returned invalid Size: " + measuredSize);
            }
        }

        float baseW = FloatMath.unwrapOr(FloatMath.or(knownW, nodeW), measuredSize.width() + contentBoxInsetX);
        float baseH = FloatMath.unwrapOr(FloatMath.or(knownH, nodeH), measuredSize.height() + contentBoxInsetY);
        float clampedW = FloatMath.maybeClamp(baseW, minW, maxW);
        float clampedH = FloatMath.maybeClamp(baseH, minH, maxH);

        float finalW = FloatMath.maybeMax(clampedW, pbWidth);
        float arHeight = FloatMath.isDefined(aspectRatio) ? (clampedW / aspectRatio) : 0.0f;
        float finalH = FloatMath.maybeMax(FloatMath.f32Max(clampedH, arHeight), pbHeight);

        boolean canCollapseThrough = !hasStylesPreventingCollapseThrough
            && finalH == 0.0f
            && measuredSize.height() == 0.0f;

        return new LayoutOutput(
            finalW,
            finalH,
            measuredSize.width() + padding.horizontalSum(),
            measuredSize.height() + padding.verticalSum(),
            Float.NaN,
            Float.NaN,
            CollapsibleMarginSet.ZERO,
            CollapsibleMarginSet.ZERO,
            canCollapseThrough
        );
    }
}
