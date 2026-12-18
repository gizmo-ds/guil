package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import static dev.aika.guil.ui.CursorShape.*;
import static org.junit.jupiter.api.Assertions.*;

class CursorTest {
    private static final UiHost HOST = () -> text -> new Size(text.length() * 6f, 10);

    @Test
    void passiveCursorDoesNotCaptureInputAndCanBeCleared() {
        UiNode node = Ui.row().style(s -> s.size(20, 20));
        node.cursor(TEXT);
        try (UiRuntime runtime = new UiRuntime(scope -> node, HOST, 80, 50)) {
            assertEquals(TEXT, runtime.cursorAt(2, 2));
            assertFalse(runtime.capturesPointerAt(2, 2));
            assertFalse(runtime.mouseDown(2, 2, 0));
            node.cursor(null);
            assertEquals(DEFAULT, runtime.cursorAt(2, 2));
        }
    }

    @Test
    void transformedButtonIgnoresTooltipButNotModalBackdrop() {
        Button button = Ui.button().style(s -> s.size(40, 20));
        button.transformOrigin(0, 0).visual(v -> v.scale(0.5));
        try (UiRuntime runtime = new UiRuntime(scope -> button, HOST, 100, 60)) {
            runtime.showTooltip(Ui.button().disabled(true), 0, 0);
            runtime.render(new PaintCanvas() {
                @Override public boolean supportsTransforms() { return true; }
                @Override public void pushTransform(double x, double y, double scale, double alpha) {}
                @Override public void fillRect(int l, int t, int r, int b, int argb) {}
                @Override public void drawText(String text, int x, int y, int argb, boolean shadow) {}
                @Override public void pushClip(int l, int t, int r, int b) {}
                @Override public void popClip() {}
            });
            assertEquals(POINTER, runtime.cursorAt(19, 5));
            assertEquals(DEFAULT, runtime.cursorAt(20, 5));
            runtime.showModal(Ui.button().disabled(true).style(s -> s.size(30, 20)), 50, 0);
            assertEquals(DEFAULT, runtime.cursorAt(5, 5));
            assertEquals(DISABLED, runtime.cursorAt(55, 5));
        }
    }

    @Test
    void dragCursorFollowsCaptureUntilCancelledOrUnmounted() {
        UiNode node = Ui.row().style(s -> s.size(20, 20)).onDrag(0, (x, y, dx, dy) -> {});
        node.cursor(GRAB);
        node.dragCursor(GRABBING);
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.row(), HOST, 80, 50)) {
            UiOverlay layer = runtime.showOverlay(node, 0, 0);
            assertEquals(GRAB, runtime.cursorAt(2, 2));
            for (Runnable interrupt : new Runnable[]{runtime::clearFocus, layer::close}) {
                assertTrue(runtime.mouseDown(2, 2, 0));
                assertTrue(runtime.mouseDrag(40, 2, 0, 38, 0));
                assertEquals(GRABBING, runtime.cursorAt(40, 2));
                interrupt.run();
                assertEquals(DEFAULT, runtime.cursorAt(40, 2));
            }
        }
    }

    @Test
    void clearedDragCursorDoesNotOverrideTheHitTarget() {
        UiNode node = Ui.row().style(s -> s.size(20, 20)).onDrag(0, (x, y, dx, dy) -> {});
        node.dragCursor(GRABBING);
        node.dragCursor(null);
        try (UiRuntime runtime = new UiRuntime(scope -> node, HOST, 80, 50)) {
            assertTrue(runtime.mouseDown(2, 2, 0));
            assertTrue(runtime.mouseDrag(40, 2, 0, 38, 0));
            assertEquals(DEFAULT, runtime.cursorAt(40, 2));
        }
    }

    @Test
    void sliderResizeCursorIsLimitedToThumbEvenDuringDrag() {
        Slider slider = Ui.slider(0, 10).value(5).style(s -> s.size(100, 18));
        try (UiRuntime runtime = new UiRuntime(scope -> slider, HOST, 150, 50)) {
            UiRect thumb = slider.thumbBounds();
            assertEquals(RESIZE_EW, runtime.cursorAt(thumb.left(), 5));
            assertEquals(DEFAULT, runtime.cursorAt(thumb.right(), 5));
            assertEquals(DEFAULT, runtime.cursorAt(thumb.left(), thumb.top() - 1));
            assertTrue(runtime.mouseDown(50, 5, 0));
            assertTrue(runtime.mouseDrag(120, 5, 0, 70, 0));
            assertEquals(DEFAULT, runtime.cursorAt(120, 5));
        }
    }

    @Test
    void onlyTabLabelsAndAvailableArrowsPoint() {
        Tabs tabs = Ui.tabs(new Tabs.Tab("Route", Ui.row()), new Tabs.Tab("Config", Ui.row()),
            new Tabs.Tab("Role", Ui.row()), new Tabs.Tab("Status", Ui.row())).style(s -> s.widthPercent(100));
        tabs.theme(UiTheme.builder().metrics(m -> m.tabPadding(6, 10).tabGap(2)).build());
        try (UiRuntime runtime = new UiRuntime(scope -> tabs, HOST, 130, 100)) {
            UiRect first = tabs.children().get(0).children().get(0).bounds();
            assertEquals(DEFAULT, runtime.cursorAt(2, 5));
            assertEquals(POINTER, runtime.cursorAt(first.left() + 2, 5));
            assertEquals(DEFAULT, runtime.cursorAt(first.right(), 5));
            assertEquals(POINTER, runtime.cursorAt(128, 5));
            tabs.selectedIndex(3);
            assertEquals(POINTER, runtime.cursorAt(2, 5));
            assertEquals(DEFAULT, runtime.cursorAt(128, 5));
        }
    }

    @Test
    void nonFiniteDragCancelsCustomCapture() {
        UiNode node = Ui.custom().onInput(new CustomInputHandler() {
            @Override public boolean onMouseDown(UiNode n, double x, double y, int b) { return true; }
            @Override public boolean onMouseDrag(UiNode n, double x, double y, int b, double dx, double dy) { return true; }
        }).style(s -> s.size(20, 20)).dragCursor(GRABBING);
        try (UiRuntime runtime = new UiRuntime(scope -> node, HOST, 80, 50)) {
            assertTrue(runtime.mouseDown(2, 2, 0));
            assertTrue(runtime.mouseDrag(40, 2, 0, 38, 0));
            assertEquals(GRABBING, runtime.cursorAt(40, 2));
            assertFalse(runtime.mouseDrag(40, 2, 0, Double.NaN, 0));
            assertEquals(DEFAULT, runtime.cursorAt(40, 2));
        }
    }

    @Test
    void cursorResolverIsPassiveAndFallsBackToNodeAndAncestorCursors() {
        UiNode child = Ui.row().style(s -> s.size(40, 20))
            .cursorResolver((x, y) -> x < 15 ? POINTER : null);
        UiNode parent = Ui.row(child).style(s -> s.size(60, 20)).cursor(GRAB);
        try (UiRuntime runtime = new UiRuntime(scope -> parent, HOST, 80, 50)) {
            assertEquals(POINTER, runtime.cursorAt(5, 5));
            assertEquals(GRAB, runtime.cursorAt(25, 5));
            assertFalse(runtime.capturesPointerAt(5, 5));
            assertFalse(runtime.mouseDown(5, 5, 0));

            child.cursor(TEXT);
            assertEquals(POINTER, runtime.cursorAt(5, 5));
            assertEquals(TEXT, runtime.cursorAt(25, 5));

            child.cursorResolver(null);
            assertEquals(TEXT, runtime.cursorAt(5, 5));
            child.cursor(null);
            assertEquals(GRAB, runtime.cursorAt(5, 5));
        }
    }

    @Test
    void disabledPassiveNodeOnlyShowsDisabledWhereItsCursorApplies() {
        UiNode child = Ui.custom().disabled(true).style(s -> s.size(40, 20))
            .cursorResolver((x, y) -> x < 15 ? POINTER : null);
        UiNode parent = Ui.row(child).cursor(GRAB);
        try (UiRuntime runtime = new UiRuntime(scope -> parent, HOST, 80, 50)) {
            assertEquals(DISABLED, runtime.cursorAt(5, 5));
            assertEquals(GRAB, runtime.cursorAt(25, 5));

            parent.cursor(null);
            assertEquals(DEFAULT, runtime.cursorAt(25, 5));
            child.cursor(TEXT);
            assertEquals(DISABLED, runtime.cursorAt(25, 5));
        }
    }

    @Test
    void cursorResolverReceivesUntransformedCoordinatesAndRespectsDisabledAndControlDefaults() {
        Button button = Ui.button("Go").style(s -> s.size(40, 20))
            .transformOrigin(0, 0).visual(v -> v.scale(0.5))
            .cursorResolver((x, y) -> x >= 20 ? RESIZE_EW : null);
        try (UiRuntime runtime = new UiRuntime(scope -> button, HOST, 100, 60)) {
            runtime.render(new PaintCanvas() {
                @Override public boolean supportsTransforms() { return true; }
                @Override public void pushTransform(double x, double y, double scale, double alpha) {}
                @Override public void fillRect(int l, int t, int r, int b, int argb) {}
                @Override public void drawText(String text, int x, int y, int argb, boolean shadow) {}
                @Override public void pushClip(int l, int t, int r, int b) {}
                @Override public void popClip() {}
            });
            // Screen x=5 maps to layout x=10 (<20 -> null -> Button default POINTER).
            assertEquals(POINTER, runtime.cursorAt(5, 5));
            // Screen x=15 maps to layout x=30 (>=20 -> RESIZE_EW).
            assertEquals(RESIZE_EW, runtime.cursorAt(15, 5));
            assertEquals(DEFAULT, runtime.cursorAt(25, 5));

            button.disabled(true);
            assertEquals(DISABLED, runtime.cursorAt(5, 5));
            assertEquals(DISABLED, runtime.cursorAt(15, 5));
        }
    }
}
