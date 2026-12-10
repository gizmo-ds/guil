package dev.aika.guil.internal;

import dev.aika.guil.AvailableSpace;
import dev.aika.guil.Direction;
import dev.aika.guil.FlexDirection;
import dev.aika.guil.Length;
import dev.aika.guil.Overflow;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FlexSizingTest {

    @Test
    void knownCrossSizeUsesTheSameConstraintsInBothModes() {
        NodeState row = new NodeState(null);
        row.style.minHeight = Length.px(30);
        assertSizeInBothModes(row, 100, 20, LayoutInput.AXIS_BOTH, 100, 30);

        row.style.maxHeight = Length.px(30);
        assertSizeInBothModes(row, 100, 40, LayoutInput.AXIS_BOTH, 100, 30);

        row.style.minHeight = Length.auto();
        row.style.maxHeight = Length.auto();
        row.style.paddingTop = Length.px(2.1f);
        row.style.paddingBottom = Length.px(10.2f);
        row.style.overflowX = Overflow.SCROLL;
        row.style.scrollbarWidth = 6;
        assertSizeInBothModes(row, 100, 10, LayoutInput.AXIS_BOTH, 100, 2.1f + (10.2f + 6) - 6);
    }

    @Test
    void knownWidthOfColumnUsesCrossConstraintsForHorizontalMeasurement() {
        NodeState column = new NodeState(null);
        column.style.flexDirection = FlexDirection.COLUMN;
        column.style.minWidth = Length.px(30);
        assertSizeInBothModes(column, 20, Float.NaN, LayoutInput.AXIS_HORIZONTAL, 30, 0);
    }

    @Test
    void preservesExactFractionalOuterMainSize() {
        NodeState row = new NodeState(null);
        row.style.width = Length.px(12.3f);
        row.style.height = Length.px(100);
        row.style.paddingLeft = Length.px(2.1f);
        assertSizeInBothModes(row, Float.NaN, Float.NaN, LayoutInput.AXIS_BOTH, 12.3f, 100);
    }

    private static void assertSizeInBothModes(NodeState node, float knownWidth, float knownHeight, byte axis,
                                              float width, float height) {
        for (byte mode : new byte[] {LayoutInput.RUN_COMPUTE_SIZE, LayoutInput.RUN_PERFORM_LAYOUT}) {
            LayoutOutput output = FlexboxLayout.compute(new LayoutTransaction(node), node, new LayoutInput(
                mode, LayoutInput.SIZE_INHERENT, axis, knownWidth, knownHeight, Float.NaN, Float.NaN,
                AvailableSpace.maxContent(), AvailableSpace.maxContent(), false, false, Direction.LTR
            ));
            assertEquals(width, output.width);
            if (axis == LayoutInput.AXIS_BOTH) assertEquals(height, output.height);
        }
    }
}
