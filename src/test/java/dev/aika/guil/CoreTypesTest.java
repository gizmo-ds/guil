package dev.aika.guil;

import org.junit.jupiter.api.Test;

import java.util.OptionalDouble;

import static org.junit.jupiter.api.Assertions.*;

class CoreTypesTest {

    @Test
    void availableSpaceFactoriesAndValidation() {
        AvailableSpace.Definite definite = AvailableSpace.available(320.5f);
        assertEquals(320.5f, definite.value());
        assertSame(AvailableSpace.Intrinsic.MIN_CONTENT, AvailableSpace.minContent());
        assertSame(AvailableSpace.Intrinsic.MAX_CONTENT, AvailableSpace.maxContent());

        assertThrows(IllegalArgumentException.class, () -> AvailableSpace.available(Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> AvailableSpace.available(Float.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> AvailableSpace.available(Float.NEGATIVE_INFINITY));
    }

    @Test
    void layoutOptionsConstants() {
        assertTrue(LayoutOptions.DEFAULT.round());
        assertFalse(LayoutOptions.UNROUNDED.round());
    }

    @Test
    void layoutAndMeasureInputRecords() {
        var layout = new Layout(
            0, 1f, 2f, 100f, 50f, 90f, 40f, 0f, 0f,
            Edges.ZERO, Edges.ZERO, Edges.ZERO
        );
        assertEquals(100f, layout.width());
        assertEquals(0f, layout.padding().horizontalSum());

        var input = new MeasureInput(
            OptionalDouble.of(100.0),
            OptionalDouble.empty(),
            AvailableSpace.available(76f),
            AvailableSpace.maxContent()
        );
        assertEquals(100.0, input.knownWidth().orElseThrow());
        assertTrue(input.knownHeight().isEmpty());
    }
}
