package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

class DragLifecycleTest {
    private static final UiHost HOST = () -> text -> new Size(text.length(), 10);

    private static class Probe implements UiNode.DragHandler {
        int cancelled, ended;
        UiNode target;
        boolean escape;
        Runnable onCancel = () -> { };

        @Override public void drag(double x, double y, double dx, double dy) { }
        @Override public void end(double x, double y, UiNode target) {
            ended++;
            this.target = target;
        }
        @Override public void cancel() { cancelled++; onCancel.run(); }
        @Override public boolean cancelOnEscape() { return escape; }
    }

    private static UiNode source(Probe probe) {
        return Ui.row().style(s -> s.size(20, 20)).onDrag(0, probe);
    }

    private static void start(UiRuntime runtime) {
        assertTrue(runtime.mouseDown(2, 2, 0));
        assertTrue(runtime.mouseDrag(4, 4, 0, 2, 2));
    }

    /** Records every callback and runs {@code onStart} inside start(). */
    private static UiNode.DragHandler recorder(List<String> events, Runnable onStart) {
        return new UiNode.DragHandler() {
            @Override public void start(double x, double y) {
                events.add("start " + x + "," + y);
                onStart.run();
            }
            @Override public void drag(double x, double y, double dx, double dy) { events.add("drag " + x + "," + y); }
            @Override public void end(double x, double y, UiNode target) { events.add("end"); }
            @Override public void cancel() { events.add("cancel"); }
        };
    }

    @Test
    void startReportsTheLocalPressOncePerDragAndNeverForAClick() {
        List<String> events = new ArrayList<>();
        UiNode node = Ui.row().style(s -> s.size(20, 20)).onClick(0, () -> events.add("click"))
            .onDrag(0, recorder(events, () -> { })).transformOrigin(0, 0).visual(visual -> visual.scale(2));
        try (UiRuntime runtime = new UiRuntime(scope -> node, HOST, 80, 50)) {
            runtime.render(new PointerCallbacksTest.TransformCanvas());
            runtime.mouseDown(4, 4, 0);
            runtime.mouseUp(4, 4, 0);
            assertEquals(List.of("click"), events);
            events.clear();

            runtime.mouseDown(4, 4, 0);
            // The first delta is smaller than the real movement, so start must use the recorded press.
            runtime.mouseDrag(10, 12, 0, 1, 1);
            runtime.mouseDrag(14, 16, 0, 4, 4);
            runtime.mouseUp(14, 16, 0);
            assertEquals(List.of("start 2.0,2.0", "drag 5.0,6.0", "drag 7.0,8.0", "end"), events);
            events.clear();

            runtime.mouseDown(6, 6, 0);
            runtime.mouseDrag(8, 8, 0, 2, 2);
            assertEquals(List.of("start 3.0,3.0", "drag 4.0,4.0"), events);
        }
    }

    @Test
    void startThatLosesCaptureOrThrowsCancelsWithoutDragging() {
        List<String> events = new ArrayList<>();
        UiNode node = Ui.row().style(s -> s.size(20, 20));
        node.onDrag(0, recorder(events, () -> node.inputEnabled(false)));
        try (UiRuntime runtime = new UiRuntime(scope -> node, HOST, 80, 50)) {
            start(runtime);
            runtime.mouseUp(4, 4, 0);
            assertEquals(List.of("start 2.0,2.0", "cancel"), events);
            events.clear();

            node.inputEnabled(true);
            node.onDrag(0, recorder(events, () -> { throw new IllegalStateException("start"); }));
            runtime.mouseDown(2, 2, 0);
            assertThrows(IllegalStateException.class, () -> runtime.mouseDrag(4, 4, 0, 2, 2));
            runtime.mouseUp(4, 4, 0);
            assertEquals(List.of("start 2.0,2.0", "cancel"), events);
        }
    }

    @Test
    void releaseHitsPassiveChildThroughTooltipButStopsAtModalBackdrop() {
        Probe probe = new Probe();
        UiNode child = Ui.row().style(s -> s.size(20, 20));
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.row(source(probe), child), HOST, 80, 50)) {
            runtime.showTooltip(Ui.row().style(s -> s.size(20, 20)), 20, 0);
            start(runtime);
            runtime.mouseUp(25, 5, 0);
            assertSame(child, probe.target);
            runtime.showModal(source(probe), 0, 0);
            start(runtime);
            runtime.mouseUp(25, 5, 0);
            assertNull(probe.target);
            assertEquals(2, probe.ended);
            assertEquals(0, probe.cancelled);
        }
    }

    @Test
    void captureLossCancelsOnceEvenWhenCallbackClearsFocus() {
        for (Consumer<UiRuntime> interrupt : List.<Consumer<UiRuntime>>of(
            UiRuntime::clearFocus, UiRuntime::cancelPointerCapture, r -> r.resize(81, 50), r -> r.mouseDown(2, 2, 0),
            r -> r.mouseUp(Double.NaN, 2, 0), r -> r.mouseDrag(2, 2, 0, Double.NaN, 1),
            r -> r.showModal(Ui.row(), 0, 0))) {
            Probe probe = new Probe();
            try (UiRuntime runtime = new UiRuntime(scope -> source(probe), HOST, 80, 50)) {
                probe.onCancel = runtime::clearFocus;
                start(runtime);
                interrupt.accept(runtime);
                assertEquals(1, probe.cancelled);
                runtime.mouseUp(2, 2, 0);
            }
            assertEquals(1, probe.cancelled);
            assertEquals(0, probe.ended);
        }
    }

    @Test
    void escapeIsOptInAndHandlerChangesAndDisableEndCapture() {
        Probe probe = new Probe();
        UiNode node = source(probe);
        try (UiRuntime runtime = new UiRuntime(scope -> node, HOST, 80, 50)) {
            start(runtime);
            assertFalse(runtime.keyDown(UiKey.ESCAPE, 0));
            assertEquals(0, probe.cancelled);
            probe.escape = true;
            assertTrue(runtime.keyDown(UiKey.ESCAPE, 0));
            assertEquals(1, probe.cancelled);
            start(runtime);
            node.inputEnabled(false);
            assertEquals(2, probe.cancelled);
            node.inputEnabled(true);
            start(runtime);
            node.onDrag(0, null);
            assertEquals(3, probe.cancelled);
        }
    }

    @Test
    void throwingCancelCannotPreventDetachOrClose() {
        Probe probe = new Probe();
        probe.onCancel = () -> { throw new IllegalStateException("cancel"); };
        UiNode node = source(probe);
        UiNode parent = Ui.column(node);
        try (UiRuntime runtime = new UiRuntime(scope -> parent, HOST, 80, 50)) {
            start(runtime);
            assertThrows(IllegalStateException.class, () -> parent.remove(node));
            assertNull(node.runtime);
            parent.replaceChildren(node);
            start(runtime);
            assertThrows(IllegalStateException.class, runtime::close);
            assertNull(node.runtime);
            assertNull(parent.runtime);
        }
        assertEquals(2, probe.cancelled);
    }
}
