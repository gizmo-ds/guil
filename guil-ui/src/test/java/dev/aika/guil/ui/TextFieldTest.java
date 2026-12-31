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
            assertTrue(runtime.keyDown(UiKey.TAB, 0));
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
            assertTrue(runtime.keyDown(UiKey.TAB, 0));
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
        try (UiRuntime runtime = new UiRuntime(scope -> {
            TextField field = Ui.textField().text("one two");
            fieldRef.set(field);
            return field;
        }, host, 120, 30)) {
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
        }
    }

    @Test
    void overflowClickUsesUnclippedContentGeometryAcrossPaintAndAncestorClip() {
        AtomicReference<TextField> fieldRef = new AtomicReference<>();
        AtomicReference<UiNode> clipRef = new AtomicReference<>();
        UiHost host = () -> s -> new Size(s.codePointCount(0, s.length()) * 10, 10);
        UiRuntime runtime = new UiRuntime(scope -> {
            TextField field = Ui.textField().text("abcdefghij").style(s -> s.minWidth(80));
            UiNode clip = Ui.column(field).style(style -> style.width(40).height(24).clip());
            fieldRef.set(field);
            clipRef.set(clip);
            return clip;
        }, host, 120, 40);
        PaintCanvas canvas = new PaintCanvas() {
            @Override public void fillRect(int left, int top, int right, int bottom, int argb) { }
            @Override public void drawText(String text, int x, int y, int argb, boolean shadow) { }
            @Override public void pushClip(int left, int top, int right, int bottom) { }
            @Override public void popClip() { }
        };
        try (runtime) {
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
        }
    }

    @Test
    void textSetterFiltersLineBreaksAndControlsAndRejectsSurrogatesOnCharTyped() {
        TextField field = Ui.textField().text("a\r\nb\u0001c");
        assertEquals("abc", field.text());
        assertFalse(field.onCharTyped(Character.MIN_SURROGATE));
        assertEquals("abc", field.text());
    }

    @Test
    void placeholderStateTracksTypedAndProgrammaticChangesInBothEditors() {
        for (TextEditor<?> editor : java.util.List.<TextEditor<?>>of(Ui.textField(), Ui.textArea())) {
            editor.styleSheet(GcssStyleSheet.parse("""
                :placeholder-shown { color: #123456; }
                :placeholder-shown::placeholder { color: #abcdef; }
                """));
            try (UiRuntime runtime = new UiRuntime(scope -> editor, () -> text -> new Size(text.length() * 6, 10), 120, 60)) {
                assertNull(editor.style().textColor());
                editor.placeholder("Hint");
                assertEquals(0xff123456, editor.style().textColor());
                assertEquals(0xffabcdef, editor.style().placeholderColor());
                assertTrue(runtime.focus(editor));
                assertTrue(runtime.charTyped('x'));
                assertNull(editor.style().textColor());
                assertNull(editor.style().placeholderColor());
                assertTrue(runtime.keyDown(UiKey.BACKSPACE, 0));
                assertEquals(0xff123456, editor.style().textColor());
                editor.text("xyz");
                assertNull(editor.style().textColor());
                editor.maxLength(0);
                assertEquals(0xff123456, editor.style().textColor());
                editor.placeholder("");
                assertNull(editor.style().textColor());
            }
        }
    }

    @Test
    void placeholderAndMaxLengthRejectMutationsDuringPaint() {
        TextField field = Ui.textField();
        TextArea area = Ui.textArea();
        field.painter(ctx -> {
            assertThrows(IllegalStateException.class, () -> field.placeholder("x"));
            assertThrows(IllegalStateException.class, () -> field.maxLength(4));
        });
        area.painter(ctx -> {
            assertThrows(IllegalStateException.class, () -> area.placeholder("x"));
            assertThrows(IllegalStateException.class, () -> area.maxLength(4));
        });
        PaintCanvas canvas = new PaintCanvas() {
            @Override public void fillRect(int left, int top, int right, int bottom, int argb) { }
            @Override public void drawText(String text, int x, int y, int argb, boolean shadow) { }
            @Override public void pushClip(int left, int top, int right, int bottom) { }
            @Override public void popClip() { }
        };
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.column(field, area),
            () -> s -> new Size(s.length() * 6, 10), 200, 120)) {
            runtime.render(canvas, 0, 0);
        }
    }
}
