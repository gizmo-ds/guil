package dev.aika.guil.internal;

import dev.aika.guil.AvailableSpace;
import dev.aika.guil.Baselines;
import dev.aika.guil.Direction;
import dev.aika.guil.Length;
import dev.aika.guil.Measure;
import dev.aika.guil.MeasureInput;
import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LeafBaselineTest {
    @Test
    void leafOffsetsBothBaselinesFromItsFinalContentBox() {
        NodeState node = new NodeState(this);
        node.style.paddingTop = Length.px(3);
        node.style.borderTop = Length.px(2);
        node.style.setMaxHeight(Length.px(30));
        node.measure = new Measure() {
            @Override
            public Size measure(MeasureInput input) {
                return new Size(10, 40);
            }

            @Override
            public Baselines baselines(MeasureInput input, Size contentBox) {
                assertEquals(new Size(10, 25), contentBox);
                return new Baselines(8, contentBox.height() - 2);
            }
        };

        LayoutOutput result = LeafLayout.compute(new LayoutInput(
            LayoutInput.RUN_PERFORM_LAYOUT, LayoutInput.SIZE_INHERENT, LayoutInput.AXIS_BOTH,
            Float.NaN, Float.NaN, Float.NaN, Float.NaN, AvailableSpace.maxContent(), AvailableSpace.maxContent(),
            false, false, Direction.LTR), node);

        assertEquals(13, result.firstBaselineY);
        assertEquals(28, result.lastBaselineY);
    }
}
