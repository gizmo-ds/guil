package dev.aika.guil.ui;

import dev.aika.guil.Direction;
import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class TabsIndicatorTest {
    private static final Motion TWEEN = Motion.tween(Duration.ofMillis(100), Easing.LINEAR);
    private static final String RED = "tabs::part(indicator) { background: #ff0000; }";
    private static final String FILLED = "tabs::part(indicator) { height: 100%; z-index: -1; background: #ff0000; }";
    private static final int COLOR = 0xffff0000;

    private final Clock host = new Clock();
    private final Canvas canvas = new Canvas();

    private static Tabs tabs(String... labels) {
        var tabs = new Tabs.Tab[labels.length];
        for (int i = 0; i < labels.length; i++) tabs[i] = new Tabs.Tab(labels[i], Ui.row());
        return Ui.tabs(tabs);
    }

    private UiRuntime mount(Tabs tabs, int width, String gcss) {
        tabs.styleSheet(GcssStyleSheet.parse(gcss.replace("tabs::", ":root::")));
        UiRuntime runtime = new UiRuntime(scope -> tabs, host, width, 60);
        runtime.render(canvas);
        return runtime;
    }

    private static UiRect tab(Tabs tabs, int index) { return tabs.children().get(0).children().get(index).bounds(); }

    private void frame(UiRuntime runtime, long millis) {
        host.nanos = millis * 1_000_000L;
        canvas.log.clear();
        canvas.red.clear();
        runtime.render(canvas);
    }

    @Test
    void slidesBetweenUnequalTabsAndReversesFromItsRenderedPosition() {
        Tabs tabs = tabs("A", "Medium", "A long label").indicatorMotion(TWEEN);
        try (UiRuntime runtime = mount(tabs, 300, RED)) {
            UiRect first = tab(tabs, 0);
            UiRect last = tab(tabs, 2);
            assertFalse(tabs.isAnimating());

            tabs.selectedIndex(2);
            assertTrue(tabs.isAnimating());
            assertEquals(first.left(), tabs.indicatorBounds().left());
            assertEquals(first.right(), tabs.indicatorBounds().right());

            frame(runtime, 50);
            UiRect half = tabs.indicatorBounds();
            assertEquals(Math.round((first.left() + last.left()) / 2.0), half.left());
            assertEquals(Math.round((first.right() + last.right()) / 2.0), half.right());
            assertEquals(List.of(half), canvas.red);

            tabs.selectedIndex(0);
            assertEquals(half, tabs.indicatorBounds());
            frame(runtime, 100);
            assertEquals(Math.round(half.left() / 2.0), tabs.indicatorBounds().left(), 1);
            frame(runtime, 150);
            assertFalse(tabs.isAnimating());
            assertEquals(first.width(), tabs.indicatorBounds().width());
            assertEquals(List.of(tabs.indicatorBounds()), canvas.red);
        }
    }

    @Test
    void reducingMotionFinishesTheSlideWithoutForgettingTheConfiguredMotion() {
        Tabs tabs = tabs("One", "Two").indicatorMotion(TWEEN);
        try (UiRuntime runtime = mount(tabs, 300, RED)) {
            tabs.selectedIndex(1);
            frame(runtime, 50);
            assertTrue(tabs.isAnimating());
            runtime.motionPreference(MotionPreference.REDUCED);
            assertFalse(tabs.isAnimating());
            assertEquals(tab(tabs, 1).left(), tabs.indicatorBounds().left());
            tabs.selectedIndex(0);
            assertFalse(tabs.isAnimating());
            runtime.motionPreference(null);
            tabs.selectedIndex(1);
            assertTrue(tabs.isAnimating());
        }
    }

    @Test
    void movesImmediatelyByDefaultAndWhenMotionIsCleared() {
        Tabs tabs = tabs("One", "Two", "Three");
        try (UiRuntime runtime = mount(tabs, 300, RED)) {
            tabs.selectedIndex(1);
            assertFalse(tabs.isAnimating());
            frame(runtime, 0);
            assertEquals(tab(tabs, 1).left(), tabs.indicatorBounds().left());

            tabs.indicatorMotion(TWEEN).selectedIndex(2);
            frame(runtime, 50);
            assertTrue(tabs.isAnimating());
            tabs.indicatorMotion(null);
            assertFalse(tabs.isAnimating());
            assertEquals(tab(tabs, 2).left(), tabs.indicatorBounds().left());
        }
    }

    @Test
    void boundSelectionStartsAtRestThenAnimatesStateChanges() {
        var state = new AtomicReference<State<Integer>>();
        Tabs tabs = tabs("One", "Two").indicatorMotion(TWEEN);
        try (UiRuntime runtime = new UiRuntime(scope -> {
            state.set(scope.state(1));
            return tabs.selectedIndex(state.get());
        }, host, 200, 60)) {
            runtime.render(canvas);
            assertFalse(tabs.isAnimating());
            assertEquals(tab(tabs, 1).left(), tabs.indicatorBounds().left());
            state.get().set(0);
            assertTrue(tabs.isAnimating());
            frame(runtime, 50);
            assertEquals(Math.round(tab(tabs, 1).left() / 2.0), tabs.indicatorBounds().left());
        }
    }

    @Test
    void negativeZIndexPaintsAboveTheListSurfaceAndBeneathEveryLabel() {
        Tabs tabs = tabs("One", "Two").indicatorMotion(TWEEN)
            .partPainter("list", ctx -> canvas.log.add("list"));
        try (UiRuntime runtime = mount(tabs, 200, FILLED)) {
            List<String> order = List.of("list", "indicator", "One", "Two");
            frame(runtime, 0);
            assertEquals(order, canvas.log);
            assertEquals(tab(tabs, 0), tabs.indicatorBounds());
            tabs.selectedIndex(1);
            frame(runtime, 50);
            assertEquals(order, canvas.log);
            frame(runtime, 100);
            assertEquals(order, canvas.log);
            assertEquals(tab(tabs, 1), tabs.indicatorBounds());
        }
    }

    @Test
    void defaultIndicatorStaysAboveLabelsAndBeneathTheFocusOutlineWhileMoving() {
        Tabs tabs = tabs("One", "Two").indicatorMotion(TWEEN).style(s -> s.focusOutlineColor(0xff00ff00));
        try (UiRuntime runtime = mount(tabs, 200, RED)) {
            assertTrue(runtime.focus(tabs, true));
            assertTrue(runtime.keyDown(UiKey.RIGHT));
            for (int millis : new int[]{50, 100}) {
                frame(runtime, millis);
                assertEquals(1, canvas.red.size());
                assertTrue(canvas.log.indexOf("indicator") > canvas.log.indexOf("One"));
                assertTrue(canvas.log.indexOf("indicator") < canvas.log.indexOf("outline"));
            }
        }
    }

    @Test
    void movingIndicatorStaysInsideTheOverflowViewport() {
        for (String gcss : List.of(RED, FILLED)) {
            Tabs tabs = tabs("First label", "Second label", "Third label").indicatorMotion(TWEEN);
            try (UiRuntime runtime = mount(tabs, 100, gcss)) {
                tabs.selectedIndex(2);
                for (int millis = 0; millis <= 100; millis += 10) {
                    frame(runtime, millis);
                    int arrow = runtime.theme().metrics().tabArrowWidth();
                    for (UiRect fill : canvas.red) {
                        assertTrue(fill.left() >= arrow && fill.right() <= 100 - arrow, fill + " at " + millis);
                    }
                }
                assertEquals(1, canvas.red.size());
                host.nanos = 0;
            }
        }
    }

    @Test
    void keepsFollowingItsTabWhenTheStripResizesOrReadsRightToLeft() {
        Tabs tabs = tabs("One", "Two").indicatorMotion(TWEEN).style(s -> s.direction(Direction.RTL));
        try (UiRuntime runtime = mount(tabs, 200, "tabs::part(tab) { flex-grow: 1; flex-basis: 0; }" + FILLED)) {
            assertTrue(tab(tabs, 0).left() > tab(tabs, 1).left());
            tabs.selectedIndex(1);
            frame(runtime, 50);
            assertEquals((tab(tabs, 0).left() + tab(tabs, 1).left()) / 2, tabs.indicatorBounds().left());
            runtime.resize(120, 60);
            frame(runtime, 100);
            assertEquals(tab(tabs, 1), tabs.indicatorBounds());
        }
    }

    @Test
    void bouncingIndicatorKeepsItsWidthOnNarrowTabs() {
        Motion spring = Motion.spring(Duration.ofMillis(200), 0.5);
        for (String gcss : List.of(RED, FILLED)) {
            for (int target : new int[]{0, 2}) {
                host.nanos = 0;
                Tabs tabs = tabs("X", "Very long label", "X").selectedIndex(1).indicatorMotion(spring);
                try (UiRuntime runtime = mount(tabs, 300, gcss)) {
                    int narrowest = tab(tabs, target).width();
                    tabs.selectedIndex(target);
                    for (int millis = 0; millis <= 120; millis += 5) {
                        frame(runtime, millis);
                        assertTrue(tabs.indicatorBounds().width() >= narrowest, "at " + millis);
                        assertEquals(1, canvas.red.size(), "at " + millis);
                    }
                    UiRect interrupted = tabs.indicatorBounds();
                    tabs.selectedIndex(1);
                    assertEquals(interrupted, tabs.indicatorBounds());
                }
            }
        }
    }

    private static final class Clock implements UiHost {
        private long nanos;
        @Override public long nanoTime() { return nanos; }
        @Override public TextMeasurer textMeasurer() { return text -> new Size(text.length() * 6, 10); }
    }

    private static final class Canvas implements PaintCanvas {
        private final List<String> log = new ArrayList<>();
        private final List<UiRect> red = new ArrayList<>();

        @Override public void fillRect(int l, int t, int r, int b, int argb) {
            if (argb == COLOR) {
                log.add("indicator");
                red.add(new UiRect(l, t, r, b));
            } else if (argb == 0xff00ff00) {
                log.add("outline");
            }
        }
        @Override public void drawText(String text, int x, int y, int argb, boolean shadow) { log.add(text); }
        @Override public void pushClip(int l, int t, int r, int b) { }
        @Override public void popClip() { }
    }
}
