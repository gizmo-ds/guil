package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RadioTest {
    private State<String> selection;
    private Radio<String> first, second, independent;
    private final List<String> changes = new ArrayList<>();

    @Test
    void labelClickSelectsOnlyWithinTheSharedStateAndNeverTogglesOff() {
        try (UiRuntime runtime = new UiRuntime(scope -> {
            selection = scope.state("a");
            first = Ui.radio("First", "a", selection).onChange(changes::add);
            second = Ui.radio(RichText.plain("Second"), "b", selection).onChange(changes::add);
            independent = Ui.radio("a", scope.state("a")).label("Other").onChange(changes::add);
            return Ui.column(first, second, independent);
        }, () -> text -> new Size(text.length() * 5, 10), 120, 80)) {
            assertTrue(first.checked());
            assertFalse(second.checked());
            assertTrue(independent.checked());
            assertEquals("b", second.value());

            UiRect label = second.children().get(1).bounds();
            for (int i = 0; i < 2; i++) {
                assertTrue(runtime.mouseDown(label.left() + 2, label.top() + 2, 0));
                assertTrue(runtime.mouseUp(label.left() + 2, label.top() + 2, 0));
                assertEquals("b", selection.get());
                assertFalse(first.checked());
                assertTrue(second.checked());
                assertTrue(independent.checked());
                assertEquals(List.of("b"), changes);
            }

            selection.set(new String("a"));
            assertTrue(first.checked());
            assertFalse(second.checked());
            assertEquals(List.of("b"), changes);
        }
    }

    @Test
    void spaceAndEnterSelectOnceAndDisabledRadioIgnoresInput() {
        try (UiRuntime runtime = mountSingle()) {
            assertTrue(runtime.focus(first));
            runtime.keyDown(UiKey.SPACE, 0);
            assertEquals("a", selection.get());
            runtime.keyDown(UiKey.ENTER, 0);
            assertTrue(first.checked());
            assertEquals(List.of("a"), changes);

            selection.set("b");
            runtime.keyDown(UiKey.ENTER, 0);
            assertEquals("a", selection.get());
            assertEquals(List.of("a", "a"), changes);

            selection.set("b");
            first.disabled(true);
            runtime.keyDown(UiKey.SPACE, 0);
            UiRect box = first.indicatorBounds();
            runtime.mouseDown(box.left() + 3, box.top() + 3, 0);
            runtime.mouseUp(box.left() + 3, box.top() + 3, 0);
            assertFalse(first.checked());
            assertEquals("b", selection.get());
            assertEquals(List.of("a", "a"), changes);
        }
    }

    @Test
    void unstyledIndicatorPaintsARingAndAddsARoundDotOnlyWhenChecked() {
        try (UiRuntime runtime = mountSingle()) {
            runtime.theme(UiTheme.builder().controlBorder(0xff112233).accentColor(0xff445566).build());
            Pixels off = new Pixels();
            runtime.render(off, -1, -1);
            UiRect box = first.indicatorBounds();
            int x = box.left() + box.width() / 2;
            int y = box.top() + box.height() / 2;
            int border = runtime.theme().controlBorder();
            int accent = runtime.theme().accentColor();
            assertEquals(0, off.at(box.left(), box.top()));
            assertEquals(border, off.at(x, box.top()));
            assertEquals(border, off.at(box.left(), y));
            assertNotEquals(accent, off.at(x, y));

            selection.set("a");
            Pixels on = new Pixels();
            runtime.render(on, -1, -1);
            assertEquals(border, on.at(x, box.top()));
            assertEquals(accent, on.at(x, y));
            int edge = x;
            while (edge + 1 < box.right() && on.at(edge + 1, y) == accent) edge++;
            assertTrue(edge > x);
            assertEquals(accent, on.at(x, y + edge - x));
            assertNotEquals(accent, on.at(edge, y + edge - x));
        }
    }

    @Test
    void checkedMarkStyleTracksSelectionAndIndicatorReservesItsGcssSize() {
        try (UiRuntime runtime = mountSingle()) {
            first.styleSheet(GcssStyleSheet.parse("""
                radio::part(indicator) { width: 20px; height: 16px; }
                radio:checked::part(mark) { width: 6px; height: 6px; background: #abcdef; }
                """));
            runtime.layout();
            UiRect box = first.indicatorBounds();
            assertEquals(20, box.width());
            assertEquals(16, box.height());
            assertNull(first.partStyle("mark").backgroundColor());

            selection.set("a");
            Pixels pixels = new Pixels();
            runtime.render(pixels, -1, -1);
            assertEquals(0xffabcdef, pixels.at(box.left() + 10, box.top() + 8));
            List<UiRect> marks = new ArrayList<>();
            first.partPainter("mark", ctx -> marks.add(ctx.bounds()));
            runtime.render(pixels, -1, -1);
            selection.set("b");
            runtime.render(pixels, -1, -1);
            assertNull(first.partStyle("mark").backgroundColor());
            assertEquals(List.of(new UiRect(box.left() + 7, box.top() + 5,
                box.right() - 7, box.bottom() - 5)), marks);
        }
    }

    private UiRuntime mountSingle() {
        return new UiRuntime(scope -> {
            selection = scope.state("b");
            first = Ui.radio("a", selection).onChange(changes::add);
            return first;
        }, () -> text -> new Size(text.length() * 5, 10), 40, 30);
    }

    private static final class Pixels implements PaintCanvas {
        private final int[][] colors = new int[30][40];

        int at(int x, int y) { return colors[y][x]; }

        @Override public void fillRect(int l, int t, int r, int b, int color) {
            for (int y = t; y < b; y++) {
                for (int x = l; x < r; x++) colors[y][x] = color;
            }
        }
        @Override public void drawText(String text, int x, int y, int color, boolean shadow) { }
        @Override public void pushClip(int l, int t, int r, int b) { }
        @Override public void popClip() { }
    }
}
