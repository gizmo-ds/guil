package dev.aika.guil.internal;

import dev.aika.guil.Align;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PositionedAxisTest {

    @Test
    void explicitUnsafeAlignmentCanOverflowTheContainingBlock() {
        assertEquals(-30f, simple(100, 10, 10, 0, 0, Align.UNSAFE_END).place(120).offset());
        assertEquals(0f, simple(100, 10, 10, 0, 0, Align.END).place(120).offset());
        assertEquals(10f, simple(100, 10, 10, 0, 0, Align.SAFE_END).place(120).offset());
    }

    private static final float EPS = 1e-4f;

    private static PositionedAxis axis(float size, float startInset, float endInset,
                                       float startMargin, float endMargin,
                                       PositionedAxis.StaticPosition anchor, Align alignment,
                                       boolean inline, boolean reversed, boolean scroll) {
        return new PositionedAxis(size, startInset, endInset, startMargin, endMargin,
            anchor, alignment, inline, reversed, scroll);
    }

    private static PositionedAxis.StaticPosition sp(float start, float end,
                                                    PositionedAxis.Edge edge, boolean safe) {
        return new PositionedAxis.StaticPosition(start, end, edge, safe);
    }

    private static PositionedAxis simple(float size, float startInset, float endInset,
                                         float startMargin, float endMargin, Align alignment) {
        return axis(size, startInset, endInset, startMargin, endMargin,
            sp(0, 0, PositionedAxis.Edge.START, false), alignment, false, false, false);
    }

    @Test
    void stretchSizeSubtractsNonAutoMargins() {
        assertEquals(68.0f, simple(100, 10, 10, 5, 7, Align.START).stretchSize(), EPS);
        // Auto margins are treated as zero.
        assertEquals(80.0f, simple(100, 10, 10, Float.NaN, Float.NaN, Align.START).stretchSize(), EPS);
        // Never negative.
        assertEquals(0.0f, simple(100, 90, 90, 5, 7, Align.START).stretchSize(), EPS);
    }

    @Test
    void bothInsetsSpecifiedOnlyWhenNeitherIsAuto() {
        assertTrue(simple(100, 10, 20, 0, 0, Align.START).bothInsetsSpecified());
        assertFalse(simple(100, Float.NaN, 20, 0, 0, Align.START).bothInsetsSpecified());
        assertFalse(simple(100, 10, Float.NaN, 0, 0, Align.START).bothInsetsSpecified());
        assertFalse(simple(100, Float.NaN, Float.NaN, 0, 0, Align.START).bothInsetsSpecified());
    }

    @Test
    void stretchesAutoSizeRequiresBothInsetsAndStretchOrNormal() {
        assertTrue(simple(100, 0, 0, 0, 0, Align.STRETCH).stretchesAutoSize(false));
        assertTrue(simple(100, 0, 0, 0, 0, Align.AUTO).stretchesAutoSize(false));
        assertFalse(simple(100, 0, 0, 0, 0, Align.AUTO).stretchesAutoSize(true));
        assertFalse(simple(100, 0, 0, 0, 0, Align.START).stretchesAutoSize(false));
        assertFalse(simple(100, Float.NaN, 0, 0, 0, Align.STRETCH).stretchesAutoSize(false));
    }

    @Test
    void placeWithBothInsetsAndFixedMargins() {
        // IMCB [10, 80], border box starts at 10 + 5.
        PositionedAxis.Placement p = simple(100, 10, 20, 5, 7, Align.START).place(30);
        assertEquals(15.0f, p.offset(), EPS);
        assertEquals(5.0f, p.startMargin(), EPS);
        assertEquals(7.0f, p.endMargin(), EPS);
    }

    @Test
    void placeWithStartInsetOnly() {
        // Lone auto end inset resolves to zero and is the weaker inset.
        PositionedAxis.Placement p = simple(100, 10, Float.NaN, 5, 7, Align.START).place(30);
        assertEquals(15.0f, p.offset(), EPS);
    }

    @Test
    void placeWithEndInsetOnly() {
        PositionedAxis.Placement p = simple(100, Float.NaN, 20, 5, 7, Align.START).place(30);
        assertEquals(43.0f, p.offset(), EPS);
    }

    @Test
    void placeWithBothInsetsAndAutoMarginsCenters() {
        // IMCB [10, 90], free space 50 -> 25 per margin, border box at 10 + 25.
        PositionedAxis.Placement p = simple(100, 10, 10, Float.NaN, Float.NaN, Align.START).place(30);
        assertEquals(35.0f, p.offset(), EPS);
        assertEquals(25.0f, p.startMargin(), EPS);
        assertEquals(25.0f, p.endMargin(), EPS);
    }

    @Test
    void placeWithBothInsetsAndAutoMarginsAbsorbsNegativeInlineSpace() {
        PositionedAxis inline = axis(100, 0, 0, Float.NaN, Float.NaN,
            sp(0, 0, PositionedAxis.Edge.START, false), Align.START, true, false, false);
        PositionedAxis.Placement ltr = inline.place(120);
        assertEquals(0.0f, ltr.offset(), EPS);
        assertEquals(0.0f, ltr.startMargin(), EPS);
        assertEquals(-20.0f, ltr.endMargin(), EPS);

        PositionedAxis reversed = axis(100, 0, 0, Float.NaN, Float.NaN,
            sp(0, 0, PositionedAxis.Edge.START, false), Align.START, true, true, false);
        PositionedAxis.Placement rtl = reversed.place(120);
        assertEquals(-20.0f, rtl.offset(), EPS);
        assertEquals(-20.0f, rtl.startMargin(), EPS);
        assertEquals(0.0f, rtl.endMargin(), EPS);
    }

    @Test
    void placeWithBothInsetsAutoUsesStaticAreaAlignment() {
        assertEquals(10.0f, placeStatic(PositionedAxis.Edge.START), EPS);
        assertEquals(30.0f, placeStatic(PositionedAxis.Edge.END), EPS);
        assertEquals(20.0f, placeStatic(PositionedAxis.Edge.CENTER), EPS);
    }

    private static float placeStatic(PositionedAxis.Edge edge) {
        PositionedAxis a = axis(200, Float.NaN, Float.NaN, 0, 0,
            sp(10, 50, edge, false), Align.START, false, false, false);
        return a.place(20).offset();
    }

    @Test
    void placeWithBothInsetsAutoSafeOverflowFallsBackToStartEdge() {
        PositionedAxis safe = axis(200, Float.NaN, Float.NaN, 0, 0,
            sp(10, 50, PositionedAxis.Edge.END, true), Align.START, false, false, false);
        assertEquals(0.0f, safe.place(100).offset(), EPS);

        PositionedAxis unsafe = axis(200, Float.NaN, Float.NaN, 0, 0,
            sp(10, 50, PositionedAxis.Edge.END, false), Align.START, false, false, false);
        assertEquals(-50.0f, unsafe.place(100).offset(), EPS);
    }

    @Test
    void placeWithBothInsetsFixedAlignmentFollowsPhysicalEdge() {
        assertEquals(80.0f, simple(100, 0, 0, 0, 0, Align.END).place(20).offset(), EPS);

        PositionedAxis reversed = axis(100, 0, 0, 0, 0,
            sp(0, 0, PositionedAxis.Edge.START, false), Align.END, false, true, false);
        assertEquals(0.0f, reversed.place(20).offset(), EPS);
    }

    @Test
    void placeWithBothInsetsFixedSafeFallsBackOnOverflow() {
        // 120 > IMCB 100 -> safe alignment falls back to the physical start edge.
        assertEquals(0.0f, simple(100, 0, 0, 0, 0, Align.SAFE_END).place(120).offset(), EPS);
    }

    @Test
    void placeDefaultOverflowClampsWithinLimitRect() {
        // IMCB [-20, 90], box 120 overflows: center is clamped to the limit rect [-20, 100].
        assertEquals(-20.0f, simple(100, -20, 10, 0, 0, Align.CENTER).place(120).offset(), EPS);
    }

    @Test
    void placeDefaultOverflowStartAlignsWhenLimitIsExceeded() {
        // IMCB [0, 100], box 150 exceeds the limit rect [0, 100] -> start-align.
        assertEquals(0.0f, simple(100, 0, 0, 0, 0, Align.END).place(150).offset(), EPS);
    }

    @Test
    void staticPositionTranslationShiftsArea() {
        PositionedAxis.StaticPosition p = sp(10, 50, PositionedAxis.Edge.CENTER, true).translated(7);
        assertEquals(17.0f, p.start(), EPS);
        assertEquals(57.0f, p.end(), EPS);
        assertEquals(PositionedAxis.Edge.CENTER, p.edge());
        assertTrue(p.safe());
    }
}
