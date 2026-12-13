package dev.aika.guil.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class UiStyleTest {
    @Test
    void clearsColorOverridesIndependently() {
        UiStyle original = UiStyle.builder().textColor(1).disabledTextColor(2)
            .backgroundColor(3).hoverBackgroundColor(4).pressedBackgroundColor(5)
            .disabledBackgroundColor(6).focusOutlineColor(7).borderColor(8).build();
        UiStyle first = original.toBuilder().textColor(null).hoverBackgroundColor(null)
            .disabledBackgroundColor(null).borderColor(null).build();
        assertNull(first.textColor());
        assertEquals(2, first.disabledTextColor());
        assertEquals(3, first.backgroundColor());
        assertNull(first.hoverBackgroundColor());
        assertEquals(5, first.pressedBackgroundColor());
        assertNull(first.disabledBackgroundColor());
        assertEquals(7, first.focusOutlineColor());
        assertNull(first.borderColor());

        UiStyle second = original.toBuilder().disabledTextColor(null).backgroundColor(null)
            .pressedBackgroundColor(null).focusOutlineColor(null).build();
        assertEquals(1, second.textColor());
        assertNull(second.disabledTextColor());
        assertNull(second.backgroundColor());
        assertEquals(4, second.hoverBackgroundColor());
        assertNull(second.pressedBackgroundColor());
        assertEquals(6, second.disabledBackgroundColor());
        assertNull(second.focusOutlineColor());
        assertEquals(8, second.borderColor());

        UiStyle cleared = original.toBuilder().noBackground().inheritTextColor().build();
        assertNull(cleared.textColor());
        assertEquals(2, cleared.disabledTextColor());
        assertNull(cleared.backgroundColor());
        assertNull(cleared.hoverBackgroundColor());
        assertNull(cleared.pressedBackgroundColor());
        assertNull(cleared.disabledBackgroundColor());
    }
}
