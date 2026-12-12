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
import dev.aika.guil.ui.UiKey;
import dev.aika.guil.ui.UiNode;
import dev.aika.guil.ui.UiOverlay;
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
import java.util.function.Consumer;

/** A clipped editor for hosts supporting transforms, pointer capture, wheel and keyboard input. */
public final class GraphEditor {
    private final Graph graph;
    private final Options options;
    private final CustomNode viewport = Ui.custom().style(s -> s.relative().fill().clip().backgroundColor(0xFF10151E));
    private Context menuOwner;
    private Surface lastClick;
    private long clickTime;
    private double clickX, clickY;
    private final UiNode world = Ui.column().style(s -> s.absolute().inset(0)).transformOrigin(0, 0);
    private final Map<Long, Card> cards = new HashMap<>();
    private final Map<Endpoint, CustomNode> sockets = new HashMap<>();
    private final Map<UiNode, Endpoint> targets = new HashMap<>();
    private final WireCurve curve = new WireCurve();
    private WireDrag preview;
    private Snapshot snapshot;
    private double panX, panY, zoom = 1;

    private GraphEditor(Graph graph, Options options) {
        this.graph = graph;
        this.options = options;
    }

    /** Mounts a new independent view each time. Give the containing layout a definite size. */
    public static Element create(Graph graph) { return builder(graph).build(); }

    public static Builder builder(Graph graph) { return new Builder(Objects.requireNonNull(graph)); }

    private record Options(Consumer<Context> canvas, Consumer<Context> node, Consumer<Context> port, GraphInput input) { }

    public static final class Builder {
        private final Graph graph;
        private Consumer<Context> canvas, node, port;
        private GraphInput input;

        private Builder(Graph graph) { this.graph = graph; }

        /** Handles a secondary press on empty canvas. */
        public Builder onCanvasContextMenu(Consumer<Context> handler) { canvas = handler; return this; }

        /** Handles a secondary press on the card body or header. */
        public Builder onNodeContextMenu(Consumer<Context> handler) { node = handler; return this; }

        /** Replaces right-click disconnection on inputs. */
        public Builder onPortContextMenu(Consumer<Context> handler) { port = handler; return this; }

        /** Enables custom input and keyboard focus on graph surfaces. */
        public Builder onInput(GraphInput handler) { input = handler; return this; }

        public Element build() {
            Options options = new Options(canvas, node, port, input);
            return scope -> Ui.switchOn(scope.state(graph), g -> child -> new GraphEditor(g, options).mount(child))
                .style(s -> s.fill().minSize(0, 0));
        }
    }

    public enum Part { CANVAS, NODE, HEADER, PORT }

    /** Pointer position and target at dispatch time. Node and port are null where inapplicable. */
    public final class Context {
        private final Part part;
        private final Node node;
        private final Endpoint port;
        private final double hostX, hostY, worldX, worldY;
        private UiOverlay menu;

        private Context(Surface surface, UiNode source, double x, double y) {
            part = surface.part;
            node = surface.card == null ? null : snapshot.nodes().get(surface.card.initial.id());
            port = surface.port;
            hostX = source.hostX(x);
            hostY = source.hostY(y);
            worldX = world.localX(hostX) - world.bounds().left();
            worldY = world.localY(hostY) - world.bounds().top();
        }

        public Graph graph() { return graph; }
        public Part part() { return part; }
        public Node node() { return node; }
        public Endpoint port() { return port; }
        public double hostX() { return hostX; }
        public double hostY() { return hostY; }
        public double worldX() { return worldX; }
        public double worldY() { return worldY; }

        /** Moves this view in viewport units, independent of graph zoom. */
        public void panBy(double dx, double dy) { transform(panX + dx, panY + dy, zoom); }

        /** Mounts a modal Element at the pointer. Escape and a primary click outside dismiss it. */
        public UiOverlay showMenu(Element content) {
            if (menuOwner != null) menuOwner.closeMenu();
            menu = viewport.showPopup(hostX, hostY, content);
            menuOwner = this;
            return menu.onClose(() -> {
                menu = null;
                menuOwner = null;
            });
        }

        public void closeMenu() { if (menu != null) menu.close(); }
    }

    private UiNode mount(UiScope scope) {
        viewport.add(Ui.custom(CustomPainter.clipped(this::paint)).style(s -> s.absolute().inset(0)), world);
        new Surface(Part.CANVAS, null, null).attach(viewport);
        viewport.onDrag(0, (x, y, dx, dy) -> transform(panX + dx, panY + dy, zoom));
        scope.onDispose(() -> { if (menuOwner != null) menuOwner.closeMenu(); });
        // UiNode.mount needs a bound container, including for nodes present at first mount.
        world.bind(scope.state(graph), g -> update(g.snapshot()));
        scope.onDispose(graph.onChange(this::update));
        return viewport;
    }

    private void transform(double x, double y, double scale) {
        world.visual(v -> v.translateX(x).translateY(y).scale(scale));
        panX = x;
        panY = y;
        zoom = scale;
    }

    private void update(Snapshot next) {
        Snapshot before = snapshot;
        snapshot = next;
        for (Long id : List.copyOf(cards.keySet())) {
            if (!next.nodes().containsKey(id)) {
                Card card = cards.remove(id);
                if (lastClick != null && lastClick.card == card) lastClick = null;
                if (menuOwner != null && menuOwner.node != null && menuOwner.node.id() == id) menuOwner.closeMenu();
                for (Port port : card.initial.type().ports()) {
                    targets.remove(sockets.remove(card.initial.port(port.id())));
                }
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
                for (var entry : card.ports.entrySet()) {
                    targets.put(entry.getValue(), entry.getKey());
                    sockets.put(entry.getKey(), entry.getValue());
                }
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
        final Map<Endpoint, CustomNode> ports = new HashMap<>();
        final List<BiConsumer<Node, Node>> sync = new ArrayList<>();

        Card(Node node) {
            initial = node;
            var icon = node.type().icon();
            view = new NodeCard(node.type(), icon == null ? null
                : ctx -> icon.accept(snapshot.nodes().get(node.id()), ctx));
        }

        void raise() {
            List<UiNode> order = new ArrayList<>(world.children());
            if (order.get(order.size() - 1) != view.root) {
                order.remove(view.root);
                order.add(view.root);
                world.setChildren(order);
            }
        }

        UiNode mount(UiScope scope) {
            new Surface(Part.NODE, this, null).attach(view.root);
            new Surface(Part.HEADER, this, null).attach(view.header);
            view.header.onDrag(0, (x, y, dx, dy) -> {
                Node node = graph.node(initial.id());
                graph.move(node.id(), node.x() + dx, node.y() + dy);
            });
            Set<Parameter<?>> locals = new HashSet<>();
            for (Port port : initial.type().ports()) {
                Endpoint endpoint = initial.port(port.id());
                WireDrag wire = new WireDrag(this, endpoint, port.input());
                CustomNode socket = Ui.custom(CustomPainter.clipped(ctx -> paintSocket(ctx, port)));
                wire.attach(socket);
                socket.onDrag(0, wire);
                if (port.input()) socket.onRightClick(wire::disconnect);
                ports.put(endpoint, socket);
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
            // Do not overwrite pending edits to other fields in the same UiRuntime.batch.
            sync.add((old, node) -> {
                if (!Objects.equals(old.value(key), node.value(key))) value.set(node.value(key));
            });
            UiNode content = key.editor().apply(value).mount(scope);
            return Ui.column(content).bind(value, v -> graph.set(initial.id(), key, v));
        }
    }

    private class Surface implements CustomInputHandler {
        final Part part;
        final Card card;
        final Endpoint port;
        final GraphInput input = options.input;
        boolean claimed;

        Surface(Part part, Card card, Endpoint port) {
            this.part = part;
            this.card = card;
            this.port = port;
        }

        void attach(CustomNode node) { node.focusable(input != null).onInput(this); }

        @Override public boolean onMouseDown(UiNode node, double x, double y, int button) {
            if ((part == Part.HEADER || part == Part.PORT) && (button == 0 || button == 1)) {
                card.raise();
            }
            claimed = false;
            Consumer<Context> menu = switch (part) {
                case CANVAS -> options.canvas;
                case NODE, HEADER -> options.node;
                case PORT -> options.port;
            };
            if (input != null || (button == 1 && menu != null)) {
                Context ctx = new Context(this, node, x, y);
                boolean twice = button == 0 && lastClick == this && System.nanoTime() - clickTime <= 350_000_000L
                    && Math.hypot(ctx.hostX - clickX, ctx.hostY - clickY) <= 4;
                lastClick = null;
                claimed = input != null && (input.onMouseDown(ctx, button) || (twice && input.onDoubleClick(ctx)));
                if (!claimed && button == 1 && menu != null) {
                    claimed = true;
                    menu.accept(ctx);
                }
            }
            // Block unhandled card presses from reaching the canvas. Let the host handle spare canvas buttons.
            return claimed || part != Part.CANVAS || button == 0;
        }

        @Override public boolean onMouseDrag(UiNode node, double x, double y, int button, double dx, double dy) {
            if (input != null) {
                double scale = part == Part.CANVAS ? 1 : zoom;
                if (input.onMouseDrag(new Context(this, node, x, y), button, dx * scale, dy * scale)) {
                    claimed = true;
                    if (preview == this) preview = null;
                }
            }
            return claimed;
        }

        @Override public boolean onMouseUp(UiNode node, double x, double y, int button, boolean inside) {
            if (input != null) {
                Context ctx = new Context(this, node, x, y);
                if (input.onMouseUp(ctx, button, inside)) claimed = true;
                if (!claimed && inside && button == 0) {
                    lastClick = this;
                    clickTime = System.nanoTime();
                    clickX = ctx.hostX;
                    clickY = ctx.hostY;
                }
            }
            return claimed;
        }

        @Override public boolean onMouseMove(UiNode node, double x, double y) {
            return input != null && input.onMouseMove(new Context(this, node, x, y));
        }

        @Override public boolean onMouseScroll(UiNode node, double x, double y, double dx, double dy) {
            if (input != null && input.onMouseScroll(new Context(this, node, x, y), dx, dy)) return true;
            if (dy == 0) return false;
            double next = Math.max(0.25, Math.min(3, zoom * Math.pow(1.2, dy)));
            double factor = 1 - next / zoom;
            double px = viewport.localX(node.hostX(x)) - world.bounds().left();
            double py = viewport.localY(node.hostY(y)) - world.bounds().top();
            transform(panX + (px - panX) * factor, panY + (py - panY) * factor, next);
            return true;
        }

        @Override public boolean onKeyDown(UiNode node, UiKey key, int modifiers) {
            UiRect r = node.bounds();
            return input != null && input.onKeyDown(new Context(this, node, centerX(r), centerY(r)), key, modifiers);
        }
    }

    private final class WireDrag extends Surface implements UiNode.DragHandler {
        final boolean incoming;
        Edge original;
        double x, y;

        WireDrag(Card card, Endpoint source, boolean incoming) {
            super(Part.PORT, card, source);
            this.incoming = incoming;
        }

        @Override public boolean onMouseDown(UiNode node, double x, double y, int button) {
            // Remember the exact edge at press time. Never replace a later edit from another view.
            original = null;
            if (incoming) {
                for (Edge edge : snapshot.edges()) if (edge.input().equals(port)) original = edge;
            }
            return super.onMouseDown(node, x, y, button);
        }

        void disconnect() {
            if (original != null) graph.disconnect(original);
        }

        @Override public void drag(double x, double y, double dx, double dy) {
            this.x = x;
            this.y = y;
            preview = this;
        }

        @Override public boolean cancelOnEscape() { return true; }
        @Override public void cancel() { preview = null; }

        @Override public void end(double hostX, double hostY, UiNode target) {
            preview = null;
            Endpoint other = targets.get(target);
            if (claimed || other == null) return;
            graph.reconnect(original, incoming ? other : port, incoming ? port : other);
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
        for (Edge edge : snapshot.edges()) {
            Card source = cards.get(edge.output().node()), target = cards.get(edge.input().node());
            if (source == null || target == null) continue; // A user-supplied editor failed to mount.
            boolean fromTitle = source.view.titleOnly(), toTitle = target.view.titleOnly();
            UiRect from = fromTitle ? source.view.root.bounds() : source.ports.get(edge.output()).bounds();
            UiRect to = toTitle ? target.view.root.bounds() : target.ports.get(edge.input()).bounds();
            wire(ctx, fromTitle ? from.right() : centerX(from), centerY(from),
                toTitle ? to.left() : centerX(to), centerY(to), edge.output());
        }
        if (preview != null) {
            UiRect socket = sockets.get(preview.port).bounds();
            if (preview.incoming) wire(ctx, preview.x, preview.y, centerX(socket), centerY(socket), preview.port);
            else wire(ctx, centerX(socket), centerY(socket), preview.x, preview.y, preview.port);
        }
    }

    private static double centerX(UiRect r) { return r.left() + r.width() / 2.0; }
    private static double centerY(UiRect r) { return r.top() + r.height() / 2.0; }

    private void wire(PaintContext ctx, double x0, double y0, double x1, double y1, Endpoint color) {
        // Socket bounds and drag coordinates are untransformed, including the viewport offset.
        double offsetX = panX + (1 - zoom) * world.bounds().left();
        double offsetY = panY + (1 - zoom) * world.bounds().top();
        curve.draw(ctx, offsetX + zoom * x0, offsetY + zoom * y0,
            offsetX + zoom * x1, offsetY + zoom * y1, zoom, snapshot.port(color).type().color());
    }
}
