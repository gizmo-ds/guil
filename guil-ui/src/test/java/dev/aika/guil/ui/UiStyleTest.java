package dev.aika.guil.ui;

import dev.aika.guil.Display;
import dev.aika.guil.Length;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class UiStyleTest {
    @Test
    void clearsColorOverridesIndependently() {
        UiStyle original = UiStyle.builder().textColor(1).placeholderColor(2)
            .backgroundColor(3).focusOutlineColor(7).borderColor(8).build();
        UiStyle first = original.toBuilder().textColor(null).borderColor(null).build();
        assertNull(first.textColor());
        assertEquals(2, first.placeholderColor());
        assertEquals(3, first.backgroundColor());
        assertEquals(7, first.focusOutlineColor());
        assertNull(first.borderColor());

        UiStyle second = original.toBuilder().placeholderColor(null).noBackground().focusOutlineColor(null).build();
        assertEquals(1, second.textColor());
        assertNull(second.placeholderColor());
        assertNull(second.backgroundColor());
        assertNull(second.focusOutlineColor());
        assertEquals(8, second.borderColor());
    }

    @Test
    void explicitDefaultsRemainDistinctFromUnspecifiedValuesAcrossSnapshots() {
        UiStyle defaults = UiStyle.builder().padding(5).textColor(1).property("fill", 2).clearDeclarations().build();
        assertFalse(defaults.declares("padding-left"));
        assertFalse(defaults.declares("color"));
        assertFalse(defaults.declares("fill"));
        UiStyle explicit = defaults.toBuilder().layout(l -> l.paddingLeft(5).marginTop(0).display(Display.FLEX))
            .border(0).clip(false).textColor(null).property("fill", 2).build().toBuilder().build();
        assertEquals(defaults.layoutStyle(), explicit.layoutStyle());
        assertTrue(explicit.declares("padding-left"));
        assertFalse(explicit.declares("padding-top"));
        assertTrue(explicit.declares("margin-top"));
        assertTrue(explicit.declares("display"));
        assertTrue(explicit.declares("border-bottom-width"));
        assertTrue(explicit.declares("clip"));
        assertTrue(explicit.declares("color"));
        assertTrue(explicit.declares("fill"));
    }

    @Test
    void laterDefaultsDoNotReplaceExplicitValuesOrBecomeDeclarations() {
        UiStyle control = UiStyle.fromLayout(UiStyle.builder().size(40, 20).build().layoutStyle());
        UiStyle explicit = control.toBuilder().paddingLeft(0).textColor(null).property("fill", 3).build();
        UiStyle result = explicit.toBuilder().width(80).padding(5).textColor(1).property("fill", 2)
            .property("other", 4).restoreDeclarations(explicit).build();
        assertEquals(Length.px(80), result.layoutStyle().width());
        assertEquals(Length.px(20), result.layoutStyle().height());
        assertEquals(Length.px(0), result.layoutStyle().paddingLeft());
        assertEquals(Length.px(5), result.layoutStyle().paddingRight());
        assertNull(result.textColor());
        assertEquals(3, result.property("fill", Integer.class));
        assertEquals(4, result.property("other", Integer.class));
        assertTrue(result.declares("padding-left"));
        assertTrue(result.declares("color"));
        assertTrue(result.declares("fill"));
        assertFalse(result.declares("other"));
        assertFalse(result.declares("width"));
        assertFalse(result.declares("padding-right"));
    }

    @Test
    void copyingLonghandsPreservesOtherEdgesAndClearsAbsentValues() {
        UiStyle source = UiStyle.builder().columns(3).paddingLeft(2).build();
        UiStyle.Builder target = UiStyle.builder().padding(7).textShadow(true).property("fill", 1).aspectRatio(2);
        source.copyProperty("grid-template-columns", target);
        source.copyProperty("padding-left", target);
        source.copyProperty("text-shadow", target);
        source.copyProperty("fill", target);
        source.copyProperty("aspect-ratio", target);
        UiStyle result = target.build();
        assertEquals(source.layoutStyle().columnTemplate(), result.layoutStyle().columnTemplate());
        assertEquals(Length.px(2), result.layoutStyle().paddingLeft());
        assertEquals(Length.px(7), result.layoutStyle().paddingTop());
        assertNull(result.textShadow());
        assertNull(result.property("fill", Integer.class));
        assertTrue(result.layoutStyle().aspectRatio().isEmpty());
    }
}
