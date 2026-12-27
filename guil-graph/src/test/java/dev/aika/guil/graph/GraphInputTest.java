package dev.aika.guil.graph;

import dev.aika.guil.Size;
import dev.aika.guil.graph.GraphEditor.Context;
import dev.aika.guil.graph.GraphEditor.Part;
import dev.aika.guil.ui.Element;
import dev.aika.guil.ui.KeyModifiers;
import dev.aika.guil.ui.TextMeasurer;
import dev.aika.guil.ui.Ui;
import dev.aika.guil.ui.UiHost;
import dev.aika.guil.ui.UiKey;
import dev.aika.guil.ui.UiKeyEvent;
import dev.aika.guil.ui.UiNode;
import dev.aika.guil.ui.UiOverlay;
import dev.aika.guil.ui.UiRect;
import dev.aika.guil.ui.UiRuntime;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static dev.aika.guil.graph.GraphEditorTest.*;
import static org.junit.jupiter.api.Assertions.*;

class GraphInputTest {
    final Graph graph = new Graph();
    final NodeType.PortType number = new NodeType.PortType("number", 0xFF44CCFF);
    final NodeType type = NodeType.builder("test").input("in", number).output("out", number).build();
    final long a = graph.add(type, 20, 30), b = graph.add(type, 340, 30);
    final Canvas canvas = new Canvas();
    final List<Context> presses = new ArrayList<>();
    UiOverlay menu;
    int disposed;

    private UiRuntime open(Element element) {
        var ui = new UiRuntime(element, () -> t -> new Size(6 * t.length(), 10), 37, 29, 720, 320);
        ui.render(canvas);
        return ui;
    }

    private void show(Context ctx) {
        presses.add(ctx);
        menu = ctx.showMenu(scope -> {
            scope.onDispose(() -> disposed++);
            return Ui.button("Add").style(s -> s.size(80, 24)).onClick(() -> {
                ctx.graph().add(type, ctx.worldX(), ctx.worldY());
                ctx.closeMenu();
            });
        });
    }

    @Test
    void staticIconLeavesHeaderDragAndContextMenuIntact() {
        var painted = new ArrayList<UiRect>();
        var withIcon = NodeType.builder("icon").icon(ctx -> painted.add(ctx.bounds())).build();
        long id = graph.add(withIcon, 20, 150);
        try (var ui = open(GraphEditor.builder(graph).onNodeContextMenu(this::show).build())) {
            var plain = world(ui).children().get(0).children().get(0).children().get(0);
            var header = world(ui).children().get(2).children().get(0).children().get(0);
            var icon = painted.get(0);
            assertEquals(16, icon.width());
            assertEquals(16, icon.height());
            assertEquals(plain.bounds().height(), header.bounds().height());
            assertEquals(plain.children().get(0).bounds().left(), icon.left());
            assertEquals(icon.right() + 4, header.children().get(1).bounds().left());
            int x = icon.left() + 8, y = icon.top() + 8;
            assertSame(header, ui.hitTest(x, y));
            assertTrue(ui.mouseDown(x, y, 0));
            ui.mouseDrag(x + 12, y + 5, 0, 12, 5);
            ui.mouseUp(x + 12, y + 5, 0);
            assertEquals(32, graph.node(id).x());
            assertEquals(155, graph.node(id).y());
            ui.render(canvas);
            assertTrue(ui.mouseDown(x + 12, y + 5, 1));
            assertEquals(Part.HEADER, presses.get(0).part());
            assertEquals(id, presses.get(0).node().id());
        }
    }

    @Test
    void canvasMenuUsesHostCoordinatesButAddsAtWorldPosition() {
        var builder = GraphEditor.builder(graph).onCanvasContextMenu(this::show);
        var editor = builder.build();
        builder.onCanvasContextMenu(ctx -> fail("builder leaked into a built editor"));
        try (var ui = open(editor)) {
            ui.mouseDown(300, 250, 0);
            ui.mouseDrag(310, 270, 0, 10, 20);
            ui.mouseUp(310, 270, 0);
            ui.mouseScroll(200, 150, 0, Math.log(2) / Math.log(1.2));
            ui.render(canvas);
            assertTrue(ui.mouseDown(510, 280, 1));
            assertEquals(1, presses.size()); // opens on press
            Context ctx = presses.get(0);
            assertEquals(Part.CANVAS, ctx.part());
            assertNull(ctx.node());
            assertNull(ctx.port());
            assertEquals(308, ctx.worldX(), 1e-6);
            assertEquals(166, ctx.worldY(), 1e-6);
            ui.mouseUp(510, 280, 1);
            ui.render(canvas);
            assertEquals(new UiRect(510, 280, 590, 304), menu.root().bounds());
            click(ui, menu.root());
            assertTrue(menu.isClosed());
            assertEquals(1, disposed);
            assertEquals(308, graph.node(3).x(), 1e-6);
            assertEquals(166, graph.node(3).y(), 1e-6);
        }
    }

    @Test
    void menuTargetsUseThePressedSurfaceAndNeverDisconnectOnRelease() {
        graph.connect(graph.node(a).port("out"), graph.node(b).port("in"));
        var editor = GraphEditor.builder(graph).onCanvasContextMenu(ctx -> fail("canvas"))
            .onNodeContextMenu(this::show).onPortContextMenu(this::show).build();
        try (var ui = open(editor)) {
            UiNode card = world(ui).children().get(1), input = socket(card, true);
            ui.mouseDown(x(input) + 35, y(input), 1);
            assertEquals(Part.NODE, presses.get(0).part());
            assertTrue(ui.keyDown(UiKey.ESCAPE, 0));
            UiNode header = card.children().get(0).children().get(0);
            ui.mouseDown(x(header), y(header), 1);
            assertEquals(Part.HEADER, presses.get(1).part());
            assertEquals(b, presses.get(1).node().id());
            ui.mouseDown(700, 300, 0);
            ui.mouseUp(700, 300, 0);
            ui.mouseDown(x(input), y(input), 1);
            Context ctx = presses.get(2);
            assertEquals(Part.PORT, ctx.part());
            assertEquals(graph.node(b).port("in"), ctx.port());
            assertEquals(x(input) - 37, ctx.worldX());
            ui.mouseUp(x(input), y(input), 1);
            assertEquals(1, graph.snapshot().edges().size());
            graph.remove(b);
            assertTrue(menu.isClosed());
            assertEquals(3, disposed);
        }
    }

    @Test
    void consumingPortEventsOverridesMenuClickAndDropOnlyForThatGesture() {
        var out = graph.node(a).port("out");
        var in = graph.node(b).port("in");
        graph.connect(out, in);
        var editor = GraphEditor.builder(graph).onPortContextMenu(ctx -> fail("input takes priority"))
            .onInput(new GraphInput() {
                @Override public boolean onMouseDown(Context ctx, int button) { return button == 1; }
                @Override public boolean onMouseUp(Context ctx, int button, boolean inside) {
                    return graph.snapshot().edges().isEmpty() && ctx.port().equals(out);
                }
            }).build();
        try (var ui = open(editor)) {
            var output = socket(world(ui).children().get(0), false);
            var input = socket(world(ui).children().get(1), true);
            ui.mouseDown(x(input), y(input), 1);
            ui.mouseUp(x(input), y(input), 1);
            assertTrue(graph.disconnect(new Graph.Edge(out, in)));
            ui.mouseDown(x(output), y(output), 0);
            ui.mouseDrag(x(input), y(input), 0, 1, 1);
            ui.mouseUp(x(input), y(input), 0);
            assertTrue(graph.snapshot().edges().isEmpty());
            ui.mouseDown(x(input), y(input), 0);
            ui.mouseDrag(x(output), y(output), 0, 1, 1);
            ui.mouseUp(x(output), y(output), 0);
            assertEquals(1, graph.snapshot().edges().size());
        }
    }

    @Test
    void popupClosesWithItsMountEvenWhenRuntimeSurvives() {
        var editor = GraphEditor.builder(graph).onCanvasContextMenu(this::show).build();
        try (var ui = open(scope -> Ui.column(editor.mount(scope)).style(s -> s.fill()))) {
            ui.mouseDown(500, 300, 1);
            ui.root().remove(ui.root().children().get(0));
            assertTrue(menu.isClosed());
            assertFalse(ui.capturesKeyboard());
            assertEquals(1, disposed);
        }
    }

    @Test
    void inputCanClaimMiddleDragDoubleClickScrollAndShortcutsWithoutStealingTextFocus() {
        List<UiNode> fields = new ArrayList<>();
        var name = new NodeType.Parameter<>("name", "value", state -> scope -> {
            var field = Ui.textField(state);
            fields.add(field);
            return field;
        });
        graph.add(NodeType.builder("text").parameter(name).build(), 350, 160);
        var actions = new ArrayList<String>();
        var editor = GraphEditor.builder(graph).onInput(new GraphInput() {
            @Override public boolean onMouseDown(Context ctx, int button) { return button == 2; }
            @Override public boolean onMouseDrag(Context ctx, int button, double dx, double dy) {
                if (button != 2) return false;
                ctx.panBy(dx, dy);
                return true;
            }
            @Override public boolean onDoubleClick(Context ctx) {
                actions.add("double " + ctx.part());
                return true;
            }
            @Override public boolean onKeyDown(Context ctx, UiKeyEvent event) {
                actions.add(event.key() + " " + ctx.node().id() + " " + event.modifiers());
                return true;
            }
            @Override public boolean onMouseScroll(Context ctx, double dx, double dy) {
                actions.add("wheel " + ctx.part());
                return true;
            }
        }).build();
        try (var ui = open(editor)) {
            var header = world(ui).children().get(0).children().get(0).children().get(0);
            assertTrue(ui.mouseDown(260, 280, 2));
            assertTrue(ui.mouseDrag(290, 290, 2, 30, 10));
            ui.mouseUp(290, 290, 2);
            ui.render(canvas);
            int x = x(header) + 30, y = y(header) + 10;
            assertEquals(header.bounds().left() + 30, header.visibleBounds().left());
            ui.mouseDown(x, y, 0);
            ui.mouseUp(x, y, 0);
            ui.mouseDown(x, y, 0);
            ui.mouseDrag(x + 10, y, 0, 10, 0);
            ui.mouseUp(x + 10, y, 0);
            assertEquals(20, graph.node(a).x());
            assertTrue(ui.keyDown(UiKey.C, KeyModifiers.CONTROL));
            assertTrue(ui.mouseScroll(x, y, 0, 1));
            ui.render(canvas);
            assertEquals(header.bounds().width(), header.visibleBounds().width());
            UiRect field = fields.get(0).visibleBounds();
            ui.mouseDown(field.left() + 5, field.top() + 5, 0);
            ui.mouseUp(field.left() + 5, field.top() + 5, 0);
            assertTrue(ui.capturesTextInput());
            ui.keyDown(UiKey.C, KeyModifiers.CONTROL);
            assertEquals(List.of("double HEADER", "C 1 2", "wheel HEADER"), actions);
        }
    }

    @Test
    void graphHooksCanUseHostCodesEvenForUnmappedKeys() {
        var events = new ArrayList<UiKeyEvent>();
        var editor = GraphEditor.builder(graph).onInput(new GraphInput() {
            @Override public boolean onKeyDown(Context ctx, UiKeyEvent event) {
                assertEquals(Part.PORT, ctx.part());
                events.add(event);
                return event.repeat();
            }
            @Override public boolean onKeyUp(Context ctx, UiKeyEvent event) {
                events.add(event);
                return false;
            }
        }).build();
        try (var ui = open(editor)) {
            assertTrue(ui.focus(socket(world(ui).children().get(1), true)));
            var press = new UiKeyEvent(UiKey.UNKNOWN, 900, 21, KeyModifiers.META, true);
            var release = new UiKeyEvent(UiKey.UNKNOWN, 900, 21, 0, false);
            assertTrue(ui.keyDown(press));
            assertFalse(ui.keyUp(release));
            assertEquals(List.of(press, release), events);
        }
    }

    @Test
    void keyUpUsesTheFocusedPortCenterAndForwardsConsumption() {
        var releases = new ArrayList<Context>();
        var editor = GraphEditor.builder(graph).onInput(new GraphInput() {
            @Override public boolean onKeyUp(Context ctx, UiKeyEvent event) {
                releases.add(ctx);
                assertEquals(KeyModifiers.CONTROL, event.modifiers());
                return event.key() == UiKey.C;
            }
        }).build();
        try (var ui = open(editor)) {
            UiNode input = socket(world(ui).children().get(1), true);
            assertTrue(ui.focus(input));
            assertTrue(ui.keyUp(UiKey.C, KeyModifiers.CONTROL));
            assertFalse(ui.keyUp(UiKey.A, KeyModifiers.CONTROL));
            ui.clearFocus();
            assertFalse(ui.keyUp(UiKey.C, KeyModifiers.CONTROL));
            assertEquals(2, releases.size());
            Context ctx = releases.get(0);
            assertEquals(Part.PORT, ctx.part());
            assertEquals(graph.node(b).port("in"), ctx.port());
            UiRect r = input.bounds();
            assertEquals(input.hostX(r.left() + r.width() / 2.0), ctx.hostX());
            assertEquals(input.hostY(r.top() + r.height() / 2.0), ctx.hostY());
        }
    }

    @Test
    void doubleClickUsesHostClock() {
        long[] clock = {1_000_000_000L};
        int[] doubleClicks = {0};
        UiHost host = new UiHost() {
            @Override public TextMeasurer textMeasurer() { return t -> new Size(6 * t.length(), 10); }
            @Override public long nanoTime() { return clock[0]; }
        };
        var editor = GraphEditor.builder(graph).onInput(new GraphInput() {
            @Override public boolean onDoubleClick(Context ctx) {
                doubleClicks[0]++;
                return true;
            }
        }).build();
        try (var ui = new UiRuntime(editor, host, 37, 29, 720, 320)) {
            ui.render(canvas);
            ui.mouseDown(500, 280, 0);
            ui.mouseUp(500, 280, 0);
            clock[0] += 350_000_001L;
            ui.mouseDown(500, 280, 0);
            ui.mouseUp(500, 280, 0);
            assertEquals(0, doubleClicks[0]);
            clock[0] += 350_000_000L;
            ui.mouseDown(500, 280, 0);
            ui.mouseUp(500, 280, 0);
            assertEquals(1, doubleClicks[0]);
        }
    }
}
