package dev.aika.guil;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StyleTypesTest {

    @Test
    void lengthFactoriesAndEquality() {
        assertEquals(Length.ZERO, Length.px(0.0f));
        assertEquals(Length.ZERO, Length.px(-0.0f));
        assertSame(Length.AUTO, Length.auto());

        Length px = Length.px(24.5f);
        assertTrue(px.isPx());
        assertEquals(24.5f, px.pixels());
        assertEquals(0f, px.percent());

        Length pct = Length.percent(50f);
        assertTrue(pct.isPercent());
        assertEquals(50f, pct.percent());

        Length calc = Length.calc(10f, -25f);
        assertTrue(calc.isCalc());
        assertEquals(10f, calc.pixels());
        assertEquals(-25f, calc.percent());

        assertThrows(IllegalArgumentException.class, () -> Length.px(Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> Length.percent(Float.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> Length.calc(Float.NaN, 10f));
        assertThrows(IllegalArgumentException.class, () -> Length.calc(10f, Float.NEGATIVE_INFINITY));
    }

    @Test
    void enumsContainExpectedConstants() {
        assertEquals(4, Display.values().length);
        assertEquals(3, Direction.values().length);
        assertEquals(2, Position.values().length);
        assertEquals(2, BoxSizing.values().length);
        assertEquals(4, Overflow.values().length);
        assertEquals(4, FlexDirection.values().length);
        assertEquals(3, FlexWrap.values().length);
        assertEquals(4, TextAlign.values().length);
        assertTrue(Align.values().length >= 13);
        assertTrue(Justify.values().length >= 15);
    }
}
