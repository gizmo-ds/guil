package dev.aika.guil.examples;

import dev.aika.guil.graph.Graph;
import dev.aika.guil.graph.GraphEditor;
import dev.aika.guil.graph.GraphMetrics;
import dev.aika.guil.graph.GraphPaintContext;
import dev.aika.guil.graph.GraphTheme;
import dev.aika.guil.graph.NodeType;
import dev.aika.guil.graph.NodeType.Parameter;
import dev.aika.guil.graph.NodeType.PortType;
import dev.aika.guil.ui.Ui;
import dev.aika.guil.ui.UiNode;
import dev.aika.guil.ui.UiScope;

/** The application owns both the meaning of the ports and the threshold calculation. */
public final class GraphDemo {
    static final GraphMetrics METRICS = GraphMetrics.builder()
        .borderWidth(1).headerPaddingX(7).headerPaddingY(4)
        .portPaddingX(8).portPaddingY(5).socketInset(2).collapsedPortPaddingY(2)
        .parameterPaddingX(8).parameterPaddingY(6).build();

    private static final GraphTheme THEME = GraphTheme.builder().metrics(METRICS).textShadow(false)
        .canvasPainter(GraphDemo::grid)
        .headerPainter((ctx, node, folded) -> {
            var r = ctx.bounds();
            int color = node.type().color();
            ctx.canvas().fillRect(r.left(), r.top(), r.right(), r.bottom(), 0x33000000 | (color & 0x00FFFFFF));
            ctx.canvas().fillRect(r.left(), r.top(), r.left() + METRICS.accentWidth(), r.bottom(), color);
        })
        .portPainter((ctx, node, port, connected) -> {
            var r = ctx.bounds();
            int x = r.left() + r.width() / 2, y = r.top() + r.height() / 2;
            if (ctx.hovered()) ctx.canvas().fillRect(x - 6, y - 6, x + 6, y + 6, 0xFFFFFFFF);
            ctx.canvas().fillRect(x - 4, y - 4, x + 4, y + 4, port.type().color());
        }).build();

    private GraphDemo() { }

    public static UiNode create(UiScope scope) {
        return create(scope, THEME).addClass("graph-demo");
    }

    public static UiNode themed(UiScope scope) {
        return create(scope, BeveledGraphTheme.create());
    }

    private static void grid(GraphPaintContext ctx, GraphTheme.Viewport view) {
        var r = ctx.visibleBounds();
        double step = 32 * view.zoom();
        for (double x = ctx.bounds().left() + view.panX() % step; x < r.right(); x += step) {
            int left = (int) Math.round(x);
            ctx.canvas().fillRect(left, r.top(), left + 1, r.bottom(), 0xFF263141);
        }
        for (double y = ctx.bounds().top() + view.panY() % step; y < r.bottom(); y += step) {
            int top = (int) Math.round(y);
            ctx.canvas().fillRect(r.left(), top, r.right(), top + 1, 0xFF263141);
        }
    }

    private static UiNode create(UiScope scope, GraphTheme theme) {
        var number = new PortType("number", 0xFF54CAFF);
        var flag = new PortType("boolean", 0xFFFFAD52, ctx -> {
            var r = ctx.bounds();
            int x = r.left() + 8, y = r.top() + 8;
            for (int i = -5; i <= 5; i++) {
                int w = 5 - Math.abs(i);
                ctx.canvas().fillRect(x - w, y + i, x + w + 1, y + i + 1, 0xFFFFAD52);
            }
        });
        var value = new Parameter<>("Value", 75.0, s -> ui -> Ui.numberField(0, 100, s));
        var fallback = new Parameter<>("Local", 10.0, s -> ui -> Ui.numberField(0, 100, s));
        var limit = new Parameter<>("Limit", 50.0, s -> ui -> Ui.slider(0, 100, s).step(1));
        var source = NodeType.builder("number").title("Number").color(0xFF50B8DA).parameter(value).output("out", number)
            .icon((node, ctx) -> {
                var r = ctx.bounds();
                double level = node.value(value);
                for (int i = 0; i < 4; i++) {
                    int x = r.left() + 1 + i * 4;
                    ctx.canvas().fillRect(x, r.bottom() - 5 - i * 3, x + 2, r.bottom() - 2,
                        level > i * 25 ? number.color() : 0xFF536475);
                }
            }).build();
        var compare = NodeType.builder("threshold").title("Above limit").color(0xFF86DAA5)
            .icon(ctx -> {
                var r = ctx.bounds();
                for (int i = -5; i <= 5; i++) {
                    int x = r.left() + 10 - Math.abs(i), y = r.top() + 8 + i;
                    ctx.canvas().fillRect(x, y, x + 2, y + 1, 0xFF86DAA5);
                }
            })
            .input("in", "Value", number, fallback).parameter(limit).output("yes", flag).build();
        var sink = NodeType.builder("indicator").title("Indicator").color(flag.color())
            .collapseMode(NodeType.CollapseMode.TITLE_ONLY).input("on", flag).build();

        Graph graph = new Graph();
        long a = graph.add(source, 12, 12), b = graph.add(compare, 260, 48), c = graph.add(sink, 508, 20);
        var first = new Graph.Edge(graph.node(a).port("out"), graph.node(b).port("in"));
        var second = new Graph.Edge(graph.node(b).port("yes"), graph.node(c).port("on"));
        var result = scope.state("Disconnected");
        scope.onDispose(graph.onChange(snapshot -> {
            var threshold = snapshot.nodes().get(b);
            double input = snapshot.edges().stream().filter(edge -> edge.input().equals(first.input()))
                .map(edge -> snapshot.nodes().get(edge.output().node()).value(value))
                .findFirst().orElse(threshold.value(fallback));
            result.set(snapshot.edges().contains(second)
                ? input + " > " + threshold.value(limit) + " = " + (input > threshold.value(limit))
                : "Disconnected");
        }));
        graph.connect(first.output(), first.input());
        graph.connect(second.output(), second.input());
        var editor = GraphEditor.builder(graph).theme(theme)
            .onCanvasContextMenu(ctx -> action(ctx, "Add number",
                () -> graph.add(source, ctx.worldX(), ctx.worldY())))
            .onNodeContextMenu(ctx -> {
                long id = ctx.node().id();
                if (ctx.node().type() == source) action(ctx, "Remove number", () -> graph.remove(id));
                else action(ctx, "Reset position", () -> graph.move(id, id == b ? 260 : 508, id == b ? 48 : 20));
            })
            .onPortContextMenu(ctx -> {
                var edge = graph.snapshot().edges().stream()
                    .filter(e -> e.input().equals(ctx.port()) || e.output().equals(ctx.port())).findFirst();
                if (edge.isPresent()) action(ctx, "Disconnect", () -> graph.disconnect(edge.get()));
                else ctx.showMenu(menu -> Ui.text("Unwired " + graph.snapshot().port(ctx.port()).type().id())
                    .style(s -> s.padding(6).backgroundColor(0xFF202733)));
            }).build();
        return Ui.column(
            Ui.text(result, text -> "Indicator: " + text).style(s -> s.padding(6).backgroundColor(0xFF202733)),
            editor.mount(scope).style(s -> s.flexBasis(0).grow(1))).style(s -> s.fill());
    }

    private static void action(GraphEditor.Context ctx, String label, Runnable run) {
        ctx.showMenu(scope -> Ui.button(label).style(s -> s.size(124, 24)).onClick(() -> {
            ctx.closeMenu();
            run.run();
        }));
    }
}
