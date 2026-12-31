package dev.aika.guil;

import org.junit.jupiter.api.Test;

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
}
