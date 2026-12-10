package dev.aika.guil.internal;

import dev.aika.guil.AvailableSpace;
import dev.aika.guil.Direction;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class LayoutCacheTest {

    @Test
    void recentlyUsedMeasurementGetsASecondChance() {
        LayoutCache cache = new LayoutCache();
        for (int width = 0; width < 10; width++) {
            cache.store(input(width, LayoutInput.AXIS_HORIZONTAL), 0, LayoutOutput.fromOuterSize(width, 0));
        }

        assertEquals(1f, cache.get(input(1, LayoutInput.AXIS_HORIZONTAL), 0).width);
        cache.store(input(1, LayoutInput.AXIS_VERTICAL), 0, LayoutOutput.fromOuterSize(1, 5));

        assertEquals(0f, cache.get(input(1, LayoutInput.AXIS_HORIZONTAL), 0).height);
        assertEquals(5f, cache.get(input(1, LayoutInput.AXIS_VERTICAL), 0).height);
        assertNull(cache.get(input(2, LayoutInput.AXIS_HORIZONTAL), 0));

        cache.clear();
        cache.store(input(2, LayoutInput.AXIS_HORIZONTAL), 0, LayoutOutput.fromOuterSize(2, 0));
        assertEquals(2f, cache.get(input(2, LayoutInput.AXIS_HORIZONTAL), 0).width);
        assertNull(cache.get(input(1, LayoutInput.AXIS_HORIZONTAL), 0));
    }

    private static LayoutInput input(float width, byte axis) {
        return new LayoutInput(
            LayoutInput.RUN_COMPUTE_SIZE, LayoutInput.SIZE_INHERENT, axis,
            width, Float.NaN, Float.NaN, Float.NaN,
            AvailableSpace.maxContent(), AvailableSpace.maxContent(), false, false, Direction.LTR
        );
    }
}
