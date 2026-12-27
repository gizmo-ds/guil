package dev.aika.guil.graph;

import dev.aika.guil.graph.Graph.Edge;
import dev.aika.guil.graph.Graph.Endpoint;
import dev.aika.guil.graph.Graph.Node;
import dev.aika.guil.graph.Graph.Snapshot;
import dev.aika.guil.graph.NodeType.Parameter;
import dev.aika.guil.graph.NodeType.Port;
import dev.aika.guil.ui.CursorShape;
import dev.aika.guil.ui.CustomInputHandler;
import dev.aika.guil.ui.CustomNode;
import dev.aika.guil.ui.CustomPainter;
import dev.aika.guil.ui.Element;
import dev.aika.guil.ui.InfiniteCanvas;
import dev.aika.guil.ui.PaintContext;
import dev.aika.guil.ui.State;
import dev.aika.guil.ui.Ui;
import dev.aika.guil.ui.UiKeyEvent;
import dev.aika.guil.ui.UiNode;
import dev.aika.guil.ui.UiOverlay;
import dev.aika.guil.ui.UiRect;
import dev.aika.guil.ui.UiScope;
import dev.aika.guil.ui.UiStyle;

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
    private final GraphTheme theme;
    private final InfiniteCanvas viewport;
    private final UiNode world;
    private final GraphWindow window;
    private Context menuOwner;
    private Surface lastClick;
    private long clickTime;
    private double clickX, clickY;
    private final Map<Long, Card> cards;
    private final Map<Endpoint, Socket> sockets = new HashMap<>();
    private final Map<UiNode, Endpoint> targets = new HashMap<>();
    private final WireCurve curve = new WireCurve();
    private Socket preview;
    private Set<Edge> edges = Set.of();
    private boolean needsRefresh = true;

    private GraphEditor(Graph graph, Options options) {
        this.graph = graph;
        this.options = options;
        theme = options.theme();
        window = options.maxWidth == 0 ? null : new GraphWindow(options.maxWidth, options.maxHeight, theme.wire(), this::item);
        cards = window == null ? new HashMap<>() : null;
        viewport = window == null ? Ui.infiniteCanvas() : window.canvas;
        viewport.wheelZoom(options.wheelZoom);
        viewport.styleType("graph-canvas");
        world = viewport.world().styleType("graph-world");
    }

    /** Mounts a new independent view each time. Give the containing layout a definite size. */
    public static Element create(Graph graph) { return builder(graph).build(); }

    public static Builder builder(Graph graph) { return new Builder(Objects.requireNonNull(graph)); }

    private record Options(Consumer<Context> canvas, Consumer<Context> node, Consumer<Context> port,
                           GraphInput input, GraphTheme theme, InfiniteCanvas.WheelZoom wheelZoom,
                           double maxWidth, double maxHeight) { }

    public static final class Builder {
        private final Graph graph;
        private Consumer<Context> canvas, node, port;
        private GraphInput input;
        private GraphTheme theme = GraphTheme.DEFAULT;
        private InfiniteCanvas.WheelZoom wheelZoom = InfiniteCanvas.WheelZoom.DEFAULT;
        private double maxWidth, maxHeight;

        private Builder(Graph graph) { this.graph = graph; }

        /** Sets the appearance for this editor without changing the graph or its other views. */
        public Builder theme(GraphTheme theme) { this.theme = Objects.requireNonNull(theme); return this; }

        /** Sets the wheel zoom limits and multiplier per scroll unit for this view. */
        public Builder wheelZoom(double min, double max, double factor) {
            return wheelZoom(new InfiniteCanvas.WheelZoom(min, max, factor));
        }

        /** Reuses wheel zoom settings from a canvas or another editor. */
        public Builder wheelZoom(InfiniteCanvas.WheelZoom settings) {
            wheelZoom = Objects.requireNonNull(settings, "settings must not be null");
            return this;
        }

        /**
         * Mounts only nearby cards and dependencies. The rectangle from each parameter-free
         * node's position must cover its entire card and sockets in every style and state.
         * Give conservative world-unit maxima, not estimates. Cards with parameter editors
         * stay mounted. Without this opt-in every card stays mounted.
         */
        public Builder virtualize(double maxWidth, double maxHeight) {
            if (!Double.isFinite(maxWidth) || !Double.isFinite(maxHeight) || maxWidth <= 0 || maxHeight <= 0) {
                throw new IllegalArgumentException("Virtual card extents must be positive and finite");
            }
            this.maxWidth = maxWidth;
            this.maxHeight = maxHeight;
            return this;
        }

        /** Handles a secondary press on empty canvas. */
        public Builder onCanvasContextMenu(Consumer<Context> handler) { canvas = handler; return this; }

        /** Handles a secondary press on the card body or header. */
        public Builder onNodeContextMenu(Consumer<Context> handler) { node = handler; return this; }

        /** Replaces right-click disconnection on inputs. */
        public Builder onPortContextMenu(Consumer<Context> handler) { port = handler; return this; }

        /** Enables custom input and keyboard focus on graph surfaces. */
        public Builder onInput(GraphInput handler) { input = handler; return this; }

        public Element build() {
            Options options = new Options(canvas, node, port, input, theme, wheelZoom, maxWidth, maxHeight);
            return scope -> Ui.switchOn(scope.state(graph), g -> child -> new GraphEditor(g, options).mount(child))
                .styleType("graph-editor").defaultStyle(s -> s.fill().minSize(0, 0));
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
            node = surface.card == null ? null : surface.card.current;
            port = surface.port;
            hostX = source.hostX(x);
            hostY = source.hostY(y);
            worldX = viewport.worldX(hostX);
            worldY = viewport.worldY(hostY);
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
        public void panBy(double dx, double dy) { viewport.panBy(dx, dy); }

        /** Mounts a modal Element at the pointer. Escape and a primary click outside dismiss it. */
        public UiOverlay showMenu(Element content) {
            if (menuOwner != null) menuOwner.closeMenu();
            menu = viewport.showPopup(hostX, hostY, content);
            menuOwner = this;
            if (window != null && node != null) window.pinMenu(node.id());
            return menu.onClose(() -> {
                if (window != null && node != null) window.unpinMenu();
                menu = null;
                menuOwner = null;
            });
        }

        public void closeMenu() { if (menu != null) menu.close(); }
    }

    private UiNode mount(UiScope scope) {
        viewport.replaceChildren(Ui.custom(CustomPainter.clipped(this::paint)).styleType("graph-wires")
            .defaultStyle(s -> s.absolute().inset(0)), world);
        viewport.focusable(options.input != null).onInput(new Surface(Part.CANVAS, null, null));
        scope.onDispose(() -> {
            edges = null; // An earlier listener may detach this view during dispatch.
            if (menuOwner != null) menuOwner.closeMenu();
        });
        // UiNode.mount needs a bound container, including for nodes present at first mount.
        world.bind(scope.state(graph), g -> update(g.snapshot()));
        scope.onDispose(graph.onChange(this::update, this::replace));
        return viewport;
    }

    private void replace(Node node) {
        if (edges == null) return;
        // Retry an interrupted topology update (e.g. a parameter editor failed to mount).
        if (needsRefresh) update(graph.snapshot());
        else if (window == null) sync(node);
        else window.replace(node);
    }

    private void update(Snapshot next) {
        if (edges == null) return;
        boolean refreshSockets = needsRefresh || !edges.equals(next.edges());
        needsRefresh = true;
        edges = next.edges();
        if (window != null) {
            window.update(next);
            if (refreshSockets) {
                for (var port : sockets.entrySet()) {
                    Socket socket = port.getValue();
                    boolean connected = window.connected.contains(port.getKey());
                    if (connected == socket.connected) continue;
                    socket.connected = connected;
                    socket.applyConnection();
                }
            }
            needsRefresh = false;
            return;
        }
        for (Long id : List.copyOf(cards.keySet())) {
            if (!next.nodes().containsKey(id)) {
                Card card = cards.get(id);
                unregister(card);
                world.remove(card.view.root);
            }
        }
        for (Node node : next.nodes().values()) sync(node);
        if (refreshSockets) {
            for (Socket socket : sockets.values()) socket.connected = false;
            for (Edge edge : next.edges()) {
                Socket out = sockets.get(edge.output()), in = sockets.get(edge.input());
                if (out != null) out.connected = true;
                if (in != null) in.connected = true;
            }
            for (Socket socket : sockets.values()) socket.applyConnection();
        }
        needsRefresh = false;
    }

    private void sync(Node node) {
        Card card = cards.get(node.id());
        if (card == null) {
            card = new Card(node);
            world.mount(card::mount);
            register(card);
            cards.put(node.id(), card);
            card.view.root.style(card);
        } else if (card.current != node) card.update(node);
    }

    private Element item(GraphWindow.Entry entry) {
        return scope -> {
            VirtualCard card = new VirtualCard(entry.node);
            UiNode root = card.mount(scope);
            card.bind(entry);
            scope.onDispose(card::release);
            return root;
        };
    }

    private final class VirtualCard extends Card implements GraphWindow.Binding {
        private GraphWindow.Entry entry;

        VirtualCard(Node node) { super(node); }

        private void bind(GraphWindow.Entry next) {
            entry = next;
            entry.binding = this;
            if (view.collapsed() != entry.collapsed) view.toggle();
            for (Socket socket : ports) {
                boolean connected = window.connected.contains(socket.port);
                if (socket.connected != connected) {
                    socket.connected = connected;
                    socket.applyConnection();
                }
            }
            register(this);
        }

        private void release() {
            entry.binding = null;
            entry.collapsed = view.collapsed();
            unregister(this);
        }

        @Override public boolean dragging() { return preview != null && preview.card == this; }

        @Override public void rebind(GraphWindow.Entry next) {
            release();
            current = next.node; // CanvasWindow commits the new position after all mounts succeed.
            for (Socket socket : ports) {
                socket.port = current.port(socket.definition.id());
                socket.original = null;
                socket.claimed = false;
            }
            bind(next);
        }
    }

    private void register(Card card) {
        for (Socket socket : card.ports) {
            targets.put(socket.node, socket.port);
            sockets.put(socket.port, socket);
        }
    }

    private void unregister(Card card) {
        long id = card.current.id();
        if (cards != null) cards.remove(id);
        if (lastClick != null && lastClick.card == card) lastClick = null;
        if (preview != null && preview.card == card) preview = null;
        if (menuOwner != null && menuOwner.node != null && menuOwner.node.id() == id) menuOwner.closeMenu();
        for (Socket socket : card.ports) {
            targets.remove(socket.node);
            sockets.remove(socket.port);
        }
    }

    private class Card implements Consumer<UiStyle.Builder> {
        Node current;
        final NodeCard view;
        final List<Socket> ports;
        final List<BiConsumer<Node, Node>> sync = new ArrayList<>();

        Card(Node node) {
            current = node;
            ports = new ArrayList<>(node.type().ports().size());
            var icon = node.type().icon();
            view = new NodeCard(node.type(), icon == null ? null : ctx -> icon.accept(current, ctx),
                theme, () -> current);
        }

        // Reuse the card as its style editor throughout a drag.
        @Override public void accept(UiStyle.Builder style) {
            style.left((float) (current.x() - viewport.originX())).top((float) (current.y() - viewport.originY()));
        }

        public void update(Node node) {
            Node old = current;
            current = node;
            if (old.x() != node.x() || old.y() != node.y()) view.root.style(this);
            if (!old.values().equals(node.values())) sync.forEach(f -> f.accept(old, node));
        }

        void raise() {
            if (window != null) window.raise(current.id());
            List<UiNode> order = new ArrayList<>(world.children());
            if (order.get(order.size() - 1) != view.root) {
                order.remove(view.root);
                order.add(view.root);
                world.replaceChildren(order);
            }
        }

        UiNode mount(UiScope scope) {
            new Surface(Part.NODE, this, null).attach(view.root);
            new Surface(Part.HEADER, this, null).attach(view.header);
            view.header.cursor(CursorShape.GRAB).dragCursor(CursorShape.GRABBING);
            view.header.onDrag(0, (x, y, dx, dy) -> {
                Node node = graph.node(current.id());
                graph.move(node.id(), node.x() + dx, node.y() + dy);
            });
            Set<Parameter<?>> locals = new HashSet<>();
            for (Port port : current.type().ports()) {
                Socket socket = new Socket(this, port);
                ports.add(socket);
                if (port.local() != null) locals.add(port.local());
                view.addPort(port.id(), port.label(), port.input(), socket.node,
                    port.local() == null ? null : editor(scope, port.local()));
            }
            for (Parameter<?> p : current.type().parameters()) {
                if (!locals.contains(p)) view.addParameter(p.label(), editor(scope, p));
            }
            return view.root;
        }

        private <T> UiNode editor(UiScope scope, Parameter<T> key) {
            State<T> value = scope.state(current.value(key));
            // Do not overwrite pending edits to other fields in the same UiRuntime.batch.
            sync.add((old, node) -> {
                if (!Objects.equals(old.value(key), node.value(key))) value.set(node.value(key));
            });
            UiNode content = key.editor().apply(value).mount(scope);
            return Ui.column(content).bind(value, v -> graph.set(current.id(), key, v));
        }
    }

    private class Surface implements CustomInputHandler {
        final Part part;
        final Card card;
        Endpoint port;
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
                boolean twice = button == 0 && lastClick == this && node.nanoTime() - clickTime <= 350_000_000L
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
                double scale = part == Part.CANVAS ? 1 : viewport.zoom();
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
                    clickTime = node.nanoTime();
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
            return part != Part.CANVAS && viewport.zoomOnScroll(node.hostX(x), node.hostY(y), dy);
        }

        @Override public boolean onKeyDown(UiNode node, UiKeyEvent event) {
            return input != null && input.onKeyDown(keyContext(node), event);
        }

        @Override public boolean onKeyUp(UiNode node, UiKeyEvent event) {
            return input != null && input.onKeyUp(keyContext(node), event);
        }

        private Context keyContext(UiNode node) {
            UiRect r = node.bounds();
            return new Context(this, node, centerX(r), centerY(r));
        }
    }

    /** The socket's hit target, gesture and painter share a single endpoint binding. */
    private final class Socket extends Surface implements UiNode.DragHandler {
        final Port definition;
        final CustomNode node = Ui.custom();
        boolean connected;
        Edge original;
        double x, y;

        Socket(Card card, Port definition) {
            super(Part.PORT, card, card.current.port(definition.id()));
            this.definition = definition;
            if (definition.type().painter() != null) {
                node.painter(CustomPainter.clipped(definition.type().painter()));
            } else if (theme.portPainter() != null) {
                node.painter(CustomPainter.clipped(ctx ->
                    theme.portPainter().paint(GraphPaintContext.from(ctx), card.current, definition, connected)));
            } else {
                node.defaultStyle(s -> s.backgroundColor(definition.type().color()));
            }
            attach(node);
            node.onDrag(0, this);
            if (definition.input()) node.onRightClick(this::disconnect);
        }

        @Override public boolean onMouseDown(UiNode node, double x, double y, int button) {
            // Remember the exact edge at press time. Never replace a later edit from another view.
            original = null;
            if (definition.input()) {
                for (Edge edge : edges) if (edge.input().equals(port)) original = edge;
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
            graph.reconnect(original, definition.input() ? other : port, definition.input() ? port : other);
        }

        void applyConnection() {
            node.attribute("connected", connected ? "true" : null);
            if (definition.input()) card.view.connected(definition.id(), connected);
        }

        double anchorX() {
            if (card.view.titleOnly()) return definition.input() ? card.view.root.bounds().left() : card.view.root.bounds().right();
            return centerX(node.bounds());
        }

        double anchorY() {
            return centerY(card.view.titleOnly() ? card.view.root.bounds() : node.bounds());
        }
    }

    private void paint(PaintContext ctx) {
        GraphPaintContext context = null;
        if (theme.canvasPainter() != null) {
            context = GraphPaintContext.from(ctx);
            theme.canvasPainter().paint(context,
                new GraphTheme.Viewport(viewport.panX(), viewport.panY(), viewport.zoom()));
        }
        for (Edge edge : window == null ? edges : window.candidates) {
            Socket source = sockets.get(edge.output()), target = sockets.get(edge.input());
            if (source == null || target == null) continue; // A user-supplied editor failed to mount.
            boolean drawn = wire(ctx, source.anchorX(), source.anchorY(), target.anchorX(), target.anchorY(), source, theme.wire());
            if (drawn && theme.wireDecorator() != null) {
                if (context == null) context = GraphPaintContext.from(ctx);
                theme.wireDecorator().paint(context, edge, curve);
            }
        }
        if (preview != null) {
            if (preview.definition.input()) wire(ctx, preview.x, preview.y, preview.anchorX(), preview.anchorY(), preview, theme.previewWire());
            else wire(ctx, preview.anchorX(), preview.anchorY(), preview.x, preview.y, preview, theme.previewWire());
        }
    }

    private static double centerX(UiRect r) { return r.left() + r.width() / 2.0; }
    private static double centerY(UiRect r) { return r.top() + r.height() / 2.0; }

    private boolean wire(PaintContext ctx, double x0, double y0, double x1, double y1, Socket source, WireStyle style) {
        return curve.draw(ctx, viewport.projectX(x0), viewport.projectY(y0), viewport.projectX(x1), viewport.projectY(y1),
            viewport.zoom(), source.definition.type().color(), style);
    }
}
