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
            assertEquals(101, slot.bounds().left());
            cycle.label(1, nativeText);
            runtime.theme(UiTheme.DEFAULT);
            runtime.layout();
            assertSame(slot, button.children().get(1));
            assertEquals(9, button.children().get(0).bounds().width());
            assertEquals(TextHorizontalAlign.CENTER, ((HostTextNode) button.children().get(0)).align());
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
