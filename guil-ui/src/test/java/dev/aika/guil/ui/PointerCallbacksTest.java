package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class PointerCallbacksTest {
    private static final UiHost HOST = () -> text -> new Size(text.length(), 10);

    @Test
    void ordinaryNodesHandleOnlyRegisteredButtonsAndReleaseInside() {
        List<Integer> clicks = new ArrayList<>();
        UiNode node = Ui.column(Ui.text("label")).style(s -> s.size(30, 20))
            .onClick(() -> clicks.add(0)).onRightClick(() -> clicks.add(1)).onClick(2, () -> clicks.add(2));
        try (UiRuntime runtime = new UiRuntime(scope -> node, HOST, 80, 50)) {
            assertTrue(runtime.capturesPointerAt(3, 3));
            assertFalse(runtime.mouseDown(3, 3, 3));
            for (int button = 0; button < 3; button++) {
                assertTrue(runtime.mouseDown(3, 3, button));
                assertTrue(runtime.mouseUp(3, 3, button));
            }
            assertTrue(runtime.mouseDown(3, 3, 1));
            assertTrue(runtime.mouseUp(50, 3, 1));
            assertEquals(List.of(0, 1, 2), clicks);
            assertNull(runtime.focused());
        }
    }

    @Test
    void capturedDragContinuesOutsideAndReplacesTheClick() {
        List<Double> deltas = new ArrayList<>();
        List<Double> end = new ArrayList<>();
        UiNode node = Ui.row().style(s -> s.size(30, 20))
            .onClick(2, () -> fail("drag must not click"))
            .onDrag(2, new UiNode.DragHandler() {
                @Override public void drag(double x, double y, double dx, double dy) {
                    deltas.addAll(List.of(x, y, dx, dy));
                }

                @Override public void end(double x, double y, UiNode target) { end.addAll(List.of(x, y)); }
            })
            .visual(visual -> visual.scale(2));
        try (UiRuntime runtime = new UiRuntime(scope -> node, HOST, 80, 50)) {
            runtime.render(new TransformCanvas(), 5, 5);
            assertTrue(runtime.mouseDown(5, 5, 2));
            assertTrue(runtime.mouseDrag(9, 11, 2, 4, 6));
            assertTrue(runtime.mouseDrag(70, 45, 2, 61, 34));
            assertTrue(runtime.mouseUp(9, 11, 2));
            assertEquals(List.of(2.0, 3.0), deltas.subList(2, 4));
            assertEquals(List.of(30.5, 17.0), deltas.subList(6, 8));
            assertEquals(List.of(9.0, 11.0), end);
        }
    }

    @Test
    void hoverTracksTheNearestListenerAndRespondsToStationaryLayoutChanges() {
        List<String> events = new ArrayList<>();
        UiNode child = Ui.row().style(s -> s.size(20, 10)).onHover(entered -> events.add("child " + entered));
        UiNode parent = Ui.column(child, Ui.text("label")).style(s -> s.size(40, 30))
            .onHover(entered -> events.add("parent " + entered));
        try (UiRuntime runtime = new UiRuntime(scope -> parent, HOST, 80, 60)) {
            runtime.mouseMove(5, 5);
            runtime.mouseMove(8, 5);
            child.visible(false);
            runtime.render(new TransformCanvas(), 8, 5);
            runtime.mouseMove(70, 50);
            assertEquals(List.of("child true", "child false", "parent true", "parent false"), events);
        }
    }

    @Test
    void detachingHoveredPageDoesNotCallIntoDisposedState() {
        AtomicReference<State<Boolean>> open = new AtomicReference<>();
        AtomicReference<State<Boolean>> hovered = new AtomicReference<>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            open.set(scope.state(true));
            return Ui.switchOn(open.get(), visible -> visible ? page -> {
                hovered.set(page.state(false));
                return Ui.row().style(s -> s.size(30, 20)).onHover(hovered.get()::set);
            } : null);
        }, HOST, 80, 60)) {
            runtime.mouseMove(5, 5);
            assertTrue(hovered.get().get());
            open.get().set(false);
            runtime.render(new TransformCanvas(), 5, 5);
        }
    }

    private static final class TransformCanvas implements PaintCanvas {
        @Override public boolean supportsTransforms() { return true; }
        @Override public void fillRect(int left, int top, int right, int bottom, int argb) { }
        @Override public void drawText(String text, int x, int y, int argb, boolean shadow) { }
        @Override public void pushClip(int left, int top, int right, int bottom) { }
        @Override public void popClip() { }
    }
}
