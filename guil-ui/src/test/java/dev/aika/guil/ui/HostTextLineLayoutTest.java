package dev.aika.guil.ui;

import dev.aika.guil.Direction;
import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HostTextLineLayoutTest {
    private static final String MIXED = "אבג ABC 123";

    private static final PaintCanvas CANVAS = new PaintCanvas() {
        @Override public void fillRect(int left, int top, int right, int bottom, int argb) { }
        @Override public void drawText(String text, int x, int y, int argb, boolean shadow) { }
        @Override public void pushClip(int left, int top, int right, int bottom) { }
        @Override public void popClip() { }
    };

    private static final class Metrics implements TextMeasurer {
        int calls;
        int advance = 30;
        Direction lastDirection;

        @Override public Size measure(String text) { return new Size(text.length() * 10, 10); }

        @Override public TextLineLayout layoutLine(String text, Direction direction) {
            calls++;
            lastDirection = direction;
            float[] stops = switch (text) {
                case MIXED -> new float[]{110, 100, 90, 80, 0, 10, 20, 30, 40, 50, 60, 70};
                case "fi" -> new float[]{0, 3, 8};
                default -> null;
            };
            return new TextLineLayout() {
                @Override public float width() {
                    return stops == null ? text.length() * advance : Math.max(stops[0], stops[text.length()]);
                }
                @Override public float caretX(int index) {
                    return stops == null ? index * advance : stops[index];
                }
                @Override public int indexAt(float x) {
                    int nearest = 0;
                    for (int i = 1; i <= text.length(); i++) {
                        if (Math.abs(x - caretX(i)) < Math.abs(x - caretX(nearest))) nearest = i;
                    }
                    return nearest;
                }
            };
        }
    }

    @Test void mixedFieldUsesPhysicalLeftInBothDirections() {
        for (Direction direction : new Direction[]{Direction.LTR, Direction.RTL}) {
            Metrics metrics = new Metrics();
            TextField field = new TextField().text(MIXED).style(s -> s.size(200, 30).direction(direction));
            try (UiRuntime runtime = new UiRuntime(scope -> field, () -> metrics, 200, 30)) {
                runtime.layout();
                UiRect content = field.contentBounds();
                int left = direction == Direction.RTL ? content.right() - 110 : content.left();
                assertTrue(runtime.mouseDown(left + 10, content.top() + 2, 0));
                assertEquals(direction, metrics.lastDirection);
                assertEquals(5, field.cursor());
                assertTrue(runtime.keyDown(UiKey.BACKSPACE, 0));
                assertEquals("אבג BC 123", field.text());
            }
        }
    }

    @Test void verticalMovementUsesShapedCaretAndLineLocalIndices() {
        Metrics metrics = new Metrics();
        TextArea area = new TextArea().text("fi\n" + MIXED).style(s -> s.size(200, 80));
        try (UiRuntime runtime = new UiRuntime(scope -> area, () -> metrics, 200, 80)) {
            runtime.layout();
            UiRect content = area.contentBounds();
            assertTrue(runtime.mouseDown(content.left() + 3, content.top() + 2, 0));
            assertEquals(1, area.cursor());
            runtime.keyDown(UiKey.DOWN, 0);
            assertEquals(3 + 4, area.cursor());
            runtime.keyDown(UiKey.UP, 0);
            assertEquals(1, area.cursor());
            assertTrue(runtime.mouseDown(content.left() + 10, content.top() + 12, 0));
            assertEquals(3 + 5, area.cursor());
            runtime.keyDown(UiKey.BACKSPACE, 0);
            assertEquals("fi\nאבג BC 123", area.text());
        }
    }

    @Test void scrollUsesWidestHostLineAndRefreshesOnMetricChange() {
        Metrics metrics = new Metrics();
        TextArea area = new TextArea().text("fi\nabcdefghij").style(s -> s.size(200, 80));
        try (UiRuntime runtime = new UiRuntime(scope -> area, () -> metrics, 200, 80)) {
            runtime.layout();
            assertTrue(runtime.mouseScroll(20, 20, -100, 0));
            assertEquals(300 - area.contentBounds().width() + 1, area.scrollX());
            metrics.advance = 10;
            runtime.invalidateTextMetrics();
            runtime.layout();
            assertEquals(0, area.scrollX());
        }
    }

    @Test void hostHitCannotSplitSurrogatePairOrEscapeLine() {
        Metrics metrics = new Metrics();
        TextEditing.Line row = new TextEditing.Line("a\n😀b\nc", 2, 5, metrics, false, UiStyle.DEFAULT);
        assertEquals(2, row.indexAt(30));
        assertEquals(4, row.indexAt(60));
        assertEquals(5, row.indexAt(300));
        assertEquals(1, metrics.calls);
    }

    @Test void selectionAndDrawingShareOneLayoutPerVisibleLine() {
        Metrics metrics = new Metrics();
        TextArea area = new TextArea().text("fi\n" + MIXED).style(s -> s.size(200, 80));
        try (UiRuntime runtime = new UiRuntime(scope -> area, () -> metrics, 200, 80)) {
            runtime.keyDown(UiKey.TAB, 0);
            runtime.keyDown(UiKey.A, KeyModifiers.CONTROL);
            metrics.calls = 0;
            runtime.render(CANVAS, 0, 0);
            // Ctrl+A already cached the caret line; rendering only lays out the remaining visible line.
            assertEquals(1, metrics.calls);
            runtime.render(CANVAS, 0, 0);
            assertEquals(1, metrics.calls);
            runtime.invalidateTextMetrics();
            runtime.layout();
            metrics.calls = 0;
            runtime.render(CANVAS, 0, 0);
            assertEquals(2, metrics.calls);
        }
    }

    @Test void fontSizeRescalesHostHitTestingScrollAndIntrinsicHeightTogether() {
        Metrics metrics = new Metrics();
        TextArea area = Ui.textArea().text("fi\nabcdef").style(s -> s.width(100));
        UiNode root = Ui.column(area).style(s -> s.size(100, 100)).styleSheet(GcssStyleSheet.parse("""
            textarea.zoom { font-size: 20px; }
            """));
        try (UiRuntime runtime = new UiRuntime(scope -> root, () -> metrics, 100, 100)) {
            assertEquals(20, area.contentBounds().height());
            area.addClass("zoom");
            runtime.layout();
            UiRect box = area.contentBounds();
            assertEquals(40, box.height());
            assertTrue(runtime.mouseDown(box.left() + 6, box.top() + 14, 0));
            assertEquals(1, area.cursor(), "the first stop after f is at 3 natural pixels, 6 scaled");
            assertTrue(runtime.mouseUp(box.left() + 6, box.top() + 14, 0));
            assertTrue(runtime.keyDown(UiKey.END, KeyModifiers.CONTROL));
            // Both lines exactly fill the height before the horizontal track takes space.
            int visibleWidth = box.width() - UiMetrics.DEFAULT.scrollbarThickness();
            assertEquals(6 * metrics.advance * 2 - visibleWidth + 1, area.scrollX());
            area.removeClass("zoom");
            runtime.layout();
            assertEquals(20, area.contentBounds().height());
            assertEquals(6 * metrics.advance - visibleWidth + 1, area.scrollX());
        }
    }

    @Test void fieldReusesGeometryUntilTextDirectionOrMetricsChange() {
        Metrics metrics = new Metrics();
        TextField field = new TextField().text(MIXED);
        try (UiRuntime runtime = new UiRuntime(scope -> field, () -> metrics, 200, 30)) {
            runtime.render(CANVAS, 0, 0);
            runtime.render(CANVAS, 0, 0);
            assertEquals(1, metrics.calls);
            field.text("fi");
            runtime.render(CANVAS, 0, 0);
            assertEquals(2, metrics.calls);
            field.style(s -> s.direction(Direction.RTL));
            runtime.render(CANVAS, 0, 0);
            assertEquals(Direction.RTL, metrics.lastDirection);
            assertEquals(3, metrics.calls);
            runtime.invalidateTextMetrics();
            runtime.render(CANVAS, 0, 0);
            assertEquals(4, metrics.calls);
        }
    }

    @Test void rtlClickAfterHorizontalScrollDeletesLogicalPredecessor() {
        Metrics metrics = new Metrics();
        TextArea area = new TextArea().text("abcdefghij\n" + MIXED)
            .style(s -> s.size(200, 80).direction(Direction.RTL));
        try (UiRuntime runtime = new UiRuntime(scope -> area, () -> metrics, 200, 80)) {
            runtime.render(CANVAS, 0, 0);
            assertTrue(runtime.mouseScroll(20, 20, 1, 0));
            assertEquals(20, area.scrollX());
            UiRect content = area.contentBounds();
            int left = content.right() - 110 + area.scrollX();
            assertTrue(runtime.mouseDown(left + 10, content.top() + 12, 0));
            assertEquals(11 + 5, area.cursor());
            assertTrue(runtime.keyDown(UiKey.BACKSPACE, 0));
            assertEquals("abcdefghij\nאבג BC 123", area.text());
        }
    }
}
