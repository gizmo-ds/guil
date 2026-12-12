package dev.aika.guil.graph;

import dev.aika.guil.Size;
import dev.aika.guil.graph.NodeType.Parameter;
import dev.aika.guil.graph.NodeType.PortType;
import dev.aika.guil.ui.PaintCanvas;
import dev.aika.guil.ui.State;
import dev.aika.guil.ui.Ui;
import dev.aika.guil.ui.UiNode;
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

    static int x(UiNode node) { return node.bounds().left() + 8; }
    static int y(UiNode node) { return node.bounds().top() + 8; }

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

    static class Canvas implements PaintCanvas {
        @Override public boolean supportsTransforms() { return true; }
        @Override public void fillRect(int l, int t, int r, int b, int color) { }
        @Override public void drawText(String text, int x, int y, int color) { }
        @Override public void pushClip(int l, int t, int r, int b) { }
        @Override public void popClip() { }
    }
}
