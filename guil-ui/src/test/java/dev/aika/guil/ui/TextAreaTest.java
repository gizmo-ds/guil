package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TextAreaTest {
    private static final UiHost HOST = new UiHost() {
        @Override public TextMeasurer textMeasurer() {
            return text -> new Size(text.codePointCount(0, text.length()) * 10f, 10);
        }
    };

    @Test
    void insertsHardLineBreaksAndPreservesUnicodeCodePoints() {
        TextArea area = new TextArea().style(s -> s.size(200, 80));
        try (UiRuntime runtime = new UiRuntime(scope -> area, HOST, 200, 80)) {
            assertTrue(runtime.keyDown(UiKey.TAB, 0));
            assertTrue(runtime.charTyped('a'));
            assertTrue(runtime.charTyped('b'));
            assertTrue(runtime.keyDown(UiKey.ENTER, 0));
            assertEquals("ab\n", area.text());
            assertEquals(3, area.cursor());
            assertEquals(2, area.lineCount());

            assertTrue(runtime.charTyped(0x1F600));
            assertEquals("ab\n😀", area.text());
            assertEquals(5, area.cursor());

            assertTrue(runtime.keyDown(UiKey.LEFT, 0));
            assertEquals(3, area.cursor());
            assertTrue(runtime.keyDown(UiKey.DELETE, 0));
            assertEquals("ab\n", area.text());
            assertTrue(runtime.keyDown(UiKey.BACKSPACE, 0));
            assertEquals("ab", area.text());
            assertEquals(2, area.cursor());
            assertEquals(1, area.lineCount());
        }
    }

    @Test
    void enforcesCodePointLimitAcrossHardLineBreaks() {
        TextArea area = new TextArea().maxLength(3);
        try (UiRuntime runtime = new UiRuntime(scope -> area, HOST, 200, 80)) {
            assertTrue(runtime.keyDown(UiKey.TAB, 0));
            assertTrue(runtime.charTyped(0x1F600));
            assertTrue(runtime.charTyped('x'));
            assertTrue(runtime.keyDown(UiKey.ENTER, 0));
            assertEquals("😀x\n", area.text());
            assertEquals(4, area.cursor());

            assertTrue(runtime.charTyped('y'));
            assertEquals("😀x\n", area.text());
        }
    }

    @Test
    void normalizesCrLfAndLoneCrWhenSettingText() {
        TextArea area = new TextArea().text("a\r\nb\rc");
        assertEquals("a\nb\nc", area.text());
        assertEquals(3, area.lineCount());
    }

    @Test
    void verticalNavigationKeepsVisualColumnAndHomeEndStayOnCurrentLine() {
        TextArea area = new TextArea().text("abc\ndefg\nx").style(s -> s.size(200, 80));
        try (UiRuntime runtime = new UiRuntime(scope -> area, HOST, 200, 80)) {
            assertTrue(runtime.keyDown(UiKey.TAB, 0));
            assertTrue(runtime.keyDown(UiKey.END, 0));
            assertEquals(3, area.cursor());

            assertTrue(runtime.keyDown(UiKey.DOWN, 0));
            assertEquals(7, area.cursor());
            assertTrue(runtime.keyDown(UiKey.DOWN, 0));
            assertEquals(10, area.cursor());
            assertTrue(runtime.keyDown(UiKey.UP, 0));
            assertEquals(7, area.cursor());

            assertTrue(runtime.keyDown(UiKey.HOME, 0));
            assertEquals(4, area.cursor());
            assertTrue(runtime.keyDown(UiKey.END, 0));
            assertEquals(8, area.cursor());

            assertTrue(runtime.keyDown(UiKey.UP, 0));
            assertEquals(3, area.cursor());
            assertTrue(runtime.keyDown(UiKey.PAGE_DOWN, 0));
            assertEquals(10, area.cursor());
        }
    }

    @Test
    void shiftDownSelectsAcrossLinesAndCopyCutUseMultilineClipboard() {
        AtomicReference<String> clipboard = new AtomicReference<>("");
        TextArea area = new TextArea().text("abc\ndef").style(s -> s.size(200, 80));
        try (UiRuntime runtime = new UiRuntime(scope -> area, clipboardHost(clipboard), 200, 80)) {
            assertTrue(runtime.keyDown(UiKey.TAB, 0));
            assertTrue(runtime.keyDown(UiKey.RIGHT, 0));
            assertEquals(1, area.cursor());
            assertTrue(runtime.keyDown(UiKey.DOWN, KeyModifiers.SHIFT));
            assertEquals(5, area.cursor());

            assertTrue(runtime.keyDown(UiKey.C, KeyModifiers.CONTROL));
            assertEquals("bc\nd", clipboard.get());
            assertTrue(runtime.keyDown(UiKey.X, KeyModifiers.CONTROL));
            assertEquals("aef", area.text());
        }
    }

    @Test
    void mouseClickAndDragMapToLinesAndPasteNormalizesCrLf() {
        AtomicReference<String> clipboard = new AtomicReference<>("");
        TextArea area = new TextArea().text("abc\ndef").style(s -> s.size(200, 80));
        try (UiRuntime runtime = new UiRuntime(scope -> area, clipboardHost(clipboard), 200, 80)) {
            int left = area.contentBounds().left(), top = area.contentBounds().top();
            assertTrue(runtime.mouseDown(left + 10, top + 5, 0));
            assertTrue(runtime.mouseUp(left + 10, top + 5, 0));
            assertEquals(1, area.cursor());

            assertTrue(runtime.mouseDown(left + 10, top + 5, 0));
            assertTrue(runtime.mouseDrag(left + 20, top + 15, 0, 10, 10));
            assertTrue(runtime.mouseUp(left + 20, top + 15, 0));
            assertEquals(6, area.cursor());

            assertTrue(runtime.keyDown(UiKey.C, KeyModifiers.CONTROL));
            assertEquals("bc\nde", clipboard.get());

            assertTrue(runtime.keyDown(UiKey.END, 0));
            clipboard.set("\r\nX\rY");
            assertTrue(runtime.keyDown(UiKey.V, KeyModifiers.CONTROL));
            assertEquals("abc\ndef\nX\nY", area.text());
            assertEquals(11, area.cursor());
        }
    }

    @Test
    void verticalWheelScrollsButCaretMovementRestoresVisibility() {
        TextArea area = new TextArea().text("one\ntwo\nthree\nfour\nfive\nsix\nseven")
            .style(s -> s.size(120, 40));
        try (UiRuntime runtime = new UiRuntime(scope -> area, HOST, 120, 40)) {
            assertTrue(runtime.keyDown(UiKey.TAB, 0));
            assertTrue(runtime.keyDown(UiKey.END, KeyModifiers.CONTROL));
            assertEquals(30, area.scrollY());

            assertTrue(runtime.mouseScroll(area.bounds().left() + 10, area.bounds().top() + 10, 0, 1));
            assertEquals(10, area.scrollY());
            runtime.render(new RecordingCanvas());
            assertEquals(10, area.scrollY(), "wheel scroll must survive a paint/layout pass");

            assertTrue(runtime.keyDown(UiKey.END, KeyModifiers.CONTROL));
            assertEquals(30, area.scrollY());

            area.style(s -> s.size(120, 30));
            runtime.render(new RecordingCanvas());
            assertEquals(30, area.scrollY(), "geometry changes keep a bounded scroll offset");
            area.style(s -> s.size(120, 80));
            runtime.render(new RecordingCanvas());
            assertEquals(0, area.scrollY(), "geometry changes clamp offsets to the new range");
        }
    }

    @Test
    void horizontalWheelScrollsButCaretMovementRestoresVisibility() {
        TextArea area = new TextArea().text("abcdefghijklmnopqrst").style(s -> s.size(120, 40));
        try (UiRuntime runtime = new UiRuntime(scope -> area, HOST, 120, 40)) {
            assertTrue(runtime.keyDown(UiKey.TAB, 0));
            assertTrue(runtime.keyDown(UiKey.END, KeyModifiers.CONTROL));
            assertEquals(81, area.scrollX());

            assertTrue(runtime.mouseScroll(area.bounds().left() + 10, area.bounds().top() + 10, 1, 0));
            assertEquals(61, area.scrollX());
            runtime.render(new RecordingCanvas());
            assertEquals(61, area.scrollX(), "wheel scroll must survive a paint/layout pass");

            assertTrue(runtime.keyDown(UiKey.END, KeyModifiers.CONTROL));
            assertEquals(81, area.scrollX());
        }
    }

    @Test
    void hugeWheelDeltasSaturateAtScrollBounds() {
        TextArea area = new TextArea().text("abcdefghijklmnopqrst").style(s -> s.size(120, 40));
        try (UiRuntime runtime = new UiRuntime(scope -> area, HOST, 120, 40)) {
            assertTrue(runtime.keyDown(UiKey.TAB, 0));
            assertTrue(runtime.keyDown(UiKey.END, KeyModifiers.CONTROL));
            assertEquals(81, area.scrollX());

            assertTrue(runtime.mouseScroll(area.bounds().left() + 10, area.bounds().top() + 10,
                Double.MAX_VALUE, 0));
            assertEquals(0, area.scrollX());
            assertTrue(runtime.mouseScroll(area.bounds().left() + 10, area.bounds().top() + 10,
                -Double.MAX_VALUE, 0));
            assertEquals(81, area.scrollX());
        }
    }

    @Test
    void paintsOnlyVisibleHardLinesWhenScrolled() {
        TextArea area = new TextArea().text("line0\nline1\nline2\nline3\nline4\nline5")
            .style(s -> s.size(200, 30));
        try (UiRuntime runtime = new UiRuntime(scope -> area, HOST, 200, 30)) {
            assertTrue(runtime.keyDown(UiKey.TAB, 0));
            assertTrue(runtime.keyDown(UiKey.END, KeyModifiers.CONTROL));
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas);
            assertEquals(List.of("line3", "line4", "line5"), canvas.texts);
        }
    }

    @Test
    void invalidatingTextMetricsRebuildsWidestLineCache() {
        MutableWidthMeasurer measurer = new MutableWidthMeasurer();
        TextArea area = new TextArea().text("abcdefghijklmnopqrst").style(s -> s.size(120, 40));
        try (UiRuntime runtime = new UiRuntime(scope -> area, () -> measurer, 120, 40)) {
            assertTrue(runtime.keyDown(UiKey.TAB, 0));
            assertTrue(runtime.keyDown(UiKey.END, KeyModifiers.CONTROL));
            assertEquals(81, area.scrollX());

            measurer.width = 20f;
            runtime.invalidateTextMetrics();
            assertTrue(runtime.keyDown(UiKey.END, KeyModifiers.CONTROL));
            assertEquals(281, area.scrollX());
        }
    }

    @Test
    void stateBindingIsTwoWayAndOnChangeReceivesNormalizedText() {
        AtomicReference<State<String>> stateRef = new AtomicReference<>();
        AtomicReference<TextArea> areaRef = new AtomicReference<>();
        AtomicReference<String> changed = new AtomicReference<>();
        AtomicReference<String> submitted = new AtomicReference<>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            State<String> state = scope.state("one\ntwo");
            TextArea area = Ui.textArea(state).onChange(changed::set).onSubmit(submitted::set)
                .style(s -> s.size(200, 80));
            stateRef.set(state);
            areaRef.set(area);
            return area;
        }, HOST, 200, 80)) {
            TextArea area = areaRef.get();
            assertEquals("one\ntwo", area.text());

            assertTrue(runtime.keyDown(UiKey.TAB, 0));
            assertTrue(runtime.keyDown(UiKey.END, 0));
            assertTrue(runtime.keyDown(UiKey.ENTER, 0));
            assertEquals("one\n\ntwo", area.text());
            assertEquals("one\n\ntwo", stateRef.get().get());
            assertEquals("one\n\ntwo", changed.get());

            stateRef.get().set("x\r\ny");
            assertEquals("x\ny", area.text());

            assertTrue(runtime.keyDown(UiKey.ENTER, KeyModifiers.CONTROL));
            assertEquals("x\ny", submitted.get());
        }
    }

    @Test
    void rendersEachHardLine() {
        TextArea area = new TextArea().text("one\ntwo").style(s -> s.size(200, 80));
        try (UiRuntime runtime = new UiRuntime(scope -> area, HOST, 200, 80)) {
            assertTrue(runtime.keyDown(UiKey.TAB, 0));
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas);
            assertTrue(canvas.texts.contains("one"));
            assertTrue(canvas.texts.contains("two"));
        }
    }

    @Test
    void hardLinesDetermineNaturalHeightAndRespondToEditingAndCss() {
        TextArea area = Ui.textArea().text("one\ntwo");
        UiNode root = Ui.column(area).style(s -> s.size(160, 120)).styleSheet(CssStyleSheet.parse("""
            textarea.tall { line-height: 18px; padding: 2px 4px; }
            """));
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 160, 120)) {
            assertEquals(20, area.bounds().height());
            assertEquals(area.bounds(), area.contentBounds());
            assertTrue(runtime.focus(area));
            assertTrue(runtime.keyDown(UiKey.END, KeyModifiers.CONTROL));
            assertTrue(runtime.keyDown(UiKey.ENTER, 0));
            runtime.layout();
            assertEquals(30, area.bounds().height(), "a trailing empty line needs its own caret row");
            area.addClass("tall");
            runtime.layout();
            assertEquals(58, area.bounds().height());
            UiRect box = area.contentBounds();
            assertTrue(runtime.mouseDown(box.left() + 10, box.top() + 19, 0));
            assertEquals(5, area.cursor());
            area.text("one");
            runtime.layout();
            assertEquals(22, area.bounds().height());
        }
    }

    @Test
    void disabledTextAreaRejectsEditing() {
        TextArea area = new TextArea().text("one").disabled(true);
        try (UiRuntime runtime = new UiRuntime(scope -> area, HOST, 200, 80)) {
            assertFalse(runtime.charTyped('x'));
            assertFalse(runtime.keyDown(UiKey.ENTER, 0));
            assertEquals("one", area.text());
        }
    }

    private static UiHost clipboardHost(AtomicReference<String> clipboard) {
        return new UiHost() {
            @Override public TextMeasurer textMeasurer() { return HOST.textMeasurer(); }
            @Override public String clipboardText() { return clipboard.get(); }
            @Override public void clipboardText(String value) { clipboard.set(value); }
        };
    }

    private static final class MutableWidthMeasurer implements TextMeasurer {
        private float width = 10f;

        @Override public Size measure(String text) {
            return new Size(text.codePointCount(0, text.length()) * width, 10f);
        }
    }

    private static final class RecordingCanvas implements PaintCanvas {
        private final List<String> texts = new ArrayList<>();

        @Override public void fillRect(int left, int top, int right, int bottom, int argb) { }
        @Override public void drawText(String text, int x, int y, int argb, boolean shadow) { texts.add(text); }
        @Override public void pushClip(int left, int top, int right, int bottom) { }
        @Override public void popClip() { }
    }
}
