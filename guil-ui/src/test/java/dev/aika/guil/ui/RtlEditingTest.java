package dev.aika.guil.ui;

import dev.aika.guil.Direction;
import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RtlEditingTest {
    private static final UiHost HOST = () -> s -> new Size(s.codePointCount(0, s.length()) * 10, 10);

    @Test
    void fieldAlignsPlaceholderAndMirrorsSelectionAndClicks() {
        TextField field = Ui.textField().placeholder("שם").style(s -> s.width(160).direction(Direction.RTL));
        try (UiRuntime runtime = new UiRuntime(scope -> field, HOST, 160, 40)) {
            Canvas canvas = new Canvas();
            runtime.keyDown(UiKey.TAB, 0);
            runtime.render(canvas, 0, 0);
            UiRect box = field.contentBounds();
            int right = box.right();
            assertEquals(List.of(right - 20), canvas.origins);
            assertTrue(canvas.spans.contains(List.of(right - 1, right)));
            field.text("אבגד");
            runtime.mouseDown(right - 10, box.top() + 2, 0);
            assertEquals(1, field.cursor());
            runtime.keyDown(UiKey.LEFT, KeyModifiers.SHIFT);
            assertEquals(2, field.cursor());
            runtime.render(canvas, 0, 0);
            assertEquals(right - 40, canvas.origins.get(1));
            assertTrue(canvas.spans.contains(List.of(right - 20, right - 10)));
            runtime.keyDown(UiKey.RIGHT, 0);
            assertEquals(1, field.cursor());
            runtime.keyDown(UiKey.LEFT, KeyModifiers.CONTROL);
            assertEquals(4, field.cursor());
        }
    }

    @Test
    void latinAndNumericLinesRetainLeftToRightEditing() {
        for (String value : List.of("abc", "123", "١٢٣")) {
            TextField field = Ui.textField().text(value).style(s -> s.direction(Direction.RTL));
            try (UiRuntime runtime = new UiRuntime(scope -> field, HOST, 160, 40)) {
                UiRect box = field.contentBounds();
                runtime.mouseDown(box.right() - 20, box.top() + 2, 0);
                assertEquals(1, field.cursor());
                runtime.keyDown(UiKey.RIGHT, 0);
                assertEquals(2, field.cursor());
            }
        }
    }

    @Test
    void areaPreservesVisualColumnAcrossDirectionsAndScrollsFromRight() {
        TextArea area = new TextArea().text("אבג\n1234\n" + "ש".repeat(40))
            .style(s -> s.direction(Direction.RTL).size(180, 70));
        try (UiRuntime runtime = new UiRuntime(scope -> area, HOST, 180, 70)) {
            UiRect box = area.contentBounds();
            Canvas canvas = new Canvas();
            runtime.render(canvas, 0, 0);
            assertEquals(List.of(box.right() - 30, box.right() - 40, box.right() - 400), canvas.origins);
            runtime.mouseDown(box.right() - 10, box.top() + 2, 0);
            assertEquals(1, area.cursor());
            runtime.keyDown(UiKey.DOWN, 0);
            assertEquals(7, area.cursor());
            runtime.keyDown(UiKey.DOWN, 0);
            assertEquals(10, area.cursor());
            runtime.keyDown(UiKey.END, 0);
            assertTrue(area.scrollX() > 0);
            runtime.mouseDown(box.left() + 11, box.top() + 22, 0);
            assertEquals(area.text().length() - 1, area.cursor());
            runtime.keyDown(UiKey.HOME, 0);
            assertEquals(0, area.scrollX());
        }
    }

    @Test
    void oppositeWritingDirectionsStopHorizontalMovementAtTheLineBreak() {
        for (String value : List.of("مرحبا\nhello", "hello\nمرحبا")) {
            UiKey forward = value.startsWith("hello") ? UiKey.RIGHT : UiKey.LEFT;
            TextArea area = new TextArea().text(value).style(s -> s.direction(Direction.RTL));
            try (UiRuntime runtime = new UiRuntime(scope -> area, HOST, 180, 70)) {
                runtime.keyDown(UiKey.TAB, 0);
                runtime.keyDown(UiKey.HOME, KeyModifiers.CONTROL);
                runtime.keyDown(UiKey.END, 0);
                for (int modifier : List.of(0, 0, KeyModifiers.SHIFT, KeyModifiers.CONTROL)) {
                    runtime.keyDown(forward, modifier);
                    assertEquals(5, area.cursor());
                }
                runtime.keyDown(UiKey.DOWN, 0);
                runtime.keyDown(UiKey.HOME, 0);
                runtime.keyDown(forward, 0);
                assertEquals(6, area.cursor());
            }
        }
    }

    @Test
    void sameDirectionArrowsStillCrossLineBreaks() {
        TextArea area = new TextArea().text("אב\nגד").style(s -> s.direction(Direction.RTL));
        try (UiRuntime runtime = new UiRuntime(scope -> area, HOST, 180, 70)) {
            runtime.keyDown(UiKey.TAB, 0);
            runtime.keyDown(UiKey.HOME, KeyModifiers.CONTROL);
            runtime.keyDown(UiKey.END, 0);
            runtime.keyDown(UiKey.LEFT, 0);
            assertEquals(3, area.cursor());
            runtime.keyDown(UiKey.RIGHT, 0);
            assertEquals(2, area.cursor());
        }
    }

    @Test
    void editorsPreserveStyledAndNativePlaceholdersUntilTyping() {
        int accent = 0xFF123456;
        RichText hint = RichText.builder().append("שם").append("A", accent).append("B").build();
        for (TextEditor<?> editor : List.<TextEditor<?>>of(Ui.textField(), Ui.textArea())) {
            editor.placeholder(hint).style(s -> s.width(160).direction(Direction.RTL));
            try (UiRuntime runtime = new UiRuntime(scope -> editor, HOST, 160, 60)) {
                Canvas rich = new Canvas();
                runtime.render(rich);
                int right = editor.contentBounds().right();
                int fallback = runtime.theme().placeholderColor();
                assertEquals(List.of(right - 20, right - 40, right - 30), rich.origins);
                assertEquals(List.of(fallback, accent, fallback), rich.colors);
                assertSame(hint, editor.placeholder());

                HostText nativeHint = new HostText() {
                    public Size measure(float width, boolean wrap) { return new Size(10, 10); }
                    public void paint(PaintContext ctx, UiRect box, boolean wrap, TextHorizontalAlign align) {
                        assertFalse(wrap);
                        assertEquals(TextHorizontalAlign.END, align);
                        ctx.canvas().drawText("N", box.right() - 10, box.top(), ctx.textColor(), ctx.textShadow());
                    }
                };
                editor.styleSheet(GcssStyleSheet.parse(":placeholder-shown { background-color: #234567; }"));
                editor.placeholder(nativeHint);
                assertSame(nativeHint, editor.placeholder());
                assertEquals(0xff234567, editor.style().backgroundColor());
                Canvas nativeCanvas = new Canvas();
                runtime.render(nativeCanvas);
                assertEquals(List.of(right - 10), nativeCanvas.origins);
                assertEquals(List.of(fallback), nativeCanvas.colors);
                editor.text("abc");
                assertNull(editor.style().backgroundColor());
                Canvas typed = new Canvas();
                runtime.render(typed);
                assertEquals(List.of(right - 30), typed.origins);
            }
        }
    }

    @Test
    void alignedTransformedTextKeepsSourceOffsetsAndStyledSelectionAndCaret() {
        for (TextEditor<?> editor : List.<TextEditor<?>>of(Ui.textField(), Ui.textArea())) {
            editor.text("aßb").style(s -> s.size(160, 40)).styleSheet(GcssStyleSheet.parse("""
                input, textarea { text-transform: uppercase; text-align: right; letter-spacing: 2px; }
                ::part(selection) { background-color: #2468ac; }
                ::part(caret) { background-color: #fedcba; }
                """));
            try (UiRuntime runtime = new UiRuntime(scope -> editor, HOST, 160, 40)) {
                int right = editor.contentBounds().right();
                int y = editor.contentBounds().top() + 2;
                assertTrue(runtime.mouseDown(right - 36, y, 0));
                assertTrue(runtime.mouseUp(right - 36, y, 0));
                assertEquals(1, editor.cursor());
                assertTrue(runtime.keyDown(UiKey.RIGHT, KeyModifiers.SHIFT));
                assertEquals(2, editor.cursor());
                Canvas selected = new Canvas();
                runtime.render(selected);
                assertEquals(List.of("A", "S", "S", "B"), selected.texts);
                assertEquals(List.of(right - 48, right - 36, right - 24, right - 12), selected.origins);
                assertEquals(List.of(right - 36, right - 12), selected.spans.get(selected.inks.indexOf(0xff2468ac)));
                assertEquals(List.of(right - 12, right - 11), selected.spans.get(selected.inks.indexOf(0xfffedcba)));
                assertTrue(runtime.keyDown(UiKey.X, KeyModifiers.CONTROL));
                assertEquals("ß", runtime.clipboardText());
                assertEquals("ab", editor.text());
            }
        }
    }

    private static final class Canvas implements PaintCanvas {
        final List<Integer> origins = new ArrayList<>();
        final List<String> texts = new ArrayList<>();
        final List<Integer> inks = new ArrayList<>();
        final List<List<Integer>> spans = new ArrayList<>();
        final List<Integer> colors = new ArrayList<>();
        @Override public void drawText(String text, int x, int y, int color, boolean shadow) {
            origins.add(x);
            texts.add(text);
            colors.add(color);
        }
        @Override public void fillRect(int l, int t, int r, int b, int color) {
            spans.add(List.of(l, r));
            inks.add(color);
        }
        @Override public void pushClip(int l, int t, int r, int b) { }
        @Override public void popClip() { }
    }
}
