package dev.aika.guil.internal;

import dev.aika.guil.AvailableSpace;
import dev.aika.guil.BoxSizing;
import dev.aika.guil.Direction;
import dev.aika.guil.Length;
import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LeafSizingTest {

    @Test
    void definiteHeightOverridesAspectRatioInBothModes() {
        NodeState leaf = new NodeState(null);
        leaf.style.width = Length.px(100);
        leaf.style.height = Length.px(20);
        leaf.style.aspectRatio = 2;

        assertSizeInBothModes(leaf, Float.NaN, 100, 20);
        assertSizeInBothModes(leaf, 120, 120, 20);
    }

    @Test
    void aspectRatioTransfersTheClampedContentBoxWidth() {
        NodeState leaf = new NodeState(null);
        leaf.style.boxSizing = BoxSizing.CONTENT_BOX;
        leaf.style.width = Length.px(80);
        leaf.style.maxWidth = Length.px(60);
        leaf.style.paddingRight = Length.px(20);
        leaf.style.borderTop = Length.px(4);
        leaf.style.aspectRatio = 2;

        assertSizeInBothModes(leaf, Float.NaN, 80, 34);
    }

    @Test
    void measuredHeightRespectsMaxHeightAfterAspectRatio() {
        NodeState leaf = new NodeState(null);
        leaf.style.aspectRatio = 2;
        leaf.style.maxHeight = Length.px(25);
        leaf.measure = input -> new Size(100, 10);

        assertSizeInBothModes(leaf, Float.NaN, 100, 25);
    }

    private static void assertSizeInBothModes(NodeState leaf, float knownWidth, float width, float height) {
        for (byte mode : new byte[] {LayoutInput.RUN_COMPUTE_SIZE, LayoutInput.RUN_PERFORM_LAYOUT}) {
            LayoutOutput output = LeafLayout.compute(new LayoutInput(
                mode, LayoutInput.SIZE_INHERENT, LayoutInput.AXIS_BOTH,
                knownWidth, Float.NaN, Float.NaN, Float.NaN,
                AvailableSpace.maxContent(), AvailableSpace.maxContent(), false, false, Direction.LTR
            ), leaf);
            assertEquals(width, output.width);
            assertEquals(height, output.height);
        }
    }
}
