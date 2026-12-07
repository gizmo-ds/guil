package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class TextFieldTest {
    @Test
    void editsByUnicodeCodePointAndEnforcesCodePointLimit() {
        TextField field = Ui.textField().maxLength(2);
        try (UiRuntime runtime = new UiRuntime(scope -> field, () -> text -> new Size(text.length(), 10), 120, 30)) {
            assertTrue(runtime.keyDown(UiKey.TAB, false));
            assertTrue(runtime.charTyped(0x1F600));
            assertTrue(runtime.charTyped('x'));
            assertTrue(runtime.charTyped('y'));
            assertFalse(runtime.charTyped(Character.MIN_SURROGATE));
            assertEquals("😀x", field.text());
            assertEquals(3, field.cursor());
            assertTrue(runtime.keyDown(UiKey.LEFT, 0));
            assertEquals(2, field.cursor());
            assertTrue(runtime.keyDown(UiKey.BACKSPACE, 0));
            assertEquals("x", field.text());
            assertEquals(0, field.cursor());
        }
    }

    @Test
    void cutAndPasteWorkWithTheRuntimeLocalClipboard() {
        TextField field = Ui.textField().text("hello");
        try (UiRuntime runtime = new UiRuntime(scope -> field, () -> text -> new Size(text.length(), 10), 120, 30)) {
            assertTrue(runtime.keyDown(UiKey.TAB, false));
            assertTrue(runtime.keyDown(UiKey.A, KeyModifiers.CONTROL));
            assertTrue(runtime.keyDown(UiKey.X, KeyModifiers.CONTROL));
            assertEquals("", field.text());
            assertTrue(runtime.keyDown(UiKey.V, KeyModifiers.CONTROL));
            assertEquals("hello", field.text());
        }
    }

    @Test
    void commandSelectionCopyCutPasteAndControlFiltering() {
        AtomicReference<String> clipboard = new AtomicReference<>("");
        UiHost host = new UiHost() {
            @Override public TextMeasurer textMeasurer() { return s -> new Size(s.length(), 10); }
            @Override public String clipboardText() { return clipboard.get(); }
            @Override public void clipboardText(String value) { clipboard.set(value); }
        };
        AtomicReference<TextField> fieldRef = new AtomicReference<>();
        UiRuntime runtime = new UiRuntime(scope -> {
            TextField field = Ui.textField().text("one two");
            fieldRef.set(field);
            return field;
        }, host, 120, 30);
        try {
            TextField field = fieldRef.get();
            UiRect bounds = field.bounds();
            assertTrue(runtime.mouseDown(bounds.left() + 2, bounds.top() + 2, 0));
            assertTrue(runtime.keyDown(UiKey.A, KeyModifiers.CONTROL));
            assertTrue(runtime.keyDown(UiKey.C, KeyModifiers.CONTROL));
            assertEquals("one two", clipboard.get());
            assertTrue(runtime.keyDown(UiKey.X, KeyModifiers.CONTROL));
            assertEquals("", field.text());
            clipboard.set("a\nb\u0001c");
            assertTrue(runtime.keyDown(UiKey.V, KeyModifiers.CONTROL));
            assertEquals("abc", field.text());
            assertTrue(runtime.keyDown(UiKey.A, KeyModifiers.CONTROL));
            clipboard.set("\n\u0001");
            assertTrue(runtime.keyDown(UiKey.V, KeyModifiers.CONTROL));
            assertEquals("abc", field.text(), "filtered-only paste must preserve the selection and text");
        } finally {
            runtime.close();
        }
    }

    @Test
    void overflowClickUsesUnclippedContentGeometryAcrossPaintAndAncestorClip() {
        AtomicReference<TextField> fieldRef = new AtomicReference<>();
        AtomicReference<UiNode> clipRef = new AtomicReference<>();
        UiHost host = () -> s -> new Size(s.codePointCount(0, s.length()) * 10, 10);
        UiRuntime runtime = new UiRuntime(scope -> {
            TextField field = Ui.textField().text("abcdefghij");
            UiNode clip = Ui.column(field).style(style -> style.width(40).height(24).clip());
            fieldRef.set(field);
            clipRef.set(clip);
            return clip;
        }, host, 120, 40);
        PaintCanvas canvas = new PaintCanvas() {
            @Override public void fillRect(int left, int top, int right, int bottom, int argb) { }
            @Override public void drawText(String text, int x, int y, int argb) { }
            @Override public void pushClip(int left, int top, int right, int bottom) { }
            @Override public void popClip() { }
        };
        try {
            UiRect clipBounds = clipRef.get().bounds();
            UiRect fieldBounds = fieldRef.get().bounds();
            double x = clipBounds.right() - 1;
            double y = fieldBounds.top() + fieldBounds.height() / 2.0;
            assertTrue(runtime.mouseDown(x, y, 0));
            assertTrue(runtime.keyDown(UiKey.END, 0));
            runtime.render(canvas, 0, 0);
            assertTrue(runtime.mouseDown(x, y, 0));
            int cursorAfterPaint = fieldRef.get().cursor();
            runtime.render(canvas, 0, 0);
            assertTrue(runtime.mouseDown(x, y, 0));
            assertEquals(cursorAfterPaint, fieldRef.get().cursor(), "paint clipping must not change the click mapping");
            assertTrue(cursorAfterPaint < fieldRef.get().text().length(), "the clipped right edge maps within the visible overflow portion");
        } finally {
            runtime.close();
        }
    }
}
