package dev.aika.guil.ui;

import dev.aika.guil.Direction;
import dev.aika.guil.Length;
import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class SplitTest {
    private static final UiHost HOST = () -> text -> Size.ZERO;

    @Test
    void scaledDragKeepsGrabOffsetAndReportsMotionEvenAtTheLimit() {
        record Event(String kind, Length size) {}
        List<Event> events = new ArrayList<>();
        List<Length> commits = new ArrayList<>();
        Split split = Ui.split(Ui.row(), Ui.row()).dividerSize(8).size(Length.percent(25)).max(Length.px(150))
            .onCommit(commits::add)
            .onDragStart(size -> events.add(new Event("start", size)))
            .onChange(size -> events.add(new Event("change", size)))
            .onDragMove(size -> events.add(new Event("move", size)))
            .onDragEnd(size -> events.add(new Event("end", size)));
        split.transformOrigin(0, 0).visual(v -> v.scale(0.5));
        split.divider().add(Ui.row().style(s -> s.size(8, 40)));
        try (UiRuntime runtime = new UiRuntime(scope -> split, HOST, 208, 40)) {
            runtime.render(new TransformCanvas(), 28, 10);
            assertFalse(runtime.mouseDown(28, 10, 1));
            assertTrue(runtime.mouseDown(28, 10, 0)); // 6 logical pixels into the divider
            assertEquals(List.of(new Event("start", Length.percent(25))), events);
            assertTrue(runtime.mouseDrag(53, 10, 0, 25, 0));
            runtime.layout();
            assertEquals(100, split.firstPane().bounds().width());
            assertTrue(runtime.mouseDrag(110, 10, 0, 57, 0));
            assertTrue(runtime.mouseDrag(120, 10, 0, 10, 0));
            assertTrue(commits.isEmpty());
            assertTrue(runtime.mouseUp(120, 10, 0));
            Length half = Length.percent(50);
            Length limit = Length.percent(75);
            assertEquals(List.of(limit), commits);
            assertEquals(List.of(new Event("start", Length.percent(25)), new Event("change", half),
                new Event("move", half), new Event("change", limit), new Event("move", limit),
                new Event("move", limit), new Event("end", limit)), events);
        }
    }

    @Test
    void clicksAndCancelledDragsDoNotCommit() {
        List<Length> commits = new ArrayList<>();
        Split split = Ui.split(Ui.row(), Ui.row()).onCommit(commits::add);
        try (UiRuntime runtime = new UiRuntime(scope -> split, HOST, 103, 40)) {
            assertTrue(runtime.mouseDown(51, 10, 0));
            assertTrue(runtime.mouseUp(51, 10, 0));
            assertTrue(runtime.mouseDown(51, 10, 0));
            assertTrue(runtime.mouseDrag(76, 10, 0, 25, 0));
            assertEquals(Length.percent(75), split.size());
            runtime.clearFocus();
            runtime.mouseUp(76, 10, 0);
            assertTrue(commits.isEmpty());
        }
    }

    @Test
    void cancellingCaptureEndsTheGestureOnceWithoutCommitting() {
        for (boolean resize : new boolean[]{true, false}) {
            var events = new ArrayList<String>();
            var split = Ui.split(Ui.row(), Ui.row())
                .onDragStart(value -> events.add("start"))
                .onDragEnd(value -> events.add("end " + value))
                .onCommit(value -> events.add("commit"));
            try (var runtime = new UiRuntime(scope -> split, HOST, 103, 40)) {
                assertTrue(runtime.mouseDown(51, 10, 0));
                assertTrue(runtime.mouseDrag(76, 10, 0, 25, 0));
                if (resize) runtime.resize(203, 40);
                else split.disabled(true);
                assertEquals(List.of("start", "end " + Length.percent(75)), events);
                assertFalse(runtime.mouseUp(76, 10, 0));
            }
            assertEquals(2, events.size());
        }
    }

    @Test
    void disablingInsideStartCancelsEvenBeforeTheFirstMove() {
        var events = new ArrayList<String>();
        var split = Ui.split(Ui.row(), Ui.row());
        split.onDragStart(value -> {
            events.add("start");
            split.disabled(true);
        }).onDragEnd(value -> events.add("end"));
        try (var runtime = new UiRuntime(scope -> split, HOST, 103, 40)) {
            assertTrue(runtime.mouseDown(51, 10, 0));
            assertFalse(runtime.mouseDrag(60, 10, 0, 9, 0));
            assertFalse(runtime.mouseUp(60, 10, 0));
            assertEquals(List.of("start", "end"), events);
        }
    }

    @Test
    void dividerStaysHighlightedOutsideItsBoundsUntilRelease() {
        var split = Ui.split(Ui.row(), Ui.row()).max(Length.px(60));
        var canvas = new TransformCanvas() {
            int color;
            @Override public void fillRect(int left, int top, int right, int bottom, int argb) {
                if (left <= 61 && 61 < right && top <= 20 && 20 < bottom) color = argb;
            }
        };
        try (var runtime = new UiRuntime(scope -> split, HOST, 103, 40)) {
            assertTrue(runtime.mouseDown(51, 10, 0));
            assertTrue(runtime.mouseDrag(95, 10, 0, 44, 0));
            runtime.render(canvas, 95, 10);
            assertEquals(new UiRect(60, 0, 63, 40), split.divider().bounds());
            assertEquals(runtime.theme().accentColor(), canvas.color);
            assertTrue(runtime.mouseUp(95, 10, 0));
            runtime.render(canvas, 95, 10);
            assertEquals(runtime.theme().controlBorder(), canvas.color);
        }
    }

    @Test
    void resizeResolvesConflictingLimitsWithoutLosingTheBoundRequest() {
        AtomicReference<State<Length>> request = new AtomicReference<>();
        List<Length> changes = new ArrayList<>();
        Split split = Ui.split(Ui.row(), Ui.row()).min(Length.px(80)).max(Length.percent(75)).onChange(changes::add);
        try (UiRuntime runtime = new UiRuntime(scope -> {
            request.set(scope.state(Length.px(140)));
            return split.size(request.get());
        }, HOST, 203, 40)) {
            assertEquals(140, split.firstPane().bounds().width());
            runtime.resize(103, 40);
            runtime.layout();
            assertEquals(75, split.firstPane().bounds().width());
            assertEquals(Length.px(140), request.get().get());
            assertEquals(Length.px(140), split.size());
            runtime.resize(203, 40);
            runtime.layout();
            assertEquals(140, split.firstPane().bounds().width());
            request.get().set(Length.px(10));
            runtime.layout();
            assertEquals(80, split.firstPane().bounds().width());
            assertTrue(changes.isEmpty());
            assertTrue(runtime.focus(split.divider()));
            assertTrue(runtime.keyDown(UiKey.RIGHT));
            assertEquals(Length.px(81), request.get().get());
            assertEquals(List.of(Length.px(81)), changes);
        }
    }

    @Test
    void disablingReclaimsTheDividerSpaceButLeavesBothPanesClickable() {
        List<String> clicks = new ArrayList<>();
        AtomicReference<State<Boolean>> disabled = new AtomicReference<>();
        Split split = Ui.split(Ui.row().style(s -> s.size(30, 20)).onClick(() -> clicks.add("first")),
            Ui.row().style(s -> s.size(30, 20)).onClick(() -> clicks.add("second"))).dividerSize(10);
        try (UiRuntime runtime = new UiRuntime(scope -> {
            disabled.set(scope.state(false));
            return split.disabled(disabled.get());
        }, HOST, 100, 20)) {
            assertEquals(new UiRect(45, 0, 55, 20), split.divider().bounds());
            disabled.get().set(true);
            runtime.layout();
            assertTrue(split.divider().visibleBounds().isEmpty());
            assertEquals(new UiRect(0, 0, 50, 20), split.firstPane().bounds());
            assertEquals(new UiRect(50, 0, 100, 20), split.secondPane().bounds());
            for (int x : new int[]{10, 52}) {
                assertTrue(runtime.mouseDown(x, 10, 0));
                assertTrue(runtime.mouseUp(x, 10, 0));
            }
            assertEquals(List.of("first", "second"), clicks);
            disabled.get().set(false);
            runtime.layout();
            assertEquals(10, split.divider().visibleBounds().width());
        }
    }

    @Test
    void dividerCssOverridesComponentThicknessAndLeavesThePanesTheirShare() {
        for (int pixels : new int[]{3, 7}) {
            var split = Ui.split(Ui.row(), Ui.row()).dividerSize(pixels);
            try (var runtime = new UiRuntime(scope -> split, HOST, 211, 200)) {
                runtime.styleSheet(CssStyleSheet.parse("split::part(divider) { flex-basis: 11px; }"));
                runtime.layout();
                assertEquals(new UiRect(100, 0, 111, 200), split.divider().bounds());
                split.dividerSize(9);
                runtime.layout();
                assertEquals(100, split.secondPane().bounds().width());
                assertEquals(11, split.divider().bounds().width());
                runtime.styleSheet(null);
                runtime.layout();
                assertEquals(new UiRect(101, 0, 110, 200), split.divider().bounds());
                split.vertical(true).size(Length.percent(25));
                runtime.styleSheet(CssStyleSheet.parse("split::part(divider) { flex-basis: 10%; }"));
                runtime.layout();
                assertEquals(new UiRect(0, 45, 211, 65), split.divider().bounds());
            }
        }
    }

    @Test
    void autoBasisTracksMainAxisSizeWhenStylesOrOrientationChange() {
        var split = Ui.split(Ui.row(), Ui.row());
        try (var runtime = new UiRuntime(scope -> split, HOST, 208, 208)) {
            runtime.styleSheet(CssStyleSheet.parse("split::part(divider) { flex-basis: auto; width: 8px; }"));
            runtime.layout();
            assertEquals(new UiRect(100, 0, 108, 208), split.divider().bounds());

            runtime.styleSheet(CssStyleSheet.parse("split::part(divider) { flex-basis: auto; width: 12px; height: 8px; }"));
            runtime.layout();
            assertEquals(98, split.firstPane().bounds().width());
            assertEquals(98, split.secondPane().bounds().width());
            split.vertical(true);
            runtime.layout();
            assertEquals(100, split.firstPane().bounds().height());
            assertEquals(100, split.secondPane().bounds().height());

            runtime.styleSheet(CssStyleSheet.parse("split::part(divider) { flex-basis: auto; height: 12px; }"));
            runtime.layout();
            assertEquals(new UiRect(0, 98, 208, 110), split.divider().bounds());
            runtime.styleSheet(CssStyleSheet.parse("split::part(divider) { flex-basis: 8px; height: 12px; }"));
            runtime.layout();
            assertEquals(new UiRect(0, 100, 208, 108), split.divider().bounds());
        }
    }

    @Test
    void nestedVerticalDividerUsesItsOwnAxisAndAvailableSpace() {
        Split inner = Ui.split(Ui.row(), Ui.row()).vertical(true).size(Length.percent(25));
        Split outer = Ui.split(Ui.row(), inner);
        outer.styleSheet(CssStyleSheet.parse("""
            split[orientation=vertical]::part(divider) { color: #123456; }
            split[orientation=horizontal]::part(divider) { color: #abcdef; }
            """));
        try (UiRuntime runtime = new UiRuntime(scope -> outer, HOST, 203, 103)) {
            assertEquals(new UiRect(103, 0, 203, 25), inner.firstPane().bounds());
            assertEquals(new UiRect(103, 28, 203, 103), inner.secondPane().bounds());
            assertEquals(0xff123456, inner.divider().style().textColor());
            assertEquals(0xffabcdef, outer.divider().style().textColor());
            assertTrue(runtime.mouseDown(150, 26, 0));
            assertTrue(runtime.mouseDrag(50, 51, 0, -100, 25));
            assertTrue(runtime.mouseUp(50, 51, 0));
            assertEquals(Length.percent(50), inner.size());
            assertTrue(runtime.keyDown(UiKey.DOWN));
            runtime.layout();
            assertEquals(new UiRect(103, 51, 203, 54), inner.divider().bounds());
            assertEquals(100, outer.firstPane().bounds().width());
        }
    }

    @Test
    void rtlArrowsMoveTheDividerPhysicallyButHomeAndEndSelectSizeLimits() {
        List<Length> commits = new ArrayList<>();
        Split split = Ui.split(Ui.row(), Ui.row()).size(Length.px(60)).min(Length.percent(20)).max(Length.px(90))
            .onCommit(commits::add);
        split.style(s -> s.direction(Direction.RTL));
        try (UiRuntime runtime = new UiRuntime(scope -> split, HOST, 103, 40)) {
            assertEquals(new UiRect(43, 0, 103, 40), split.firstPane().bounds());
            assertTrue(runtime.keyDown(UiKey.TAB));
            assertTrue(runtime.keyDown(UiKey.LEFT));
            assertEquals(Length.px(61), split.size());
            assertTrue(runtime.keyDown(UiKey.RIGHT));
            assertEquals(Length.px(60), split.size());
            runtime.keyDown(UiKey.DOWN);
            assertEquals(Length.px(60), split.size());
            assertTrue(runtime.keyDown(UiKey.HOME));
            assertEquals(Length.px(20), split.size());
            assertTrue(runtime.keyDown(UiKey.END));
            assertEquals(Length.px(90), split.size());
            runtime.keyDown(UiKey.LEFT);
            assertEquals(List.of(Length.px(61), Length.px(60), Length.px(20), Length.px(90)), commits);
        }
    }

    @Test
    void shiftArrowsMoveTenLogicalPixelsOnTheActiveAxisAndRespectLimits() {
        var commits = new ArrayList<Length>();
        var split = Ui.split(Ui.row(), Ui.row()).max(Length.px(65)).onCommit(commits::add);
        try (var runtime = new UiRuntime(scope -> split, HOST, 103, 103)) {
            assertTrue(runtime.focus(split.divider()));
            assertTrue(runtime.keyDown(UiKey.RIGHT, KeyModifiers.SHIFT));
            assertEquals(Length.percent(60), split.size());
            split.style(s -> s.direction(Direction.RTL));
            assertTrue(runtime.keyDown(UiKey.LEFT, KeyModifiers.SHIFT));
            assertEquals(Length.percent(65), split.size());
            assertTrue(runtime.keyDown(UiKey.RIGHT, KeyModifiers.SHIFT));
            split.vertical(true);
            assertTrue(runtime.keyDown(UiKey.UP, KeyModifiers.SHIFT));
            assertTrue(runtime.keyDown(UiKey.DOWN, KeyModifiers.SHIFT));
            assertEquals(List.of(Length.percent(60), Length.percent(65), Length.percent(55),
                Length.percent(45), Length.percent(55)), commits);
        }
    }

    @Test
    void crossAxisMotionDoesNotWriteBackRoundedPercentageAndOversizedContentStaysClipped() {
        var large = Ui.button("Wide").style(s -> s.size(300, 40).flexShrink(0));
        var split = Ui.split(large, Ui.row());
        List<Length> changes = new ArrayList<>();
        split.onChange(changes::add);
        try (var runtime = new UiRuntime(scope -> split, HOST, 104, 40)) {
            int x = split.divider().bounds().left() + 1;
            assertEquals(split.firstPane().bounds(), large.visibleBounds());
            assertEquals(CursorShape.RESIZE_EW, runtime.cursorAt(x, 10));
            assertTrue(runtime.mouseDown(x, 10, 0));
            assertTrue(runtime.mouseDrag(x, 30, 0, 0, 20));
            assertTrue(runtime.mouseUp(x, 30, 0));
            assertTrue(changes.isEmpty());
            assertEquals(Length.percent(50), split.size());
            split.size(Length.px(400));
            runtime.layout();
            assertEquals(101, split.firstPane().bounds().width());
            assertEquals(104, split.divider().bounds().right());
            runtime.resize(2, 40);
            runtime.layout();
            assertTrue(split.firstPane().visibleBounds().isEmpty());
            assertTrue(split.secondPane().visibleBounds().isEmpty());
            assertEquals(2, split.divider().visibleBounds().width());
        }
    }

    @Test
    void rejectsUnsupportedSizesAndLimits() {
        Split split = Ui.split(Ui.row(), Ui.row());
        assertEquals("size must not be null", assertThrows(NullPointerException.class, () -> split.size((Length) null)).getMessage());
        assertEquals("min must not be null", assertThrows(NullPointerException.class, () -> split.min(null)).getMessage());
        assertEquals("max must not be null", assertThrows(NullPointerException.class, () -> split.max(null)).getMessage());
        assertThrows(IllegalArgumentException.class, () -> split.size(Length.AUTO));
        assertThrows(IllegalArgumentException.class, () -> split.min(Length.px(-1)));
        assertThrows(IllegalArgumentException.class, () -> split.max(Length.percent(101)));
        assertThrows(IllegalArgumentException.class, () -> split.dividerSize(0));
    }

    private static class TransformCanvas implements PaintCanvas {
        @Override public boolean supportsTransforms() { return true; }
        @Override public void fillRect(int left, int top, int right, int bottom, int argb) { }
        @Override public void drawText(String text, int x, int y, int argb, boolean shadow) { }
        @Override public void pushClip(int left, int top, int right, int bottom) { }
        @Override public void popClip() { }
    }
}
