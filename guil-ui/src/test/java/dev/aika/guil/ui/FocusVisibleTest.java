package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class FocusVisibleTest {
    private static final UiHost HOST = () -> text -> new Size(text.length() * 6f, 10);
    private static final PaintCanvas CANVAS = new PaintCanvas() {
        @Override public void fillRect(int left, int top, int right, int bottom, int argb) {}
        @Override public void drawText(String text, int x, int y, int argb, boolean shadow) {}
        @Override public void pushClip(int left, int top, int right, int bottom) {}
        @Override public void popClip() {}
    };

    @Test
    void explicitFocusVisibilityReachesOnlyTheFocusedPainter() {
        AtomicReference<PaintContext> first = new AtomicReference<>();
        AtomicReference<PaintContext> second = new AtomicReference<>();
        UiNode node = Ui.custom(first::set).focusable(true).style(s -> s.size(20, 20));
        UiNode sibling = Ui.custom(second::set).style(s -> s.size(20, 20));
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.row(node, sibling), HOST, 80, 50)) {
            assertTrue(runtime.focus(node, true));
            assertTrue(runtime.focusVisible());
            runtime.render(CANVAS);
            assertTrue(first.get().focusVisible());
            assertFalse(second.get().focusVisible());

            assertTrue(runtime.focus(node));
            assertFalse(runtime.focusVisible());
            runtime.render(CANVAS);
            assertTrue(first.get().focused());
            assertFalse(first.get().focusVisible());
        }
    }

    @Test
    void tabAndHandledArrowsShowFocusAndMousePressHidesIt() {
        Slider slider = Ui.slider(0, 10).value(5);
        try (UiRuntime runtime = new UiRuntime(scope -> slider, HOST, 100, 40)) {
            assertTrue(runtime.keyDown(UiKey.TAB, 0));
            assertTrue(runtime.focusVisible());
            assertTrue(runtime.mouseDown(40, 5, 0));
            assertSame(slider, runtime.focused());
            assertFalse(runtime.focusVisible());
            runtime.mouseUp(40, 5, 0);
            assertTrue(runtime.keyDown(UiKey.RIGHT, 0));
            assertTrue(runtime.focusVisible());
            runtime.clearFocus();
            assertFalse(runtime.focusVisible());
        }
    }

    @Test
    void modalSwallowingAnArrowPreservesVisibilityAndCloseRestoresPreviousState() {
        Button base = Ui.button("base");
        try (UiRuntime runtime = new UiRuntime(scope -> base, HOST, 100, 50)) {
            for (boolean visible : new boolean[]{true, false}) {
                assertTrue(runtime.focus(base, visible));
                Button dialog = Ui.button("dialog");
                try (UiOverlay modal = runtime.showModal(dialog, 0, 0)) {
                    assertTrue(runtime.focus(dialog, !visible));
                    assertTrue(runtime.keyDown(UiKey.RIGHT, 0));
                    assertEquals(!visible, runtime.focusVisible());
                }
                assertSame(base, runtime.focused());
                assertEquals(visible, runtime.focusVisible());
            }
        }
    }

    @Test
    void closingUnfocusedModalsOutOfOrderRestoresNavigationFocus() {
        Button base = Ui.button("base");
        try (UiRuntime runtime = new UiRuntime(scope -> base, HOST, 100, 50)) {
            assertTrue(runtime.focus(base, true));
            UiOverlay first = runtime.showModal(Ui.row(), 0, 0);
            UiOverlay second = runtime.showModal(Ui.row(), 0, 0);
            first.close();
            assertNull(runtime.focused());
            second.close();
            assertSame(base, runtime.focused());
            assertTrue(runtime.focusVisible());
        }
    }
}
