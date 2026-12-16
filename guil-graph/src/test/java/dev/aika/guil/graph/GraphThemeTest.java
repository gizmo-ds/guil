package dev.aika.guil.graph;

import dev.aika.guil.Size;
import dev.aika.guil.graph.NodeType.Parameter;
import dev.aika.guil.graph.NodeType.PortType;
import dev.aika.guil.ui.Element;
import dev.aika.guil.ui.HostText;
import dev.aika.guil.ui.PaintContext;
import dev.aika.guil.ui.RichText;
import dev.aika.guil.ui.TextHorizontalAlign;
import dev.aika.guil.ui.Ui;
import dev.aika.guil.ui.UiKey;
import dev.aika.guil.ui.UiRect;
import dev.aika.guil.ui.UiRuntime;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static dev.aika.guil.graph.GraphEditorTest.*;
import static org.junit.jupiter.api.Assertions.*;

class GraphThemeTest {
    private static final GraphMetrics METRICS = GraphMetrics.builder().nodeWidth(240).editorWidth(100)
        .borderWidth(3).headerHeight(30).socketSize(19).toggleWidth(28).iconSize(18).iconGap(6).build();
    private static final WireStyle ELBOW = WireStyle.builder().path(WirePath.ORTHOGONAL).outline(1, 42).build();
    private final Graph graph = new Graph();
    private final PortType type = new PortType("number", 73);
    private final Parameter<String> value = new Parameter<>("Name", "initial", state -> scope -> Ui.textField(state));
    private final NodeType source = NodeType.builder("Source").output("out", type).parameter(value)
        .icon(ctx -> { }).collapseMode(NodeType.CollapseMode.TITLE_ONLY).build();
    private final NodeType target = NodeType.builder("Target").input("in", type).build();
    private final long id = graph.add(source, 10, 12);
    private final Graph.Endpoint out = graph.node(id).port("out");
    private final Canvas canvas = new Canvas();

    private UiRuntime open(Element element) {
        return new UiRuntime(element, () -> text -> new Size(6 * text.length(), 10), 37, 29, 800, 420);
    }

    @Test
    void cardsRenderStyledAndNativeLabelsWithoutChangingPortIds() {
        var alignments = new ArrayList<TextHorizontalAlign>();
        HostText nativeLabel = new HostText() {
            public Size measure(float width, boolean wrap) { return new Size(32, 10); }
            public void paint(PaintContext ctx, UiRect bounds, boolean wrap, TextHorizontalAlign align) {
                assertTrue(wrap);
                alignments.add(align);
            }
        };
        int accent = 0xFF123456;
        var rich = RichText.builder().append("Styled", accent).build();
        var local = new Parameter<>("local", "Hidden", "", value.editor());
        var standalone = new Parameter<>("level", nativeLabel, "", value.editor());
        var first = NodeType.builder("first").title(rich).input("a", nativeLabel, type, local)
            .output("b", nativeLabel, type).parameter(standalone).build();
        var second = NodeType.builder("second").title(nativeLabel).input("c", rich, type)
            .output("d", rich, type).parameter(new Parameter<>("amount", rich, "", value.editor())).build();
        assertSame(nativeLabel, standalone.label());
        assertSame(rich, first.title());
        assertSame(nativeLabel, first.port("a").label());
        assertSame(nativeLabel, second.title());
        assertSame(rich, second.port("d").label());
        assertEquals(RichText.plain("Source"), source.title());
        assertEquals(RichText.plain("out"), source.port("out").label());
        Graph cards = new Graph();
        cards.add(first, 10, 10);
        cards.add(second, 300, 10);
        var colors = new ArrayList<Integer>();
        try (var ui = open(GraphEditor.create(cards))) {
            ui.render(new Canvas() {
                @Override public void drawText(String text, int x, int y, int color, boolean shadow) {
                    assertNotEquals("Hidden", text);
                    if (text.equals("Styled")) colors.add(color);
                }
            });
        }
        assertEquals(List.of(accent, accent, accent, accent), colors);
        assertEquals(List.of(TextHorizontalAlign.START, TextHorizontalAlign.END,
            TextHorizontalAlign.START, TextHorizontalAlign.START), alignments);
    }

    @Test
    void menuItemsRenderNativeTitlesThroughBothTextAndButtonFactories() {
        var drawn = new ArrayList<String>();
        HostText title = new HostText() {
            public Size measure(float width, boolean wrap) { return new Size(48, 10); }
            public void paint(PaintContext ctx, UiRect bounds, boolean wrap, TextHorizontalAlign align) {
                assertFalse(wrap);
                assertFalse(bounds.isEmpty());
                ctx.canvas().drawText("Native", bounds.left(), bounds.top(), ctx.textColor());
            }
        };
        var type = NodeType.builder("native").title(title).build();
        try (var ui = open(scope -> Ui.column(Ui.button(type.title()), Ui.button(Ui.text(type.title()))))) {
            ui.render(new Canvas() {
                @Override public void drawText(String text, int x, int y, int color, boolean shadow) {
                    drawn.add(text);
                }
            });
        }
        assertEquals(List.of("Native", "Native"), drawn);
    }

    @Test
    void togglePainterDistinguishesPointerFocusFromVisibleFocus() {
        var visibility = new ArrayList<Boolean>();
        var theme = GraphTheme.builder().togglePainter((ctx, node, folded) -> {
            if (ctx.focused()) visibility.add(ctx.focusVisible());
        }).build();
        try (var ui = open(GraphEditor.builder(graph).theme(theme).build())) {
            ui.render(canvas);
            var toggle = world(ui).children().get(0).children().get(0).children().get(1);
            click(ui, toggle);
            ui.render(canvas);
            ui.focus(toggle, true);
            ui.render(canvas);
            assertEquals(List.of(false, true), visibility);
        }
    }

    @Test
    void independentViewsPaintTheLatestSnapshotAndKeepFoldedAnchors() {
        Map<String, UiRect> areas = new HashMap<>();
        var theme = GraphTheme.builder().metrics(METRICS).wire(ELBOW)
            .nodePainter((ctx, n, folded) -> { if (n.id() == id) areas.put(n.value(value), ctx.bounds()); })
            .headerPainter((ctx, n, folded) -> { if (n.id() == id) areas.put("header", ctx.bounds()); })
            .togglePainter((ctx, n, folded) -> { if (n.id() == id) areas.put("toggle" + folded, ctx.bounds()); })
            .parametersPainter((ctx, n, folded) -> areas.put("parameters", ctx.bounds())).build();
        var builder = GraphEditor.builder(graph).theme(theme);
        var custom = builder.build();
        try (var ui = open(custom); var plain = open(builder.theme(GraphTheme.DEFAULT).build())) {
            ui.render(canvas);
            plain.render(canvas);
            var card = world(ui).children().get(0);
            assertEquals(212, world(plain).children().get(0).bounds().width());
            assertEquals(240, areas.get("initial").width());
            assertEquals(234, areas.get("header").width());
            assertEquals(30, areas.get("header").height());
            assertEquals(28, areas.get("togglefalse").width());
            assertEquals(areas.get("header").right(), areas.get("togglefalse").right());
            assertEquals(234, areas.get("parameters").width());
            var title = card.children().get(0).children().get(0).children();
            assertEquals(18, title.get(0).bounds().width());
            assertEquals(title.get(0).bounds().right() + 6, title.get(1).bounds().left());
            long b = graph.add(target, 310, 30);
            graph.connect(out, graph.node(b).port("in"));
            graph.set(id, value, "updated");
            click(ui, card.children().get(0).children().get(1));
            areas.clear();
            ui.render(canvas);
            assertTrue(areas.containsKey("toggletrue"));
            assertEquals(card.bounds(), areas.get("updated"));
            assertFalse(areas.containsKey("parameters"));
            assertTrue(socket(card, false).visibleBounds().isEmpty());
            assertEquals(2, canvas.lines.size());
            assertEquals(card.bounds().right(), canvas.lines.get(0)[0]);
            plain.render(canvas);
            assertEquals(3, canvas.lines.size());
            assertFalse(socket(world(plain).children().get(0), false).visibleBounds().isEmpty());
            assertTrue(ui.keyDown(UiKey.SPACE, 0));
            ui.render(canvas);
            assertTrue(areas.containsKey("parameters"));
        }
    }

    @Test
    void portPainterTracksFanOutAndDefersToExplicitPainters() {
        List<String> events = new ArrayList<>();
        var theme = GraphTheme.builder().portPainter((ctx, port, connected) -> events.add(port.id() + connected)).build();
        var special = new PortType("number", 0, ctx -> events.add("explicit"));
        var a = graph.node(graph.add(target, 270, 20)).port("in");
        var b = graph.node(graph.add(NodeType.builder("Special").input("other", special).build(), 500, 40)).port("other");
        try (var ui = open(GraphEditor.builder(graph).theme(theme).build())) {
            graph.connect(out, a);
            graph.connect(out, b);
            ui.render(canvas);
            assertEquals(List.of("outtrue", "intrue", "explicit"), events);
            events.clear();
            graph.disconnect(new Graph.Edge(out, a));
            ui.render(canvas);
            assertEquals(List.of("outtrue", "infalse", "explicit"), events);
            events.clear();
            graph.remove(b.node());
            ui.render(canvas);
            assertEquals(List.of("outfalse", "infalse"), events);
        }
    }

    @Test
    void themeReplacesBuiltInPaintAndPreservesTheEdgeOnAbortedRewires() {
        var fills = new ArrayList<Integer>();
        var textColors = new HashMap<String, Integer>();
        var recorder = new Canvas() {
            @Override public void fillRect(int l, int t, int r, int b, int color) { fills.add(color); }
            @Override public void drawText(String text, int x, int y, int color, boolean shadow) { textColors.put(text, color); }
        };
        var theme = GraphTheme.builder().wire(ELBOW).titleColor(88).labelColor(89)
            .canvasPainter((ctx, view) -> { }).nodePainter((ctx, n, folded) -> { })
            .headerPainter((ctx, n, folded) -> { }).parametersPainter((ctx, n, folded) -> { })
            .togglePainter((ctx, n, folded) -> { }).build();
        var in = graph.node(graph.add(target, 330, 40)).port("in");
        graph.connect(out, in);
        var original = graph.snapshot();
        try (var ui = open(GraphEditor.builder(graph).theme(theme).build())) {
            ui.render(recorder);
            for (int color : new int[]{0xFF10151E, 0xFF263141, 0xFF202733, 0xFF1A212C, 0x16000000}) {
                assertFalse(fills.contains(color));
            }
            assertEquals(88, textColors.get("Source"));
            assertEquals(89, textColors.get("in"));
            var card = world(ui).children().get(1);
            click(ui, card.children().get(0).children().get(1));
            var input = socket(card, true);
            assertFalse(input.visibleBounds().isEmpty());
            start(ui, input);
            ui.render(canvas);
            assertEquals(4, canvas.lines.size());
            assertTrue(ui.keyDown(UiKey.ESCAPE, 0));
            canvas.lines.clear();
            ui.render(canvas);
            assertEquals(2, canvas.lines.size());
            start(ui, input);
            ui.mouseUp(640, 350, 0);
            assertEquals(original, graph.snapshot());
        }
    }

    @Test
    void transformedSocketsMatchPreviewAndDropAtEveryZoom() {
        List<GraphTheme.Viewport> views = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        var recorder = new Canvas() {
            @Override public void strokePolyline(double[] xy, int count, double width, int color) {
                colors.add(color);
                super.strokePolyline(xy, count, width, color);
            }
        };
        var theme = GraphTheme.builder().metrics(METRICS).canvasPainter((ctx, view) -> {
            assertEquals(new UiRect(37, 29, 837, 449), ctx.bounds());
            views.add(view);
        }).wire(ELBOW).previewWire(WireStyle.builder().color(99).build()).build();
        var in = graph.node(graph.add(target, 295, 42)).port("in");
        for (double scale : new double[] {0.25, 0.5, 1, 1.75, 2, 3}) {
            try (var ui = open(GraphEditor.builder(graph).theme(theme).build())) {
                ui.render(recorder);
                var first = socket(world(ui).children().get(0), false);
                var second = socket(world(ui).children().get(1), true);
                assertEquals(19, first.bounds().width());
                assertTrue(ui.mouseDown(640, 350, 0));
                ui.mouseDrag(650, 370, 0, 10, 20);
                ui.mouseUp(650, 370, 0);
                ui.mouseScroll(310, 110, 0, Math.log(scale) / Math.log(1.2));
                ui.render(recorder);
                var view = views.get(views.size() - 1);
                assertEquals(scale, view.zoom(), 1e-6);
                assertEquals(273 - 263 * scale, view.panX(), 1e-6);
                assertEquals(81 - 61 * scale, view.panY(), 1e-6);
                double x = first.hostX(first.bounds().left() + 9.5), y = first.hostY(first.bounds().top() + 9.5);
                double tx = second.hostX(second.bounds().left() + 9.5), ty = second.hostY(second.bounds().top() + 9.5);
                assertSame(first, ui.hitTest(x, y));
                assertSame(second, ui.hitTest(tx, ty));
                colors.clear();
                recorder.lines.clear();
                assertTrue(ui.mouseDown(x, y, 0));
                assertTrue(ui.mouseDrag(tx, ty, 0, tx - x, ty - y));
                ui.render(recorder);
                assertEquals(List.of(99), colors);
                assertEquals(66, recorder.lines.get(0).length);
                assertTrue(ui.mouseUp(tx, ty, 0));
                ui.render(recorder);
                assertEquals(List.of(99, 42, 73), colors);
                double[] points = recorder.lines.get(2);
                assertEquals(8, points.length);
                for (double[] line : recorder.lines) {
                    assertEquals(x, line[0], 1e-6);
                    assertEquals(y, line[1], 1e-6);
                    assertEquals(tx, line[line.length - 2], 1e-6);
                    assertEquals(ty, line[line.length - 1], 1e-6);
                }
                assertTrue(graph.disconnect(new Graph.Edge(out, in)));
            }
        }
    }
}
