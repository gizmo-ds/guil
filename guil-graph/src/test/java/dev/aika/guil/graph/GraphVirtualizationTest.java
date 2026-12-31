package dev.aika.guil.graph;

import dev.aika.guil.Size;
import dev.aika.guil.graph.NodeType.Parameter;
import dev.aika.guil.ui.GcssStyleSheet;
import dev.aika.guil.ui.Element;
import dev.aika.guil.ui.InfiniteCanvas;
import dev.aika.guil.ui.KeyModifiers;
import dev.aika.guil.ui.NumberField;
import dev.aika.guil.ui.State;
import dev.aika.guil.ui.Ui;
import dev.aika.guil.ui.UiKey;
import dev.aika.guil.ui.UiNode;
import dev.aika.guil.ui.UiRuntime;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static dev.aika.guil.graph.GraphEditorTest.*;
import static org.junit.jupiter.api.Assertions.*;

class GraphVirtualizationTest {
    private static final int FAR = 10_000;
    private final Graph graph = new Graph();
    private final NodeType.PortType number = new NodeType.PortType("number", 0xFF44CCFF);
    private final NodeType type = NodeType.builder("test").input("in", number).output("out", number).build();
    private final Element editor = GraphEditor.builder(graph).virtualize(240, 120).build();
    private final Canvas canvas = new Canvas();

    private UiRuntime open(Element view) {
        var ui = new UiRuntime(view, () -> t -> new Size(6 * t.length(), 10), 37, 29, 720, 320);
        ui.render(canvas);
        return ui;
    }

    private static void pan(UiRuntime ui, int dx, int dy) {
        assertTrue(ui.mouseDown(300, 250, 0));
        assertTrue(ui.mouseDrag(300 + dx, 250 + dy, 0, dx, dy));
        ui.mouseUp(300 + dx, 250 + dy, 0);
    }

    private static UiNode cardAt(UiRuntime ui, int x, int y) {
        var viewport = ui.root().bounds();
        return world(ui).children().stream().filter(card ->
            card.visibleBounds().contains(viewport.left() + x, viewport.top() + y)).findFirst().orElse(null);
    }

    private static void drag(UiRuntime ui, UiNode from, UiNode to) {
        double sx = from.hostX(x(from)), sy = from.hostY(y(from));
        double tx = to.hostX(x(to)), ty = to.hostY(y(to));
        assertTrue(ui.mouseDown(sx, sy, 0));
        assertTrue(ui.mouseDrag(tx, ty, 0, tx - sx, ty - sy));
        assertTrue(ui.mouseUp(tx, ty, 0));
    }

    @Test
    void sparseGridKeepsOverlappingCardsAndHitsNewSocketsBeforeTheNextPaint() {
        for (int row = 0; row < 100; row++) {
            for (int col = 0; col < 100; col++) graph.add(type, 20 + col * 500, 30 + row * 500);
        }
        try (var ui = open(editor)) {
            assertTrue(world(ui).children().size() < 100, "Even a full row or column should not be mounted");
            var first = socket(world(ui).children().get(0), true);
            var next = socket(world(ui).children().get(1), true);
            int sx = x(first), sy = y(first);
            pan(ui, -500, 0);
            assertSame(next, ui.hitTest(sx, sy));

            pan(ui, -48_500, -49_000);
            var remote = ui.hitTest(sx, sy);
            assertTrue(world(ui).children().stream().anyMatch(card -> socket(card, true) == remote));
            assertEquals(sx + 49_000, x(remote));
            assertEquals(sy + 49_000, y(remote));
            assertTrue(world(ui).children().size() < 100);
        }
    }

    @Test
    void independentWindowsFollowAddsConnectionsRemovalsAndMovesFromOutsideTheWindow() {
        long source = graph.add(type, 20, 30);
        try (var first = open(editor); var second = open(editor)) {
            var output = socket(world(first).children().get(0), false);
            pan(second, -FAR, 0);
            long target = graph.add(type, FAR + 20, 30);
            second.layout();
            var input = socket(world(second).children().get(0), true);
            graph.connect(graph.node(source).port("out"), graph.node(target).port("in"));
            first.layout();
            second.layout();
            assertEquals("true", output.attribute("connected"));
            assertEquals("true", input.attribute("connected"));

            graph.remove(source);
            first.layout();
            second.layout();
            assertTrue(world(first).children().isEmpty());
            assertNull(input.attribute("connected"));
            graph.move(target, 20, 30);
            var hit = first.hitTest(x(input) - FAR, y(input));
            assertSame(socket(world(first).children().get(0), true), hit);
            second.layout();
            assertTrue(world(second).children().isEmpty());
        }
    }

    @Test
    void connectingOrMovingTwoOffscreenEndpointsPaintsTheSameCrossingAsARetainedView() {
        long left = graph.add(type, -FAR, 30), right = graph.add(type, FAR, 30);
        try (var ui = open(editor); var retained = open(GraphEditor.create(graph))) {
            var sheet = GcssStyleSheet.parse("graph-header { min-height: 46px; } graph-port { height: 20px; }");
            ui.root().styleSheet(sheet);
            retained.root().styleSheet(sheet);
            assertTrue(world(ui).children().isEmpty());
            graph.connect(graph.node(left).port("out"), graph.node(right).port("in"));
            assertSameCrossing(retained, ui);

            pan(ui, 0, -FAR);
            pan(retained, 0, -FAR);
            canvas.lines.clear();
            ui.render(canvas);
            assertTrue(canvas.lines.isEmpty());
            assertTrue(world(ui).children().isEmpty());
            graph.move(right, FAR, 2 * FAR + 30);
            assertSameCrossing(retained, ui);
        }
    }

    @Test
    void minimumZoomKeepsOnePixelWireJustBeyondTheCachedWindow() {
        long left = graph.add(type, 100_000, -64_200), right = graph.add(type, 600_000, -64_200);
        graph.connect(graph.node(left).port("out"), graph.node(right).port("in"));
        try (var ui = open(editor); var retained = open(GraphEditor.create(graph))) {
            for (var view : List.of(ui, retained)) {
                var viewport = (InfiniteCanvas) view.root().children().get(0);
                viewport.camera(0, 0, 0.001);
                view.render(canvas);
                // Pan to the overscan boundary without requesting a new window.
                viewport.panBy(0, 64);
            }
            assertSameCrossing(retained, ui);
        }
    }

    @Test
    void zoomingOutWithinCachedWindowExpandsTheWireBrush() {
        long left = graph.add(type, -5_000, -16_450), right = graph.add(type, 12_000, -16_450);
        graph.connect(graph.node(left).port("out"), graph.node(right).port("in"));
        try (var ui = new UiRuntime(editor, () -> t -> new Size(6 * t.length(), 10), 0, 0, 32, 32)) {
            ui.render(canvas);
            var viewport = (InfiniteCanvas) ui.root().children().get(0);
            viewport.camera(0, 0, 0.004);
            ui.render(canvas);
            // The 32px view still fits inside [-16000, 24000], but one pixel now spans 1000 units, not 250.
            viewport.camera(12, 16, 0.001);
            canvas.lines.clear();
            ui.render(canvas);
            assertEquals(1, canvas.lines.size());
        }
    }

    private void assertSameCrossing(UiRuntime retained, UiRuntime ui) {
        canvas.lines.clear();
        retained.render(canvas);
        assertEquals(1, canvas.lines.size());
        ui.render(canvas);
        assertEquals(2, canvas.lines.size());
        assertArrayEquals(canvas.lines.get(0), canvas.lines.get(1));
    }

    @Test
    void backtrackingReusesTheLastPageWithoutAccumulatingEarlierPages() {
        for (int i = 0; i < 20; i++) graph.add(type, i * FAR + 20, 30);
        try (var ui = open(editor)) {
            pan(ui, -FAR, 0);
            ui.layout();
            var second = socket(world(ui).children().get(0), true);
            int sx = x(second) - FAR, sy = y(second);
            pan(ui, FAR, 0);
            ui.layout();
            pan(ui, -FAR, 0);
            assertSame(second, ui.hitTest(sx, sy));
            for (int i = 2; i < 20; i++) {
                pan(ui, -FAR, 0);
                ui.layout();
                assertEquals(1, world(ui).children().size());
                assertSame(socket(world(ui).children().get(0), true), ui.hitTest(sx, sy));
            }
        }
    }

    @Test
    void globalButtonTransitionAllowsCardReuseAcrossDifferentNodes() {
        graph.add(type, 20, 30);
        graph.add(type, FAR + 20, 30);
        try (var ui = open(editor)) {
            ui.styleSheet(GcssStyleSheet.parse("button { transition: opacity 100ms linear; }"));
            ui.layout();
            var home = cardAt(ui, 20, 30);
            int left = home.bounds().left();
            pan(ui, -FAR, 0);
            ui.layout();
            assertSame(home, cardAt(ui, 20, 30));
            assertEquals(left + FAR, home.bounds().left());
        }
    }

    @Test
    void jumpingBetweenGroupsRetargetsBothEndsOfWireGesturesAndExternalEdits() {
        long a = graph.add(type, 20, 30), b = graph.add(type, 340, 30), c = graph.add(type, 20, 180);
        // Every old socket is connected, regardless of which card takes its place.
        graph.connect(graph.node(a).port("out"), graph.node(b).port("in"));
        graph.connect(graph.node(b).port("out"), graph.node(c).port("in"));
        graph.connect(graph.node(c).port("out"), graph.node(a).port("in"));
        var homeEdges = graph.snapshot().edges();
        long source = graph.add(type, FAR + 20, 30), target = graph.add(type, FAR + 340, 30);
        long alternate = graph.add(type, FAR + 20, 180);
        var destination = graph.node(target).port("in");
        graph.connect(graph.node(source).port("out"), destination);
        var before = graph.snapshot();
        var connectedPorts = new HashSet<Graph.Endpoint>();
        var theme = GraphTheme.builder().portPainter((ctx, node, port, connected) -> {
            if (connected) connectedPorts.add(node.port(port.id()));
        }).build();
        try (var ui = open(GraphEditor.builder(graph).virtualize(240, 120).theme(theme).build())) {
            assertEquals("true", socket(cardAt(ui, 20, 180), false).attribute("connected"));
            connectedPorts.clear();
            pan(ui, -FAR, 0);
            ui.render(canvas);
            assertEquals(Set.of(graph.node(source).port("out"), destination), connectedPorts);
            var output = socket(cardAt(ui, 20, 30), false);
            var input = socket(cardAt(ui, 340, 30), true);
            var other = socket(cardAt(ui, 20, 180), false);
            assertEquals("true", output.attribute("connected"));
            assertEquals("true", input.attribute("connected"));
            assertNull(other.attribute("connected"));

            drag(ui, input, other);
            assertTrue(graph.snapshot().edges().contains(new Graph.Edge(graph.node(alternate).port("out"), destination)));
            assertNull(output.attribute("connected"));
            assertEquals("true", other.attribute("connected"));
            double tx = input.hostX(x(input)), ty = input.hostY(y(input));
            assertTrue(ui.mouseDown(tx, ty, 1));
            ui.mouseUp(tx, ty, 1);
            assertEquals(homeEdges, graph.snapshot().edges());
            assertNull(input.attribute("connected"));
            drag(ui, output, input);
            assertEquals(before, graph.snapshot());

            graph.move(target, FAR + 340, 180);
            ui.layout();
            assertEquals("true", socket(cardAt(ui, 340, 180), true).attribute("connected"));
            graph.remove(target);
            ui.layout();
            assertNull(cardAt(ui, 340, 180));
            assertNull(output.attribute("connected"));
            assertEquals(homeEdges, graph.snapshot().edges());
        }
    }

    @Test
    void jumpingToAnIdenticalCardLeavesTheFoldWithItsOriginalNode() {
        var compact = NodeType.builder("compact").collapseMode(NodeType.CollapseMode.TITLE_ONLY).input("in", number).build();
        graph.add(compact, 20, 30);
        graph.add(compact, FAR + 20, 30);
        try (var ui = open(editor)) {
            var home = cardAt(ui, 20, 30);
            click(ui, home.children().get(0).children().get(1));
            ui.clearFocus();
            pan(ui, -FAR, 0);
            ui.layout();
            var away = cardAt(ui, 20, 30);
            assertNull(away.attribute("collapsed"));
            assertFalse(socket(away, true).visibleBounds().isEmpty());
            pan(ui, FAR, 0);
            ui.layout();
            var returned = cardAt(ui, 20, 30);
            assertEquals("true", returned.attribute("collapsed"));
            assertTrue(socket(returned, true).visibleBounds().isEmpty());
        }
    }

    @Test
    void closingMenuReleasesOffscreenCardWithoutAnotherCameraChange() {
        graph.add(type, 20, 30);
        graph.add(type, FAR + 20, 30);
        var menus = new ArrayList<GraphEditor.Context>();
        var view = GraphEditor.builder(graph).virtualize(240, 120).onNodeContextMenu(context -> {
            menus.add(context);
            context.showMenu(scope -> Ui.button("Close"));
        }).build();
        try (var ui = open(view)) {
            var home = cardAt(ui, 20, 30);
            assertTrue(ui.mouseDown(80, 67, 1));
            ui.mouseUp(80, 67, 1);
            menus.get(0).panBy(-FAR, 0);
            ui.layout();
            var away = cardAt(ui, 20, 30);
            assertNotNull(away);
            assertNotSame(home, away);
            assertTrue(world(ui).children().contains(home));
            assertTrue(ui.keyDown(UiKey.ESCAPE, 0));
            ui.layout();
            assertEquals(List.of(away), world(ui).children());
        }
    }

    @Test
    void closingMenuAfterExternalMoveEvictsTheSameEntry() {
        long node = graph.add(type, 20, 30);
        var menus = new ArrayList<GraphEditor.Context>();
        var view = GraphEditor.builder(graph).virtualize(240, 120).onNodeContextMenu(context -> {
            menus.add(context);
            context.showMenu(scope -> Ui.button("Close"));
        }).build();
        try (var ui = open(view)) {
            var home = cardAt(ui, 20, 30);
            assertTrue(ui.mouseDown(80, 67, 1));
            ui.mouseUp(80, 67, 1);
            graph.move(node, FAR, FAR);
            ui.layout();
            assertEquals(List.of(home), world(ui).children());
            menus.get(0).closeMenu();
            ui.layout();
            assertTrue(world(ui).children().isEmpty());
        }
    }

    @Test
    void nodeMenuSurvivesAnExternalMoveButClosesOnRemoval() {
        long node = graph.add(type, 20, 30);
        var closed = new ArrayList<Long>();
        var view = GraphEditor.builder(graph).virtualize(240, 120).onNodeContextMenu(context ->
            context.showMenu(scope -> Ui.button("Remove")).onClose(() -> closed.add(context.node().id()))).build();
        try (var ui = open(view)) {
            assertTrue(ui.mouseDown(80, 67, 1));
            ui.mouseUp(80, 67, 1);
            graph.move(node, FAR, FAR);
            ui.layout();
            assertTrue(closed.isEmpty());
            graph.remove(node);
            assertEquals(List.of(node), closed);
            assertTrue(world(ui).children().isEmpty());
        }
    }

    @Test
    void foldedCardReturnsOnTopOnlyInTheViewThatRaisedIt() {
        var compact = NodeType.builder("compact").collapseMode(NodeType.CollapseMode.TITLE_ONLY).input("in", number).build();
        graph.add(compact, 20, 30);
        graph.add(type, 150, 30);
        try (var ui = open(editor); var other = open(editor)) {
            var card = world(ui).children().get(0);
            var header = card.children().get(0).children();
            click(ui, header.get(0));
            click(ui, header.get(1));
            ui.clearFocus();
            pan(ui, -FAR, 0);
            ui.layout();
            assertTrue(world(ui).children().isEmpty());
            pan(ui, FAR, 0);
            ui.layout();
            var top = world(ui).children().get(1);
            assertEquals("true", top.attribute("collapsed"));
            assertTrue(socket(top, true).visibleBounds().isEmpty());
            var original = world(other).children().get(0);
            assertEquals(original.bounds().left(), top.bounds().left());
            assertFalse(socket(original, true).visibleBounds().isEmpty());
        }
    }

    @Test
    void unfocusedNumberDraftAndCustomPortEditorStayLiveUntilRemoval() {
        var fields = new ArrayList<NumberField>();
        var disposed = new ArrayList<NumberField>();
        var amount = new Parameter<>("amount", 0.0, state -> scope -> {
            var field = Ui.numberField(0, 10, state);
            fields.add(field);
            scope.onDispose(() -> disposed.add(field));
            return field;
        });
        var values = new ArrayList<State<String>>();
        var name = new Parameter<>("name", "base", state -> scope -> {
            values.add(state);
            return Ui.column(Ui.textField(state));
        });
        long id = graph.add(NodeType.builder("value").parameter(amount).build(), 20, 30);
        long peer = graph.add(NodeType.builder("local").input("in", "In", number, name).build(), FAR + 20, 30);
        try (var ui = open(editor)) {
            var field = fields.get(0);
            assertTrue(ui.focus(field.children().get(0)));
            assertTrue(ui.keyDown(UiKey.A, KeyModifiers.CONTROL));
            "1e".codePoints().forEach(ui::charTyped);
            assertEquals(1.0, graph.node(id).value(amount));
            ui.clearFocus();
            graph.set(peer, name, "external");
            assertEquals("external", values.get(0).get());
            pan(ui, -FAR, 0);
            ui.layout();
            assertTrue(disposed.isEmpty());
            pan(ui, FAR, 0);
            ui.layout();
            assertEquals(List.of(field), fields);
            assertEquals("1e", field.text());
            assertEquals(1, values.size());
            graph.remove(id);
            ui.layout();
            assertEquals(List.of(field), disposed);
        }
    }

    @Test
    void failedRequiredEditorRetainsTheWindowAndRetriesOnTheNextReplacement() {
        long id = graph.add(type, 20, 30);
        int[] attempts = {0};
        var amount = new Parameter<>("amount", 0.0, value -> scope -> {
            if (attempts[0]++ == 0) throw new IllegalStateException("editor");
            return Ui.slider(0, 10, value);
        });
        var remote = NodeType.builder("remote").parameter(amount).build();
        try (var ui = open(editor)) {
            var card = world(ui).children().get(0);
            assertThrows(IllegalStateException.class, () -> graph.add(remote, FAR, FAR));
            assertEquals(List.of(card), world(ui).children());
            graph.move(id, 42, 30);
            ui.layout();
            assertEquals(2, world(ui).children().size());
            assertSame(card, world(ui).children().get(0));
            assertEquals(37 + 42, card.bounds().left());
        }
    }

    @Test
    void cardPositionsIncludeOffscreenCardsOnlyWhileTheRuleIsActive() {
        graph.add(type, FAR, 30);
        graph.add(type, 20, 30);
        try (var ui = open(editor)) {
            var visible = cardAt(ui, 20, 30);
            int width = visible.bounds().width();
            ui.root().styleSheet(GcssStyleSheet.parse("graph-world > graph-node:nth-child(2) { width: 234px; }"));
            ui.layout();
            assertEquals(2, world(ui).children().size());
            assertEquals(234, visible.bounds().width());

            ui.root().styleSheet(null);
            ui.layout();
            assertEquals(List.of(visible), world(ui).children());
            assertEquals(width, visible.bounds().width());
        }
    }

    @Test
    void globalAndScopedStylesKeepTheWindowBoundedAndAllowCardReuse() {
        graph.add(type, FAR + 20, 30);
        graph.add(type, 20, 30);
        try (var ui = open(editor)) {
            var card = cardAt(ui, 20, 30);
            var header = card.children().get(0);
            int left = card.bounds().left(), width = card.bounds().width(), height = header.bounds().height();
            ui.styleSheet(GcssStyleSheet.combine(
                GcssStyleSheet.parse("graph-header { min-height: 46px; }"),
                GcssStyleSheet.parse(":is(graph-node:not([collapsed])) graph-header { min-height: 64px; }")));
            ui.layout();
            assertEquals(List.of(card), world(ui).children());
            assertEquals(64, header.bounds().height());

            ui.root().styleSheet(GcssStyleSheet.parse(":root graph-world > graph-node { width: 234px; }"));
            ui.layout();
            assertEquals(List.of(card), world(ui).children());
            assertEquals(234, card.bounds().width());
            pan(ui, -FAR, 0);
            ui.layout();
            assertEquals(List.of(card), world(ui).children());
            assertEquals(left + FAR, card.bounds().left());
            assertEquals(234, card.bounds().width());
            assertEquals(64, header.bounds().height());

            ui.root().styleSheet(null);
            ui.styleSheet(null);
            ui.layout();
            assertEquals(List.of(card), world(ui).children());
            assertEquals(width, card.bounds().width());
            assertEquals(height, header.bounds().height());
        }
    }
}
