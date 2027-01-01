package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PopupControllerTest {
    private static final UiHost HOST = () -> text -> new Size(text.length() * 6, 10);

    @Test
    void disablingDuringOptionMountDoesNotLeaveABlockingModal() {
        Dropdown<String> dropdown = Ui.dropdown("A");
        dropdown.optionContent(value -> new Button(value) {
            @Override void onMount(UiRuntime owner) { dropdown.disabled(true); }
        });
        try (UiRuntime runtime = new UiRuntime(scope -> dropdown, HOST, 160, 100)) {
            assertTrue(runtime.focus(dropdown.button()));
            assertTrue(runtime.keyDown(UiKey.ENTER));
            assertTrue(dropdown.button().disabled());
            assertFalse(dropdown.isOpen());
            assertNull(dropdown.attribute("open"));
            assertEquals("false", dropdown.attribute("aria-expanded"));
            dropdown.disabled(false);
            assertTrue(runtime.focus(dropdown.button()));
        }
    }

    @Test
    void failedMenuLayoutPreservesCauseAndAllowsReopening() {
        RuntimeException layoutFailure = new RuntimeException("layout");
        RuntimeException cleanupFailure = new RuntimeException("unmount");
        Dropdown<String> dropdown = Ui.dropdown("A").optionContent(value -> new Button(value) {
            @Override void onAfterLayout() { throw layoutFailure; }
            @Override void onUnmount() { throw cleanupFailure; }
        });
        try (UiRuntime runtime = new UiRuntime(scope -> dropdown, HOST, 160, 100)) {
            assertTrue(runtime.focus(dropdown.button(), true));
            assertSame(layoutFailure, assertThrows(RuntimeException.class, () -> runtime.keyDown(UiKey.ENTER)));
            assertArrayEquals(new Throwable[]{cleanupFailure}, layoutFailure.getSuppressed());
            assertFalse(dropdown.isOpen());
            assertNull(dropdown.attribute("open"));
            assertEquals("false", dropdown.attribute("aria-expanded"));
            assertSame(dropdown.button(), runtime.focused());
            assertTrue(runtime.focusVisible());
            dropdown.optionContent(Ui::text);
            assertTrue(runtime.keyDown(UiKey.ENTER));
            assertTrue(dropdown.isOpen());
            assertEquals("", dropdown.attribute("open"));
            assertEquals("true", dropdown.attribute("aria-expanded"));
        }
    }

    @Test
    void rollbackCanReopenAndUnmountDiscardsOnlyTheNewDraft() {
        int replacement = 0xff336699;
        List<Integer> previews = new ArrayList<>();
        ColorField field = Ui.colorField(0xff123456).onCommit(color -> fail("Unexpected commit"));
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.column(field), HOST, 360, 320)) {
            field.onPreview(color -> {
                previews.add(color);
                if (color != replacement) return;
                assertFalse(field.isOpen());
                assertNull(field.attribute("open"));
                assertEquals("false", field.attribute("aria-expanded"));
                if (previews.size() == 2) assertTrue(runtime.keyDown(UiKey.ENTER));
            });
            assertTrue(runtime.focus(field.button(), true));
            assertTrue(runtime.keyDown(UiKey.ENTER));
            assertTrue(runtime.keyDown(UiKey.LEFT));
            field.value(replacement);
            assertTrue(field.isOpen());
            assertEquals("", field.attribute("open"));
            assertEquals("true", field.attribute("aria-expanded"));
            assertTrue(runtime.keyDown(UiKey.LEFT));
            runtime.root().clearChildren();
            assertFalse(field.isOpen());
            assertEquals(4, previews.size());
            assertEquals(replacement, previews.get(3));
            assertEquals(replacement, field.value());
        }
    }
}
