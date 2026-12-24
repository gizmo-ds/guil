package dev.aika.guil.graph;

import dev.aika.guil.Size;
import dev.aika.guil.graph.NodeType.Parameter;
import dev.aika.guil.graph.NodeType.PortType;
import dev.aika.guil.ui.CursorShape;
import dev.aika.guil.ui.InfiniteCanvas;
import dev.aika.guil.ui.PaintCanvas;
import dev.aika.guil.ui.State;
import dev.aika.guil.ui.Ui;
import dev.aika.guil.ui.UiNode;
import dev.aika.guil.ui.UiKey;
import dev.aika.guil.ui.UiRect;
import dev.aika.guil.ui.UiRuntime;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GraphEditorTest {
    final Graph graph = new Graph();
    final PortType number = new PortType("number", 0xFF00AAFF);
    final List<State<String>> values = new ArrayList<>();
    final List<UiNode> editors = new ArrayList<>();
    int disposed;
    final Parameter<String> local = new Parameter<>("name", "base", state -> scope -> {
        values.add(state);
        scope.onDispose(() -> disposed++);
        UiNode editor = Ui.textField(state).style(s -> s.height(20));
        editors.add(editor);
        return editor;
    });
    final NodeType type = NodeType.builder("test").input("in", "In", number, local).output("out", number).build();
    final long a = graph.add(type, 20, 30), b = graph.add(type, 340, 30);
    final Canvas canvas = new Canvas();

    UiRuntime open() {
        UiRuntime ui = new UiRuntime(GraphEditor.create(graph), () -> t -> new Size(t.length() * 6, 10), 37, 29, 720, 320);
        ui.render(canvas);
        return ui;
    }
    static UiNode world(UiRuntime ui) { return ui.root().children().get(0).children().get(1); }
    static UiNode socket(UiNode card, boolean input) {
        var rows = card.children().get(1).children();
        var row = rows.get(input ? 0 : rows.size() - 1).children();
        return row.get(input ? 0 : row.size() - 1);
    }
    static void click(UiRuntime ui, UiNode node) {
        UiRect r = node.bounds();
        double x = r.left() + r.width() / 2.0, y = r.top() + r.height() / 2.0;
        assertTrue(ui.mouseDown(x, y, 0));
        ui.mouseUp(x, y, 0);
        ui.layout();
    }

    @Test
    void absoluteLayersAreRelativeToTheEmbeddedViewport() {
        try (var ui = new UiRuntime(scope -> Ui.column(Ui.spacer(22), GraphEditor.create(graph).mount(scope)
                .style(s -> s.grow(1).flexBasis(0))).style(s -> s.fill().padding(10)),
                () -> t -> new Size(6 * t.length(), 10), 800, 300)) {
            ui.render(canvas);
            var viewport = ui.root().children().get(1).children().get(0);
            assertEquals(new UiRect(10, 32, 790, 290), viewport.bounds());
            for (var layer : viewport.children()) assertEquals(viewport.bounds(), layer.bounds());
            var card = viewport.children().get(1).children().get(0);
            assertEquals(30, card.bounds().left());
            assertEquals(62, card.bounds().top());
        }
    }

    @Test
    void retainedEditorsSyncAcrossMountsAndReleaseOnRemoval() {
        try (UiRuntime first = open(); UiRuntime second = open()) {
            assertEquals(new UiRect(37, 29, 757, 349), world(first).bounds());
            values.get(0).set("new");
            assertEquals("new", values.get(2).get());
            graph.set(a, local, "external");
            assertEquals("external", values.get(0).get());
            long id = graph.add(type, -20, 150);
            assertEquals(3, world(second).children().size());
            graph.remove(id);
            assertEquals(2, disposed);
            assertEquals(2, world(first).children().size());
        }
        assertEquals(6, disposed);
        graph.add(type, 0, 0);
        assertEquals(6, values.size());
    }

    @Test
    void snapshotObserversSeeEditorsInSubscriptionOrderAndRetainHistoricalValues() {
        List<Graph.Snapshot> history = new ArrayList<>();
        List<String> observed = new ArrayList<>();
        try (UiRuntime first = open()) {
            graph.onChange(snapshot -> {
                history.add(snapshot);
                observed.add(values.get(0).get());
                observed.add(values.get(2).get());
                assertThrows(IllegalStateException.class, () -> graph.move(b, 1, 1));
                throw new IllegalStateException("observer");
            });
            try (UiRuntime second = open()) {
                assertThrows(IllegalStateException.class, () -> graph.set(a, local, "changed"));
                assertEquals(List.of("changed", "base"), observed);
                assertEquals("changed", values.get(2).get());
                assertThrows(IllegalStateException.class, () -> graph.move(a, 60, 40));
                assertEquals(20, history.get(0).nodes().get(a).x());
                assertEquals(60, history.get(1).nodes().get(a).x());
                for (var ui : List.of(first, second)) {
                    ui.layout();
                    assertEquals(97, world(ui).children().get(0).bounds().left());
                }
            }
        }
    }

    @Test
    void nextMoveRecoversCardsMissingAfterAParameterEditorFailedToMount() {
        int[] attempts = {0};
        var parameter = new Parameter<>("p", "initial", state -> scope -> {
            if (attempts[0]++ == 0) throw new IllegalStateException("editor");
            return Ui.textField(state);
        });
        var extra = NodeType.builder("extra").parameter(parameter).build();
        try (var ui = open()) {
            assertThrows(IllegalStateException.class, () -> graph.add(extra, 100, 150));
            assertEquals(2, world(ui).children().size());
            graph.move(a, 25, 35);
            ui.layout();
            var cards = world(ui).children();
            assertEquals(3, cards.size());
            assertEquals(62, cards.get(0).bounds().left());
            assertEquals(137, cards.get(2).bounds().left());
        }
    }

    @Test
    void observerMayCloseAnEditorBeforeItsTurnWithoutInterruptingOtherViews() {
        UiRuntime[] closing = new UiRuntime[1];
        graph.onChange(snapshot -> closing[0].close());
        try (var first = open(); var second = open()) {
            closing[0] = first;
            graph.set(a, local, "current");
            assertEquals(2, disposed);
            assertEquals("current", values.get(2).get());
        }
        assertEquals(4, disposed);
    }

    @Test
    void focusAndLocalValueSurviveOnlyWhereAppropriate() {
        try (UiRuntime ui = open()) {
            UiNode card = world(ui).children().get(0);
            UiNode editor = editors.get(0);
            assertFalse(editor.visibleBounds().isEmpty());
            click(ui, editor);
            assertSame(editor, ui.focused());
            assertSame(card, world(ui).children().get(0));
            values.get(0).set("keep");
            graph.connect(graph.node(b).port("out"), graph.node(a).port("in"));
            ui.layout();
            assertNull(ui.focused());
            assertTrue(editor.visibleBounds().isEmpty());
            UiNode toggle = card.children().get(0).children().get(1);
            click(ui, toggle);
            graph.disconnect(graph.snapshot().edges().iterator().next());
            ui.layout();
            assertTrue(editor.visibleBounds().isEmpty());
            assertFalse(socket(card, true).visibleBounds().isEmpty());
            assertFalse(socket(card, false).visibleBounds().isEmpty());
            click(ui, toggle);
            assertFalse(editor.visibleBounds().isEmpty());
            assertEquals("keep", values.get(0).get());
            assertEquals(2, values.size());
        }
    }

    @Test
    void dynamicIconsReadEachCurrentNodeEvenWhenCollapsed() {
        var painted = new java.util.HashMap<Long, String>();
        var dynamic = NodeType.builder("dynamic").parameter(local)
            .collapseMode(NodeType.CollapseMode.TITLE_ONLY)
            .icon((node, ctx) -> painted.put(node.id(), node.value(local))).build();
        long first = graph.add(dynamic, 20, 150), second = graph.add(dynamic, 340, 150);
        try (var ui = open()) {
            assertEquals("base", painted.get(first));
            var card = world(ui).children().get(2);
            click(ui, card.children().get(0).children().get(1));
            painted.clear();
            graph.set(first, local, "new");
            ui.render(canvas);
            assertEquals("new", painted.get(first));
            assertEquals("base", painted.get(second));
            graph.remove(first);
            painted.clear();
            ui.render(canvas);
            assertEquals(java.util.Set.of(second), painted.keySet());
        }
    }

    @Test
    void titleOnlyCollapseHidesSocketsAndKeepsWiresAttachedWithoutChangingTheGraph() {
        assertEquals(NodeType.CollapseMode.PORTS, type.collapseMode());
        var compact = NodeType.builder("compact").collapseMode(NodeType.CollapseMode.TITLE_ONLY)
            .input("in", number).output("out", number).parameter(local).build();
        long left = graph.add(compact, 20, 150), right = graph.add(compact, 340, 170);
        graph.connect(graph.node(left).port("out"), graph.node(right).port("in"));
        graph.set(left, local, "preserved");
        var before = graph.snapshot();
        try (var ui = open()) {
            var source = world(ui).children().get(2);
            var target = world(ui).children().get(3);
            var output = socket(source, false);
            var input = socket(target, true);
            var toggle = source.children().get(0).children().get(1);
            int oldX = x(output), oldY = y(output);
            var expanded = canvas.lines.get(0);
            click(ui, toggle);
            assertEquals(source.children().get(0).bounds(), source.bounds());
            assertTrue(output.visibleBounds().isEmpty());
            assertTrue(socket(source, true).visibleBounds().isEmpty());
            assertTrue(editors.get(2).visibleBounds().isEmpty());
            assertNotSame(output, ui.hitTest(oldX, oldY));
            click(ui, target.children().get(0).children().get(1));
            canvas.lines.clear();
            ui.render(canvas);
            assertEquals(1, canvas.lines.size());
            double[] line = canvas.lines.get(0);
            assertEquals(source.bounds().right(), line[0]);
            assertEquals(source.bounds().top() + source.bounds().height() / 2.0, line[1]);
            assertEquals(target.bounds().left(), line[line.length - 2]);
            assertEquals(target.bounds().top() + target.bounds().height() / 2.0, line[line.length - 1]);
            click(ui, toggle);
            click(ui, target.children().get(0).children().get(1));
            canvas.lines.clear();
            ui.render(canvas);
            assertArrayEquals(expanded, canvas.lines.get(0));
            assertSame(output, ui.hitTest(oldX, oldY));
            assertSame(input, ui.hitTest(x(input), y(input)));
            assertEquals("preserved", values.get(2).get());
            assertEquals(before, graph.snapshot());
        }
    }

    @Test
    void headerDragCursorLeavesTheToggleIndependent() {
        try (var ui = open()) {
            var row = world(ui).children().get(0).children().get(0).children();
            var title = row.get(0).children().get(0);
            var toggle = row.get(1);
            assertEquals(CursorShape.GRAB, ui.cursorAt(x(title), y(title)));
            assertEquals(CursorShape.POINTER, ui.cursorAt(x(toggle), y(toggle)));

            start(ui, title);
            ui.layout();
            assertEquals(CursorShape.GRABBING, ui.cursorAt(x(title), y(title)));
            ui.mouseUp(x(title), y(title), 0);
            assertEquals(CursorShape.GRAB, ui.cursorAt(x(title), y(title)));
        }
    }

    @Test
    void zoomAnchorsAtPointerAndLocalDragScalesOnlyOnce() {
        try (UiRuntime ui = open()) {
            UiNode card = world(ui).children().get(0);
            assertEquals(57, card.bounds().left());
            assertTrue(ui.mouseDown(300, 250, 0));
            ui.mouseDrag(310, 270, 0, 10, 20);
            ui.mouseUp(310, 270, 0);
            assertTrue(ui.mouseScroll(80, 90, 0, Math.log(2) / Math.log(1.2)));
            ui.render(canvas);
            assertTrue(ui.mouseDown(80, 90, 0));
            assertSame(card, world(ui).children().get(1));
            assertTrue(ui.mouseDrag(100, 120, 0, 20, 30));
            ui.mouseUp(100, 120, 0);
            assertEquals(30, graph.node(a).x(), 1e-6);
            assertEquals(45, graph.node(a).y(), 1e-6);
            assertFalse(ui.mouseDown(36, 90, 0));
        }
    }

    @Test
    void customWheelZoomUpdatesHeaderHitsBeforeRenderInBothModes() {
        var settings = new InfiniteCanvas.WheelZoom(0.5, 2.5, 2);
        assertThrows(NullPointerException.class, () -> GraphEditor.builder(graph).wheelZoom(null));
        for (boolean virtual : new boolean[]{false, true}) {
            var presses = new ArrayList<GraphEditor.Context>();
            var builder = GraphEditor.builder(graph).onNodeContextMenu(presses::add);
            if (virtual) builder.virtualize(320, 240).wheelZoom(settings);
            else builder.wheelZoom(settings.min(), settings.max(), settings.factor());
            try (var ui = new UiRuntime(builder.build(), () -> t -> new Size(t.length() * 6, 10), 37, 29, 720, 320)) {
                ui.render(canvas);
                // Anchor at world (10, 10), then scroll over the header at world (40, 38).
                assertTrue(ui.mouseScroll(47, 39, 0, 1));
                assertHeaderPress(ui, presses, 107, 95, 40);
                assertTrue(ui.mouseScroll(107, 95, 0, 1));
                assertHeaderPress(ui, presses, 132, 95, 50);
                assertTrue(ui.mouseScroll(107, 95, 0, -4));
                assertHeaderPress(ui, presses, 112, 95, 50);
            }
        }
    }

    private void assertHeaderPress(UiRuntime ui, List<GraphEditor.Context> presses, int x, int y, int worldX) {
        assertTrue(ui.mouseDown(x, y, 1));
        ui.mouseUp(x, y, 1);
        var ctx = presses.remove(0);
        assertEquals(GraphEditor.Part.HEADER, ctx.part());
        assertEquals(graph.node(a), ctx.node());
        assertEquals(worldX, ctx.worldX(), 1e-6);
        assertEquals(38, ctx.worldY(), 1e-6);
    }

    static int x(UiNode node) { return node.bounds().left() + 8; }
    static int y(UiNode node) { return node.bounds().top() + 8; }

    static void start(UiRuntime ui, UiNode source) {
        assertTrue(ui.mouseDown(x(source), y(source), 0));
        assertTrue(ui.mouseDrag(x(source) + 30, y(source) + 10, 0, 30, 10));
    }

    @Test
    void previewIsTemporaryAndOnlyValidReleaseReplacesOneEdge() {
        long c = graph.add(type, 20, 180);
        try (UiRuntime ui = open()) {
            UiNode first = world(ui).children().get(0), second = world(ui).children().get(1);
            UiNode output = socket(first, false), input = socket(second, true);
            UiNode other = socket(world(ui).children().get(2), false);
            click(ui, second.children().get(0).children().get(1));
            start(ui, output);
            assertSame(first, world(ui).children().get(2));
            assertTrue(graph.snapshot().edges().isEmpty());
            ui.render(canvas);
            assertEquals(1, canvas.lines.size());
            assertTrue(ui.mouseUp(x(input), y(input), 0));
            var before = graph.snapshot();
            assertEquals(1, before.edges().size());
            var events = new ArrayList<Graph.Snapshot>();
            graph.onChange(events::add);
            start(ui, input);
            ui.mouseUp(0, 0, 0);
            start(ui, input);
            ui.mouseUp(x(socket(first, true)), y(socket(first, true)), 0);
            start(ui, input);
            assertTrue(ui.keyDown(UiKey.ESCAPE, 0));
            ui.mouseUp(x(other), y(other), 0);
            canvas.lines.clear();
            ui.render(canvas);
            assertEquals(1, canvas.lines.size());
            assertEquals(before, graph.snapshot());
            assertTrue(events.isEmpty());
            start(ui, input);
            ui.mouseUp(x(other), y(other), 0);
            assertEquals(1, events.size());
            assertEquals(c, events.get(0).edges().iterator().next().output().node());
            ui.mouseDown(x(input), y(input), 1);
            ui.mouseUp(x(input), y(input), 1);
            assertTrue(graph.snapshot().edges().isEmpty());
            start(ui, input);
            graph.remove(b);
            canvas.lines.clear();
            ui.render(canvas);
            assertTrue(canvas.lines.isEmpty());
        }
    }

    @Test
    void shiftedViewportPaintAndReleaseUseTheSameTransformAtMultipleScales() {
        for (double scale : new double[]{0.5, 1, 1.75, 2}) {
            graph.move(b, 290, 95);
            try (UiRuntime ui = open()) {
                UiNode output = socket(world(ui).children().get(0), false);
                UiNode input = socket(world(ui).children().get(1), true);
                ui.mouseDown(300, 250, 0);
                ui.mouseDrag(310, 270, 0, 10, 20);
                ui.mouseUp(310, 270, 0);
                ui.mouseScroll(200, 150, 0, Math.log(scale) / Math.log(1.2));
                ui.render(canvas);
                double sx = 200 + (x(output) + 10 - 200) * scale, sy = 150 + (y(output) + 20 - 150) * scale;
                double tx = 200 + (x(input) + 10 - 200) * scale, ty = 150 + (y(input) + 20 - 150) * scale;
                assertSame(output, ui.hitTest(sx, sy));
                assertTrue(ui.mouseDown(sx, sy, 0));
                assertTrue(ui.mouseDrag(tx, ty, 0, tx - sx, ty - sy));
                assertTrue(ui.mouseUp(tx, ty, 0));
                assertEquals(1, graph.snapshot().edges().size());
                canvas.lines.clear();
                ui.render(canvas);
                double[] points = canvas.lines.get(0);
                assertEquals(sx, points[0], 1e-6);
                assertEquals(sy, points[1], 1e-6);
                assertEquals(tx, points[points.length - 2], 1e-6);
                assertEquals(150 + (y(input) + 20 - 150) * scale, points[points.length - 1], 1e-6);
                graph.disconnect(graph.snapshot().edges().iterator().next());
            }
        }
    }

    @Test
    void panningBeyondWorldBoundsKeepsPortsAndNestedSlidersInteractive() {
        var amount = new Parameter<>("amount", 0.0, state -> scope -> {
            UiNode slider = Ui.slider(0, 100, state);
            editors.add(slider);
            return slider;
        });
        long id = graph.add(NodeType.builder("remote").parameter(amount).output("out", number).build(), 1040, 50);
        try (UiRuntime ui = open()) {
            assertTrue(ui.mouseDown(300, 250, 0));
            assertTrue(ui.mouseDrag(-700, 250, 0, -1000, 0));
            ui.mouseUp(-700, 250, 0);
            ui.render(canvas);
            assertTrue(world(ui).visibleBounds().isEmpty());
            var output = socket(world(ui).children().get(2), false);
            assertSame(output, ui.hitTest(x(output) - 1000, y(output)));
            var slider = editors.get(2);
            int left = slider.bounds().left() - 1000, y = y(slider);
            assertTrue(ui.mouseDown(left + 4, y, 0));
            assertTrue(ui.mouseDrag(left + 120, y, 0, 116, 0));
            ui.mouseUp(left + 120, y, 0);
            ui.render(canvas);
            assertSame(slider, ui.focused());
            assertEquals(100.0, graph.node(id).value(amount));
            assertEquals(1040, graph.node(id).x());
            assertSame(output, ui.hitTest(x(output) - 1000, y(output)));
        }
    }

    @Test
    void offscreenSocketGeometryIsClippedWithoutLosingCrossingEdges() {
        graph.move(a, 0, -100000);
        graph.move(b, 300, 100000);
        graph.connect(graph.node(a).port("out"), graph.node(b).port("in"));
        try (UiRuntime ui = open()) {
            assertTrue(socket(world(ui).children().get(0), false).visibleBounds().isEmpty());
            assertEquals(1, canvas.lines.size());
            double[] line = canvas.lines.get(0);
            assertEquals(27, line[1]);
            assertEquals(351, line[line.length - 1]);
        }
    }

    @Test
    void staleRewireAndAnOverlayCannotStealANewerConnection() {
        long c = graph.add(type, 20, 180);
        graph.connect(graph.node(a).port("out"), graph.node(b).port("in"));
        try (UiRuntime ui = open()) {
            UiNode input = socket(world(ui).children().get(1), true);
            UiNode next = socket(world(ui).children().get(2), false);
            start(ui, input);
            var layer = ui.showOverlay(Ui.column().style(s -> s.size(16, 16)), x(next) - 37 - 8, y(next) - 29 - 8);
            ui.mouseUp(x(next), y(next), 0);
            Graph.Edge edge = graph.snapshot().edges().iterator().next();
            assertEquals(a, edge.output().node());
            layer.close();
            start(ui, input);
            graph.disconnect(edge);
            ui.mouseUp(x(next), y(next), 0);
            assertTrue(graph.snapshot().edges().isEmpty());
            assertTrue(graph.connect(graph.node(c).port("out"), graph.node(b).port("in")));
        }
    }

    @Test
    void batchPreservesBothLocalEditsAndFailedObserversDoNotBlockOtherViews() {
        Parameter<String> another = new Parameter<>("second", "", state -> scope -> {
            values.add(state);
            return Ui.textField(state);
        });
        long id = graph.add(NodeType.builder("pair").parameter(local).parameter(another).build(), 50, 150);
        Runnable stop = graph.onChange(s -> { throw new IllegalStateException("subscriber"); });
        try (UiRuntime ui = open()) {
            assertThrows(IllegalStateException.class, () -> graph.set(id, local, "changed"));
            assertEquals("changed", values.get(2).get());
            stop.run();
            ui.batch(() -> {
                values.get(2).set("one");
                values.get(3).set("two");
            });
            assertEquals("one", graph.node(id).value(local));
            assertEquals("two", graph.node(id).value(another));
        }
    }

    @Test
    void removingDraggedNodeClearsPreviewWithoutThrowing() {
        try (UiRuntime ui = open()) {
            UiNode output = socket(world(ui).children().get(0), false);
            start(ui, output);
            graph.remove(a);
            canvas.lines.clear();
            ui.render(canvas);
            assertTrue(canvas.lines.isEmpty());
        }
    }

    static class Canvas implements PaintCanvas {
        final List<double[]> lines = new ArrayList<>();
        @Override public void strokePolyline(double[] xy, int count, double width, int argb) {
            lines.add(java.util.Arrays.copyOf(xy, 2 * count));
        }
        @Override public boolean supportsTransforms() { return true; }
        @Override public void fillRect(int l, int t, int r, int b, int color) { }
        @Override public void drawText(String text, int x, int y, int color, boolean shadow) { }
        @Override public void pushClip(int l, int t, int r, int b) { }
        @Override public void popClip() { }
    }
}
