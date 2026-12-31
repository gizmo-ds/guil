package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GcssIdentityStateTest {
    @Test
    void clearingAnOverrideRestoresTheControlType() {
        var dropdown = Ui.dropdown("One", "Two");
        assertType("button", Ui.button("Save"));
        assertType("dropdown", dropdown);
        assertType("button", dropdown.button());
        assertType("checkbox", Ui.checkbox());
        assertType("input", Ui.textField());
        assertType("scroll", Ui.scroll(Ui.text("Item")));
        assertType("text", Ui.text("Label"));
        assertType("custom", Ui.custom());
    }

    private static void assertType(String type, UiNode node) {
        assertEquals(type, node.styleType());
        assertEquals("alias", node.styleType("alias").styleType());
        assertEquals(type, node.styleType(null).styleType());
    }

    @Test
    void controlStatesSurviveTypeChangesAndRemounting() {
        var box = Ui.checkbox().checked(true);
        var field = Ui.textField().placeholder("Hint").styleType("alias");
        var other = Ui.custom().styleType("input");
        var root = Ui.column(box, field, other).styleSheet(GcssStyleSheet.parse("""
            checkbox:checked { background-color: #123456; }
            ::placeholder { color: #abcdef; }
            input:placeholder-shown { color: #654321; }
            """));
        try (UiRuntime runtime = new UiRuntime(scope -> root, () -> text -> new Size(6 * text.length(), 10), 180, 80)) {
            assertEquals(0xff123456, box.style().backgroundColor());
            root.remove(box).add(box);
            assertEquals(0xff123456, box.style().backgroundColor());
            box.checked(false);
            assertNull(box.style().backgroundColor());
            assertNull(other.style().placeholderColor());
            assertEquals(0xffabcdef, field.style().placeholderColor());
            assertNull(field.style().textColor());
            field.styleType(null);
            assertEquals(0xff654321, field.style().textColor());
            field.text("value");
            assertNull(field.style().textColor());
        }
    }
}
