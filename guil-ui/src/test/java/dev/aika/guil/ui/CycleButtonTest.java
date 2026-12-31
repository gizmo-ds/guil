package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class CycleButtonTest {
    @Test
    void changingLabelTypeRetainsTheIndicatorAndFollowsThemeAlignment() {
        HostText nativeText = new HostText() {
            @Override public Size measure(float width, boolean wrap) { return new Size(9, 9); }
            @Override public void paint(PaintContext ctx, UiRect box, boolean wrap, TextHorizontalAlign align) { }
        };
        var cycle = Ui.cycleButtonContent(List.of(1, 2), i -> i == 1 ? nativeText : RichText.plain("B"));
        Button button = cycle.button().style(s -> s.size(120, 20).padding(3, 0));
        cycle.styleSheet(GcssStyleSheet.parse("button::part(label) { color: #abcd12; }"));
        UiNode slot = button.children().get(1);
        UiTheme end = UiTheme.builder().metrics(m -> m.cycleIndicatorWidth(19)
            .cycleIndicatorLayout(IndicatorLayout.END)).build();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            var label = scope.state("Second");
            return cycle.label(1, label, s -> s);
        }, () -> text -> new Size(text.length() * 5, 9), 120, 20)) {
            runtime.theme(end);
            runtime.layout();
            assertEquals(101, slot.bounds().left());
            cycle.selectedIndex(1);
            runtime.layout();
            assertEquals("Second", ((TextNode) button.children().get(0)).text());
            assertEquals(0xffabcd12, button.children().get(0).style().textColor());
            assertEquals(101, slot.bounds().left());
            cycle.label(1, nativeText);
            runtime.theme(UiTheme.DEFAULT);
            runtime.layout();
            assertSame(slot, button.children().get(1));
            assertEquals(9, button.children().get(0).bounds().width());
            assertEquals(TextHorizontalAlign.CENTER, ((HostTextNode) button.children().get(0)).align());
            assertEquals(0xffabcd12, button.children().get(0).style().textColor());
        }
    }

    @Test
    void stylingOnlyTheIndicatorEnablesItsGlyphAndTracksDisabledAndPainterChanges() {
        var cycle = Ui.cycleButton("One", "Two");
        List<String> labels = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        PaintCanvas canvas = new PaintCanvas() {
            public void fillRect(int l, int t, int r, int b, int color) { fail("unexpected decoration"); }
            public void drawText(String text, int x, int y, int color, boolean shadow) { labels.add(text); colors.add(color); }
            public void pushClip(int l, int t, int r, int b) { }
            public void popClip() { }
        };
        try (UiRuntime runtime = new UiRuntime(scope -> cycle, () -> text -> new Size(text.length() * 5, 10), 120, 60)) {
            runtime.render(canvas);
            assertEquals(List.of("One"), labels);
            assertTrue(cycle.button().indicatorBounds().isEmpty());
            cycle.styleSheet(GcssStyleSheet.parse("""
                cycle-button::part(trigger) { padding: 3px; }
                cycle-button::part(indicator) { color: #112233; }
                cycle-button:disabled::part(indicator) { width: 20px; color: #998877; }
                """));
            runtime.render(canvas);
            assertEquals(List.of("One", "One", " ↻"), labels);
            assertEquals(0xff112233, colors.get(2));
            assertEquals(16, cycle.button().bounds().height());
            cycle.disabled(true);
            runtime.render(canvas);
            assertEquals(0xff998877, colors.get(4));
            assertEquals(20, cycle.button().indicatorBounds().width());
            cycle.styleSheet(null);
            runtime.layout();
            assertTrue(cycle.button().indicatorBounds().isEmpty());
            List<UiRect> painted = new ArrayList<>();
            runtime.theme(UiTheme.builder()
                .partPainter("cycle-button", "indicator", ctx -> painted.add(ctx.bounds())).build());
            runtime.render(canvas);
            assertEquals(List.of(cycle.button().indicatorBounds()), painted);
            assertFalse(painted.get(0).isEmpty());
            runtime.theme(UiTheme.DEFAULT);
            runtime.layout();
            assertTrue(cycle.button().indicatorBounds().isEmpty());
        }
    }

    @Test
    void replacingClickListenerPreservesCycleAction() {
        CycleButton<String> cycle = Ui.cycleButton("First", "Second");
        Button trigger = cycle.button();
        List<String> clicks = new ArrayList<>();
        trigger.onClick(() -> fail("replaced listener")).onClick(() -> clicks.add(cycle.selected()));
        assertTrue(trigger.onKeyDown(UiKey.ENTER, 0));
        assertEquals(List.of("Second"), clicks);
    }

    @Test
    void keyboardAndPointerCycleAndWrapThroughBoundOptions() {
        AtomicReference<State<Integer>> selected = new AtomicReference<>();
        List<Integer> changes = new ArrayList<>();
        CycleButton<Integer> cycle = Ui.cycleButton(List.of(10, 20, 30), value -> "Speed " + value)
            .onChange(changes::add);

        try (UiRuntime runtime = new UiRuntime(scope -> {
            selected.set(scope.state(1));
            return cycle.selectedIndex(selected.get());
        }, () -> text -> new Size(text.length(), 10), 120, 45)) {
            assertEquals(20, cycle.selected());
            assertTrue(runtime.focus(cycle.button()));
            assertTrue(runtime.keyDown(UiKey.SPACE, 0));
            assertEquals(2, selected.get().get());

            UiRect bounds = cycle.button().bounds();
            assertTrue(runtime.mouseDown(bounds.left() + 1, bounds.top() + 1, 0));
            assertTrue(runtime.mouseUp(bounds.left() + 1, bounds.top() + 1, 0));
            assertEquals(0, selected.get().get());
            assertEquals(10, cycle.selected());
            assertEquals(List.of(30, 10), changes);

            selected.get().set(2);
            assertEquals(30, cycle.selected());
            selected.get().set(-1);
            cycle.disabled(true);
            assertFalse(runtime.focus(cycle.button()));
            assertEquals(30, cycle.selected());
            assertEquals(List.of(30, 10), changes);
        }
        assertThrows(IllegalArgumentException.class, () -> Ui.cycleButton());
    }
}
