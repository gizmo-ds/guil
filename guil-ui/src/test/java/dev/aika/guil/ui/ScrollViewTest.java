package dev.aika.guil.ui;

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

    private static final class RecordingCanvas implements PaintCanvas {
        private final List<Rect> fills = new ArrayList<>();

        @Override public void fillRect(int left, int top, int right, int bottom, int argb) {
            fills.add(new Rect(left, top, right, bottom));
        }
        @Override public void drawText(String text, int x, int y, int argb) { }
        @Override public void pushClip(int left, int top, int right, int bottom) { }
        @Override public void popClip() { }
    }

    private record Rect(int left, int top, int right, int bottom) { }
}
