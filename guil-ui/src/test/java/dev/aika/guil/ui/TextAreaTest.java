package dev.aika.guil.ui;

import dev.aika.guil.Direction;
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

    private static TextArea overflowingArea() {
        return new TextArea().text("abcdefghijklmnopqrst\n".repeat(9) + "abcdefghijklmnopqrst")
            .style(s -> s.size(100, 60).padding(10, 10));
    }

    @Test
    void draggingBothThumbsPreservesSelectionAndReleasesBackToText() {
        for (boolean readOnly : List.of(false, true)) {
            TextArea area = overflowingArea().readOnly(readOnly);
            AtomicReference<String> clipboard = new AtomicReference<>("");
            try (UiRuntime runtime = new UiRuntime(scope -> area, clipboardHost(clipboard), 100, 60)) {
                assertTrue(runtime.focus(area));
                assertTrue(runtime.keyDown(UiKey.RIGHT, KeyModifiers.SHIFT));
                assertTrue(runtime.mouseDown(98, 5, 0));
                assertTrue(runtime.mouseDrag(98, 80, 0, 0, 75));
                assertTrue(runtime.mouseUp(98, 80, 0));
                assertEquals(60, area.scrollY());
                assertTrue(runtime.mouseDown(5, 58, 0));
                assertTrue(runtime.mouseDrag(120, 58, 0, 115, 0));
                assertTrue(runtime.mouseUp(120, 58, 0));
                assertEquals(121, area.scrollX());
                assertEquals(60, area.scrollY());
                assertEquals(1, area.cursor());
                assertTrue(runtime.keyDown(UiKey.C, KeyModifiers.CONTROL));
                assertEquals("a", clipboard.get());

                assertTrue(runtime.mouseDown(29, 15, 0));
                assertTrue(runtime.mouseDrag(49, 15, 0, 20, 0));
                assertTrue(runtime.mouseUp(49, 15, 0));
                assertTrue(runtime.keyDown(UiKey.C, KeyModifiers.CONTROL));
                assertEquals("op", clipboard.get());
            }
        }
    }

    @Test
    void rtlThumbMovesLeftAndVerticalTrackUsesTheLeftEdge() {
        TextArea area = overflowingArea().style(s -> s.direction(Direction.RTL));
        try (UiRuntime runtime = new UiRuntime(scope -> area, HOST, 100, 60)) {
            assertTrue(runtime.mouseDown(95, 58, 0));
            assertTrue(runtime.mouseDrag(2, 58, 0, -93, 0));
            assertTrue(runtime.mouseUp(2, 58, 0));
            assertEquals(121, area.scrollX());
            assertEquals(0, area.scrollY());
            assertTrue(runtime.mouseDown(2, 50, 0));
            assertTrue(runtime.mouseUp(2, 50, 0));
            assertTrue(area.scrollY() > 0);
            assertEquals(0, area.cursor());
        }
    }

    @Test
    void scrollbarPartsStyleOnlyTheHoveredOrCapturedAxis() {
        TextArea area = overflowingArea();
        area.styleSheet(GcssStyleSheet.parse("""
            scrollbar[orientation=vertical]::part(track) { width: 10px; }
            scrollbar[orientation=horizontal]::part(track) { height: 10px; }
            scrollbar::part(thumb):hover { background-color: #112233; }
            scrollbar::part(thumb):active { background-color: #445566; }
            """));
        try (UiRuntime runtime = new UiRuntime(scope -> area, HOST, 100, 60)) {
            StylePart vertical = area.scrollbarThumb(true);
            StylePart horizontal = area.scrollbarThumb(false);
            runtime.mouseMove(92, 5);
            assertEquals(0xff112233, vertical.style().backgroundColor());
            assertTrue(runtime.mouseDown(92, 5, 0));
            assertTrue(runtime.mouseDrag(50, 25, 0, -42, 20));
            assertEquals(0xff445566, vertical.style().backgroundColor());
            assertFalse(horizontal.active());
            assertTrue(runtime.mouseUp(50, 25, 0));
            assertFalse(vertical.active());
            runtime.mouseMove(5, 52);
            assertEquals(0xff112233, horizontal.style().backgroundColor());
            assertTrue(runtime.mouseDown(5, 52, 0));
            assertTrue(runtime.mouseDown(5, 52, 0));
            assertTrue(horizontal.active());
            assertTrue(runtime.mouseDrag(40, 52, 0, 35, 0));
            assertTrue(area.scrollX() > 0);
            assertTrue(runtime.mouseUp(Double.NaN, 52, 0));
            assertFalse(horizontal.active());
            assertFalse(runtime.mouseDrag(50, 52, 0, 10, 0));
        }
    }

    @Test
    void nonInteractiveScrollbarPartsLeaveCursorAndPressToText() {
        for (String rule : List.of("pointer-events: none", "visibility: hidden", "display: none")) {
            TextArea area = new TextArea().text("ABC\n".repeat(19) + "ABC").style(s -> s.size(120, 60));
            area.theme(UiTheme.builder().metrics(m -> m.scrollbarThickness(10)).build());
            area.styleSheet(GcssStyleSheet.parse("scrollbar::part(track), scrollbar::part(thumb) { " + rule + "; }"));
            try (UiRuntime runtime = new UiRuntime(scope -> area, HOST, 120, 60)) {
                runtime.mouseMove(115, 5);
                assertFalse(area.scrollbarThumb(true).hovered(), rule);
                assertFalse(area.scrollbarTrack(true).hovered(), rule);
                assertEquals(CursorShape.TEXT, runtime.cursorAt(115, 5), rule);
                assertEquals(CursorShape.TEXT, runtime.cursorAt(115, 49), rule);
                assertTrue(runtime.mouseDown(115, 49, 0));
                assertTrue(runtime.mouseUp(115, 49, 0));
                assertEquals(0, area.scrollY(), rule);
                assertTrue(area.cursor() > 0, rule);
            }
        }
    }

    @Test
    void hidingScrollbarsRemovesPaintAndTrackHitsButKeepsWheelScrolling() {
        record Bar(boolean vertical, UiRect track, UiRect thumb) { }
        List<Bar> bars = new ArrayList<>();
        TextArea area = overflowingArea();
        area.theme(UiTheme.builder().metrics(m -> m.scrollbarThickness(6))
            .scrollbarPainter((context, vertical, track, thumb) -> bars.add(new Bar(vertical, track, thumb)))
            .build());
        try (UiRuntime runtime = new UiRuntime(scope -> area, HOST, 100, 60)) {
            runtime.render(new RecordingCanvas());
            assertEquals(List.of(
                new Bar(true, new UiRect(94, 0, 100, 60), new UiRect(94, 0, 100, 24)),
                new Bar(false, new UiRect(0, 54, 100, 60), new UiRect(0, 54, 40, 60))), bars);
            bars.clear();
            area.showScrollbar(false);
            runtime.render(new RecordingCanvas());
            assertTrue(bars.isEmpty());
            assertTrue(runtime.mouseDown(98, 45, 0));
            assertTrue(runtime.mouseUp(98, 45, 0));
            assertTrue(area.cursor() > 0);
            assertEquals(0, area.scrollY());
            assertTrue(runtime.mouseScroll(50, 30, 0, -1));
            assertEquals(20, area.scrollY());
        }
    }

    @Test
    void overflowingRowsMakeRoomForBothTracksAndReleaseItWhenTextShrinks() {
        TextArea area = Ui.textArea().text("123456789\n".repeat(3) + "123456789").style(s -> s.size(94, 40));
        area.theme(UiTheme.builder().metrics(m -> m.scrollbarThickness(6)).build());
        try (UiRuntime runtime = new UiRuntime(scope -> area, HOST, 94, 40)) {
            assertTrue(runtime.focus(area));
            assertTrue(runtime.keyDown(UiKey.END, KeyModifiers.CONTROL));
            assertEquals(0, area.scrollX());
            assertEquals(0, area.scrollY());
            assertTrue(runtime.keyDown(UiKey.ENTER, 0));
            assertTrue(runtime.keyDown(UiKey.UP, 0));
            assertTrue(runtime.keyDown(UiKey.END, 0));
            assertEquals(3, area.scrollX(), "vertical track leaves 88 px for text and caret");
            assertTrue(runtime.keyDown(UiKey.END, KeyModifiers.CONTROL));
            assertEquals(16, area.scrollY(), "horizontal track leaves 34 px for five rows");
            assertTrue(runtime.keyDown(UiKey.BACKSPACE, 0));
            assertEquals(0, area.scrollX());
            assertEquals(0, area.scrollY());
            assertEquals(CursorShape.TEXT, runtime.cursorAt(93, 39));
        }
    }

    @Test
    void fullPainterReplacesScrollbarHitsAndHidingDuringDragDoesNotSelectText() {
        TextArea area = overflowingArea();
        try (UiRuntime runtime = new UiRuntime(scope -> area, HOST, 100, 60)) {
            assertEquals(CursorShape.DEFAULT, runtime.cursorAt(98, 5));
            assertTrue(runtime.mouseDown(98, 5, 0));
            area.showScrollbar(false);
            assertTrue(runtime.mouseDrag(30, 30, 0, -68, 25));
            assertTrue(runtime.mouseUp(30, 30, 0));
            assertEquals(0, area.cursor());
            assertEquals(0, area.scrollY());
            area.showScrollbar(true).painter(ctx -> ctx.canvas().fillRect(0, 0, 100, 60, 0xff112233));
            assertEquals(CursorShape.TEXT, runtime.cursorAt(98, 5));
            area.painter(null);
            assertEquals(CursorShape.DEFAULT, runtime.cursorAt(98, 5));
            area.theme(UiTheme.builder().textAreaPainter(ctx -> ctx.canvas().drawText("custom", 0, 0, -1, false)).build());
            assertEquals(CursorShape.TEXT, runtime.cursorAt(98, 5));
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
    void hardLinesDetermineNaturalHeightAndRespondToEditingAndGcss() {
        TextArea area = Ui.textArea().text("one\ntwo");
        UiNode root = Ui.column(area).style(s -> s.size(160, 120)).styleSheet(GcssStyleSheet.parse("""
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

    @Test
    void trackClickWaitsForCaptureBeforeScrolling() {
        TextArea area = overflowingArea();
        Split split = Ui.split(Ui.row(), Ui.row()).style(s -> s.size(100, 20));
        split.onDragEnd(size -> area.disabled(true));
        UiNode root = Ui.column(split, area).style(s -> s.size(100, 80));
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 100, 80)) {
            int dividerX = split.divider().bounds().left() + 1;
            assertTrue(runtime.mouseDown(dividerX, 5, 0));
            assertTrue(runtime.mouseDown(98, area.bounds().top() + 50, 0));
            assertTrue(area.disabled());
            assertEquals(0, area.scrollY());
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
