package dev.aika.guil.graph;

import dev.aika.guil.graph.Graph.Edge;
import dev.aika.guil.graph.Graph.Endpoint;
import dev.aika.guil.graph.Graph.Node;
import dev.aika.guil.graph.Graph.Snapshot;
import dev.aika.guil.graph.NodeType.Parameter;
import dev.aika.guil.graph.NodeType.Port;
import dev.aika.guil.ui.CustomInputHandler;
import dev.aika.guil.ui.CustomNode;
import dev.aika.guil.ui.CustomPainter;
import dev.aika.guil.ui.Element;
import dev.aika.guil.ui.PaintContext;
import dev.aika.guil.ui.State;
import dev.aika.guil.ui.Ui;
import dev.aika.guil.ui.UiNode;
import dev.aika.guil.ui.UiRect;
import dev.aika.guil.ui.UiScope;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;

/** A clipped editor for hosts supporting transforms, pointer capture, wheel and keyboard input. */
public final class GraphEditor {
    private final Graph graph;
    private final UiNode world = Ui.column().style(s -> s.absolute().inset(0)).transformOrigin(0, 0);
    private final Map<Long, Card> cards = new HashMap<>();
    private final Map<Endpoint, CustomNode> sockets = new HashMap<>();
    private Snapshot snapshot;
    private double panX, panY, zoom = 1;

    private GraphEditor(Graph graph) { this.graph = graph; }

    /** Mounts a new independent view each time. Give the containing layout a definite size. */
    public static Element create(Graph graph) {
        Objects.requireNonNull(graph);
        // A child scope also disposes subscriptions when embedded in a longer-lived parent scope.
        return scope -> Ui.switchOn(scope.state(graph), g -> child -> new GraphEditor(g).mount(child))
            .style(s -> s.fill().minSize(0, 0));
    }

    private UiNode mount(UiScope scope) {
        CustomNode viewport = Ui.custom().style(s -> s.relative().fill().clip().backgroundColor(0xFF10151E));
        viewport.add(Ui.custom(CustomPainter.clipped(this::paint)).style(s -> s.absolute().inset(0)), world);
        viewport.onDrag(0, (x, y, dx, dy) -> transform(panX + dx, panY + dy, zoom));
        viewport.onInput(new CustomInputHandler() {
            @Override public boolean onMouseScroll(UiNode node, double x, double y, double dx, double dy) {
                if (dy == 0) return false;
                double next = Math.max(0.25, Math.min(3, zoom * Math.pow(1.2, dy)));
                double factor = 1 - next / zoom;
                transform(panX + (x - world.bounds().left() - panX) * factor,
                    panY + (y - world.bounds().top() - panY) * factor, next);
                return true;
            }
        });
        // UiNode.mount needs a bound container, including for nodes present at first mount.
        world.bind(scope.state(graph), g -> update(g.snapshot()));
        scope.onDispose(graph.onChange(this::update));
        return viewport;
    }

    private void transform(double x, double y, double scale) {
        panX = x;
        panY = y;
        zoom = scale;
        world.visual(v -> v.translateX(x).translateY(y).scale(scale));
    }

    private void update(Snapshot next) {
        Snapshot before = snapshot;
        snapshot = next;
        for (Long id : List.copyOf(cards.keySet())) {
            if (!next.nodes().containsKey(id)) {
                Card card = cards.remove(id);
                sockets.keySet().removeIf(p -> p.node() == id);
                world.remove(card.view.root);
            }
        }
        for (Node node : next.nodes().values()) {
            Card card = cards.get(node.id());
            Node old = card == null ? null : before.nodes().get(node.id());
            if (node == old) continue;
            if (card == null) {
                card = new Card(node);
                world.mount(card::mount);
                cards.put(node.id(), card);
            }
            if (old == null || old.x() != node.x() || old.y() != node.y()) {
                card.view.root.style(s -> s.left((float) node.x()).top((float) node.y()));
            }
            if (old != null && !old.values().equals(node.values())) card.sync.forEach(f -> f.accept(old, node));
        }
        if (before == null || !before.edges().equals(next.edges())) {
            Set<Endpoint> wired = new HashSet<>();
            for (Edge edge : next.edges()) wired.add(edge.input());
            for (Endpoint p : sockets.keySet()) cards.get(p.node()).view.connected(p.port(), wired.contains(p));
        }
    }

    private final class Card {
        final Node initial;
        final NodeCard view;
        final List<BiConsumer<Node, Node>> sync = new ArrayList<>();

        Card(Node node) {
            initial = node;
            view = new NodeCard(node.type().title(), node.type().color());
        }

        UiNode mount(UiScope scope) {
            CustomInputHandler raise = new CustomInputHandler() {
                @Override public boolean onMouseDown(UiNode node, double x, double y, int button) {
                    if (button != 0 && button != 1) return false;
                    List<UiNode> order = new ArrayList<>(world.children());
                    if (order.get(order.size() - 1) != view.root) {
                        order.remove(view.root);
                        order.add(view.root);
                        world.setChildren(order);
                    }
                    return true;
                }
            };
            view.header.onInput(raise).onDrag(0, (x, y, dx, dy) -> {
                Node node = graph.node(initial.id());
                graph.move(node.id(), node.x() + dx, node.y() + dy);
            });
            Set<Parameter<?>> locals = new HashSet<>();
            for (Port port : initial.type().ports()) {
                Endpoint endpoint = initial.port(port.id());
                CustomNode socket = Ui.custom(CustomPainter.clipped(ctx -> paintSocket(ctx, port))).onInput(raise);
                sockets.put(endpoint, socket);
                if (port.local() != null) locals.add(port.local());
                view.addPort(port.id(), port.label(), port.input(), socket,
                    port.local() == null ? null : editor(scope, port.local()));
            }
            for (Parameter<?> p : initial.type().parameters()) {
                if (!locals.contains(p)) view.addParameter(p.id(), editor(scope, p));
            }
            return view.root;
        }

        private <T> UiNode editor(UiScope scope, Parameter<T> key) {
            State<T> value = scope.state(initial.value(key));
            sync.add((old, node) -> {
                if (!Objects.equals(old.value(key), node.value(key))) value.set(node.value(key));
            });
            UiNode content = key.editor().apply(value).mount(scope);
            return Ui.column(content).bind(value, v -> graph.set(initial.id(), key, v));
        }
    }

    private static void paintSocket(PaintContext ctx, Port port) {
        if (port.type().painter() != null) {
            port.type().painter().paint(ctx);
            return;
        }
        UiRect r = ctx.bounds();
        int x = r.left() + r.width() / 2, y = r.top() + r.height() / 2;
        if (ctx.hovered()) ctx.canvas().fillRect(x - 6, y - 6, x + 6, y + 6, 0xFFFFFFFF);
        ctx.canvas().fillRect(x - 4, y - 4, x + 4, y + 4, port.type().color());
    }

    private void paint(PaintContext ctx) {
        UiRect r = ctx.bounds();
        double grid = 32 * zoom;
        for (double x = r.left() + panX % grid; x < r.right(); x += grid) {
            int left = (int) Math.round(x);
            ctx.canvas().fillRect(left, r.top(), left + 1, r.bottom(), 0xFF263141);
        }
        for (double y = r.top() + panY % grid; y < r.bottom(); y += grid) {
            int top = (int) Math.round(y);
            ctx.canvas().fillRect(r.left(), top, r.right(), top + 1, 0xFF263141);
        }
    }
}
