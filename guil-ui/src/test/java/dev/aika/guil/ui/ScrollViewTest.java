package dev.aika.guil.ui;

import dev.aika.guil.Direction;
import dev.aika.guil.Display;
import dev.aika.guil.Size;
import dev.aika.guil.Track;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class ScrollViewTest {
    @Test
    void styledScrollbarUsesTheSameGeometryForPaintingHitTestingAndDragging() {
        Button child = Ui.button("child").style(s -> s.size(100, 240).flexShrink(0));
        ScrollView view = Ui.scroll(child).style(s -> s.size(100, 80));
        view.styleSheet(GcssStyleSheet.parse("""
            scrollbar::part(track) { width: 12px; background: #123456; }
            scrollbar::part(thumb) { width: 6px; height: 20px; background: #aabbcc; }
            """));
        try (UiRuntime runtime = new UiRuntime(scope -> view, () -> text -> new Size(8, 10), 100, 80)) {
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas, -1, -1);
            assertEquals(List.of(new Rect(88, 0, 100, 80), new Rect(91, 0, 97, 20)), canvas.fills);
            assertSame(child, runtime.hitTest(87, 10));
            assertSame(view, runtime.hitTest(88, 10));
            assertTrue(runtime.mouseDown(94, 10, 0));
            assertTrue(runtime.mouseDrag(94, 40, 0, 0, 30));
            assertEquals(view.maxScrollY() / 2, view.scrollY());
            assertTrue(runtime.mouseUp(94, 40, 0));
            canvas.fills.clear();
            runtime.render(canvas, -1, -1);
            assertTrue(canvas.fills.contains(new Rect(91, 30, 97, 50)));
        }
    }

    @Test
    void thumbAloneInterceptsItsBoundsAndKeepsCaptureWhenPointerEventsChange() {
        Button child = Ui.button("child").style(s -> s.size(100, 240).flexShrink(0));
        ScrollView view = Ui.scroll(child).style(s -> s.size(100, 80));
        view.styleSheet(GcssStyleSheet.parse("""
            scrollbar::part(track) { width: 12px; pointer-events: none; }
            scrollbar::part(thumb) { width: 6px; height: 20px; opacity: 0; }
            scrollbar::part(thumb):active { pointer-events: none; }
            """));
        try (UiRuntime runtime = new UiRuntime(scope -> view, () -> text -> new Size(8, 10), 100, 80)) {
            assertSame(child, runtime.hitTest(89, 10));
            assertSame(child, runtime.hitTest(94, 60));
            runtime.mouseMove(94, 10);
            assertFalse(view.scrollbarTrack(true).hovered());
            assertTrue(view.scrollbarThumb(true).hovered());
            assertTrue(runtime.mouseDown(94, 10, 0));
            assertSame(child, runtime.hitTest(94, 10));
            assertTrue(runtime.mouseDrag(94, 40, 0, 0, 30));
            assertEquals(view.maxScrollY() / 2, view.scrollY());
            assertTrue(runtime.mouseUp(94, 40, 0));
        }
    }

    @Test
    void hiddenThumbLetsTrackCenterOnPressAndInactiveHorizontalTrackYieldsCorner() {
        Button child = Ui.button("child").style(s -> s.size(200, 160));
        ScrollView view = Ui.scrollBoth(child).style(s -> s.size(100, 80));
        view.styleSheet(GcssStyleSheet.parse("""
            scrollbar[orientation=vertical]::part(track) { width: 10px; }
            scrollbar[orientation=vertical]::part(thumb) { visibility: hidden; }
            scrollbar[orientation=horizontal]::part(track) { height: 10px; pointer-events: none; }
            """));
        try (UiRuntime runtime = new UiRuntime(scope -> view, () -> text -> new Size(8, 10), 100, 80)) {
            // Inside the hidden 40px thumb, a track press centers rather than grabs it.
            assertTrue(runtime.mouseDown(95, 30, 0));
            assertEquals(20f, view.scrollY());
            assertTrue(runtime.mouseUp(95, 30, 0));
            runtime.mouseMove(95, 75);
            assertTrue(view.scrollbarTrack(true).hovered());
            assertFalse(view.scrollbarTrack(false).hovered());
            assertTrue(runtime.mouseDown(95, 75, 0));
            assertEquals(view.maxScrollY(), view.scrollY());
            assertEquals(0f, view.scrollX());
            assertTrue(runtime.mouseUp(95, 75, 0));
        }
    }

    @Test
    void rtlScrollOriginRevealAndThumbDragUseTheRightEdge() {
        UiNode first = Ui.row().style(s -> s.size(100, 60).flexShrink(0));
        UiNode last = Ui.row().style(s -> s.size(100, 60).flexShrink(0));
        ScrollView view = Ui.scrollHorizontal(first, last).style(s -> s.size(100, 60));
        UiNode root = Ui.row(view).style(s -> s.direction(Direction.RTL).size(100, 60));
        try (UiRuntime runtime = new UiRuntime(scope -> root, () -> text -> Size.ZERO, 100, 60)) {
            assertEquals(100, first.bounds().right());
            assertEquals(0, last.bounds().right());
            assertTrue(view.scrollIntoView(last));
            runtime.layout();
            assertEquals(100, view.scrollX());
            assertEquals(0, last.bounds().left());
            assertTrue(runtime.mouseDown(25, 58, 0));
            assertTrue(runtime.mouseDrag(75, 58, 0, 50, 0));
            assertTrue(runtime.mouseUp(75, 58, 0));
            assertEquals(0, view.scrollX());
            runtime.layout();
            assertEquals(100, first.bounds().right());
        }
    }

    @Test
    void rtlVerticalTrackInterceptsTheLeftEdge() {
        ScrollView view = Ui.scroll(Ui.row().style(s -> s.size(100, 180).flexShrink(0)))
            .style(s -> s.size(100, 60).direction(Direction.RTL));
        try (UiRuntime runtime = new UiRuntime(scope -> view, () -> text -> Size.ZERO, 100, 60)) {
            assertTrue(runtime.mouseDown(2, 55, 0));
            assertTrue(view.scrollY() > 0);
        }
    }

    @Test
    void scrollRequestedBeforeFirstGeometryIsAppliedAfterLayout() {
        ScrollView view = Ui.scroll(Ui.text("tall").style(style -> style.size(50, 100)))
            .style(style -> style.size(50, 20))
            .scrollTo(0, 40);

        try (UiRuntime runtime = new UiRuntime(scope -> view, () -> text -> new Size(8, 10), 50, 20)) {
            assertEquals(40f, view.scrollY());
            assertTrue(view.maxScrollY() >= 80f);
        }
    }

    @Test
    void forwardsGridTemplatesToTheInnerContentContainer() {
        ScrollView view = Ui.scroll(Ui.text("a"), Ui.text("b"), Ui.text("c"))
            .style(style -> style.size(100, 25).display(Display.GRID)
                .columnTracks(Track.px(40), Track.px(40)).rowTracks(Track.px(10)));

        try (UiRuntime runtime = new UiRuntime(scope -> view, () -> text -> new Size(8, 10), 100, 25)) {
            List<UiNode> children = view.children();
            assertEquals(40, children.get(1).bounds().left() - children.get(0).bounds().left());
            assertEquals(0, children.get(0).bounds().top());
        }
    }

    @Test
    void scrollbarsRespectBordersDragBothAxesAndLeaveOtherChildHitsAlone() {
        AtomicInteger clicks = new AtomicInteger();
        Button button = Ui.button("child").onClick(clicks::incrementAndGet).style(style -> style.size(300, 200));
        ScrollView view = Ui.scrollBoth(button)
            .style(style -> style.size(100, 80).border(2).borderColor(0xff000000));
        view.theme(UiTheme.builder().scrollbarTrack(0xff112233).build());
        try (UiRuntime runtime = new UiRuntime(scope -> view, () -> text -> new Size(8, 10), 100, 80)) {
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas, 0, 0);
            assertTrue(canvas.fills.contains(new Rect(94, 2, 98, 78)), "vertical track stays inside the right border");
            assertTrue(canvas.fills.contains(new Rect(2, 74, 98, 78)), "horizontal track stays inside the bottom border");

            assertTrue(runtime.mouseDown(96, 10, 0), "vertical scrollbar intercepts its track");
            assertTrue(runtime.mouseDrag(96, 55, 0, 0, 45));
            assertTrue(view.scrollY() > 0);
            assertTrue(runtime.mouseUp(96, 55, 0));

            assertTrue(runtime.mouseDown(15, 76, 0), "horizontal scrollbar intercepts its track");
            assertTrue(runtime.mouseDrag(70, 76, 0, 55, 0));
            assertTrue(view.scrollX() > 0);
            assertTrue(runtime.mouseUp(70, 76, 0));

            assertTrue(runtime.mouseDown(10, 10, 0), "ordinary child area still receives pointer input");
            assertTrue(runtime.mouseUp(10, 10, 0));
            assertEquals(1, clicks.get());
        }
    }

    @Test
    void localThicknessControlsTrackClicksAndDragTravelOnBothAxes() {
        Button child = Ui.button("child").style(s -> s.size(200, 160));
        ScrollView view = Ui.scrollBoth(child).style(s -> s.size(100, 80));
        view.theme(UiTheme.builder().scrollbarTrack(0xff123456).metrics(m -> m.scrollbarThickness(10)).build());
        try (UiRuntime runtime = new UiRuntime(scope -> view, () -> text -> new Size(8, 10), 100, 80)) {
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas, 0, 0);
            assertTrue(canvas.fills.contains(new Rect(90, 0, 100, 80)));
            assertTrue(canvas.fills.contains(new Rect(0, 70, 100, 80)));
            assertSame(child, runtime.hitTest(89, 69));
            assertTrue(runtime.mouseDown(90, 0, 0));
            assertTrue(runtime.mouseDrag(90, 40, 0, 0, 40));
            assertEquals(view.maxScrollY(), view.scrollY());
            assertTrue(runtime.mouseUp(90, 40, 0));
            // The vertical thumb is under the horizontal track at this point.
            assertTrue(runtime.mouseDown(90, 70, 0));
            assertEquals(view.maxScrollX(), view.scrollX());
            assertTrue(runtime.mouseUp(90, 70, 0));
        }
    }

    @Test
    void outerTrackOwnsWheelInputAboveNestedScrollView() {
        ScrollView inner = Ui.scroll(Ui.button("child").style(s -> s.size(100, 320)))
            .style(s -> s.size(100, 160).flexShrink(0));
        ScrollView outer = Ui.scroll(inner).style(s -> s.size(100, 80));
        outer.theme(UiTheme.builder().metrics(m -> m.scrollbarThickness(10)).build());
        try (UiRuntime runtime = new UiRuntime(scope -> outer, () -> text -> new Size(8, 10), 100, 80)) {
            assertTrue(inner.interceptsPointer(90, 10), "inherits the parent theme");
            assertSame(outer, runtime.hitTest(90, 10));
            assertTrue(runtime.mouseScroll(90, 10, 0, -1));
            assertEquals(20f, outer.scrollY());
            assertEquals(0f, inner.scrollY());
            assertTrue(runtime.mouseScroll(89, 10, 0, -1));
            assertEquals(20f, inner.scrollY());
        }
    }

    @Test
    void horizontalViewMapsVerticalWheelByDefaultAndCanOptOut() {
        ScrollView view = Ui.scrollHorizontal(Ui.text("wide").style(s -> s.size(200, 20).flexShrink(0)))
            .style(s -> s.size(80, 20)).scrollStep(10);
        try (UiRuntime runtime = new UiRuntime(scope -> view, () -> text -> new Size(8, 10), 80, 20)) {
            assertTrue(runtime.mouseScroll(5, 5, 0, -1));
            assertEquals(10f, view.scrollX());
            view.verticalWheelAsHorizontal(false);
            assertFalse(runtime.mouseScroll(5, 5, 0, -1));
            assertEquals(10f, view.scrollX());
            assertTrue(runtime.mouseScroll(5, 5, -1, 0));
            assertEquals(20f, view.scrollX());
        }
    }

    @Test
    void horizontalGutterTracksOverflowVisibilityAndInheritedTheme() {
        var child = Ui.spacer().style(s -> s.size(120, 20).flexShrink(0));
        var view = Ui.scrollHorizontal(child).reserveHorizontalScrollbar(true);
        var root = Ui.column(view).style(s -> s.fill());
        try (var runtime = new UiRuntime(scope -> root, () -> text -> new Size(8, 10), 120, 80)) {
            assertEquals(20, view.bounds().height());
            runtime.resize(119, 80);
            runtime.layout();
            assertEquals(20 + UiMetrics.DEFAULT.scrollbarThickness(), view.bounds().height());
            root.theme(UiTheme.builder().metrics(m -> m.scrollbarThickness(9)).build());
            runtime.layout();
            assertEquals(29, view.bounds().height());
            assertEquals(20, child.bounds().height());
            assertTrue(view.interceptsPointer(5, 20));
            view.showScrollbar(false);
            runtime.layout();
            assertEquals(20, view.bounds().height());
            assertEquals(1, view.maxScrollX());
            view.showScrollbar(true);
            runtime.layout();
            assertEquals(29, view.bounds().height());
            runtime.resize(120, 80);
            runtime.layout();
            assertEquals(20, view.bounds().height());
        }
    }

    @Test
    void oversizedThicknessFitsTinyHorizontalTrackAndFullThumb() {
        ScrollView view = Ui.scrollHorizontal(Ui.text("wide").style(s -> s.size(80, 3).flexShrink(0)))
            .style(s -> s.size(8, 3));
        List<UiRect> bars = new ArrayList<>();
        view.theme(UiTheme.builder().metrics(m -> m.scrollbarThickness(Integer.MAX_VALUE))
            .scrollbarPainter((context, vertical, track, thumb) -> {
                bars.add(track);
                bars.add(thumb);
            }).build());
        try (UiRuntime runtime = new UiRuntime(scope -> view, () -> text -> new Size(8, 3), 8, 3)) {
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas, 0, 0);
            UiRect viewport = new UiRect(0, 0, 8, 3);
            assertEquals(List.of(viewport, viewport), bars);
            assertTrue(canvas.clips.contains(viewport));
            assertFalse(view.interceptsPointer(8, 0));
            assertTrue(runtime.mouseDown(0, 0, 0));
            assertTrue(runtime.mouseDrag(1, 0, 0, 1, 0));
            assertEquals(0f, view.scrollX(), "full thumb has no travel");
            assertTrue(runtime.mouseUp(1, 0, 0));
        }
    }

    private static final class RecordingCanvas implements PaintCanvas {
        private final List<Rect> fills = new ArrayList<>();

        @Override public void fillRect(int left, int top, int right, int bottom, int argb) {
            fills.add(new Rect(left, top, right, bottom));
        }
        @Override public void drawText(String text, int x, int y, int argb, boolean shadow) { }
        private final List<UiRect> clips = new ArrayList<>();
        @Override public void pushClip(int left, int top, int right, int bottom) {
            clips.add(new UiRect(left, top, right, bottom));
        }
        @Override public void popClip() { }
    }

    private record Rect(int left, int top, int right, int bottom) { }
}
