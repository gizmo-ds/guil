package dev.aika.guil.graph;

import dev.aika.guil.graph.NodeType.Parameter;
import dev.aika.guil.graph.NodeType.Port;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/** Single-threaded graph document. When mounted, edit on its UI thread outside paint and measure. */
public final class Graph {
    public record Endpoint(long node, String port) { }
    public record Edge(Endpoint output, Endpoint input) { }
    public record Node(long id, NodeType type, double x, double y, Map<String, Object> values) {
        public Node {
            if (!Double.isFinite(x) || !Double.isFinite(y)) throw new IllegalArgumentException("Invalid position");
            values = Map.copyOf(values);
        }
        public Endpoint port(String name) { return new Endpoint(id, name); }
        /** Reads a parameter value. {@code key} must be the exact {@link Parameter} instance declared on {@link #type}. */
        @SuppressWarnings("unchecked")
        public <T> T value(Parameter<T> key) {
            if (type.parameters().stream().noneMatch(p -> p == key)) throw new IllegalArgumentException("Unknown parameter");
            return (T) values.get(key.id());
        }
    }
    public record Snapshot(Map<Long, Node> nodes, Set<Edge> edges) {
        public Snapshot {
            nodes = Collections.unmodifiableMap(new LinkedHashMap<>(nodes));
            edges = Collections.unmodifiableSet(new LinkedHashSet<>(edges));
        }
        public Port port(Endpoint endpoint) {
            Node node = nodes.get(endpoint.node());
            return node == null ? null : node.type().port(endpoint.port());
        }
    }

    /** Called with valid directed endpoints and the old edge already excluded. Must be side-effect free. */
    @FunctionalInterface
    public interface ConnectionPolicy {
        boolean allows(Snapshot graph, Edge candidate);
    }

    /** Matching type IDs, one edge per input, unlimited fan-out, cycles allowed except self-links. */
    public static final ConnectionPolicy DEFAULT = (graph, edge) ->
        edge.output().node() != edge.input().node()
            && graph.port(edge.output()).type().id().equals(graph.port(edge.input()).type().id())
            && graph.edges().stream().noneMatch(e -> e.input().equals(edge.input()));

    private final ConnectionPolicy policy;
    private final Map<Long, Node> nodes = new LinkedHashMap<>();
    private final Set<Edge> edges = new LinkedHashSet<>();
    // Copy on subscription changes, not on every drag sample. Dispatch keeps its original order.
    private Subscription[] listeners = {};
    private long nextId = 1;
    private boolean busy;

    public Graph() { this(DEFAULT); }
    public Graph(ConnectionPolicy policy) { this.policy = Objects.requireNonNull(policy); }
    public Snapshot snapshot() { return new Snapshot(nodes, edges); }
    public Node node(long id) {
        Node node = nodes.get(id);
        if (node == null) throw new NullPointerException("Unknown node: " + id);
        return node;
    }

    /** Subscribes to committed changes. Run the returned action to unsubscribe. Do not edit during callbacks. */
    public Runnable onChange(Consumer<Snapshot> listener) {
        return onChange(listener, null);
    }

    // Editors can consume replacements directly, in the same order as snapshot listeners.
    Runnable onChange(Consumer<Snapshot> listener, Consumer<Node> replacement) {
        Subscription subscription = new Subscription(Objects.requireNonNull(listener), replacement);
        listeners = Arrays.copyOf(listeners, listeners.length + 1);
        listeners[listeners.length - 1] = subscription;
        return subscription;
    }

    private final class Subscription implements Runnable {
        final Consumer<Snapshot> listener;
        final Consumer<Node> replacement;

        Subscription(Consumer<Snapshot> listener, Consumer<Node> replacement) {
            this.listener = listener;
            this.replacement = replacement;
        }

        @Override public void run() {
            for (int i = 0; i < listeners.length; i++) {
                if (listeners[i] != this) continue;
                Subscription[] next = new Subscription[listeners.length - 1];
                System.arraycopy(listeners, 0, next, 0, i);
                System.arraycopy(listeners, i + 1, next, i, next.length - i);
                listeners = next;
                return;
            }
        }
    }

    public long add(NodeType type, double x, double y) {
        checkMutable();
        Map<String, Object> values = new LinkedHashMap<>();
        for (Parameter<?> p : type.parameters()) values.put(p.id(), p.initial());
        long id = nextId++;
        nodes.put(id, new Node(id, type, x, y, values));
        changed(null);
        return id;
    }

    public void move(long id, double x, double y) {
        Node n = node(id);
        if (n.x() == x && n.y() == y) return;
        checkMutable();
        replace(new Node(id, n.type(), x, y, n.values()));
    }

    /** Updates a parameter value. {@code key} must be the exact {@link Parameter} instance declared on the node's type. */
    public <T> void set(long id, Parameter<T> key, T value) {
        Node n = node(id);
        if (Objects.equals(n.value(key), value)) return;
        checkMutable();
        Map<String, Object> values = new LinkedHashMap<>(n.values());
        values.put(key.id(), Objects.requireNonNull(value));
        replace(new Node(id, n.type(), n.x(), n.y(), values));
    }

    private void replace(Node node) {
        nodes.put(node.id(), node);
        changed(node);
    }

    public boolean remove(long id) {
        checkMutable();
        if (nodes.remove(id) == null) return false;
        edges.removeIf(e -> e.output().node() == id || e.input().node() == id);
        changed(null);
        return true;
    }

    public boolean disconnect(Edge edge) {
        checkMutable();
        if (!edges.remove(edge)) return false;
        changed(null);
        return true;
    }

    public boolean connect(Endpoint output, Endpoint input) { return reconnect(null, output, input); }

    /** Validates before making a single change. A stale old edge or invalid candidate leaves the graph intact. */
    public boolean reconnect(Edge old, Endpoint output, Endpoint input) {
        checkMutable();
        Edge candidate = new Edge(output, input);
        if (old != null && !edges.contains(old) || edges.contains(candidate)) return false;
        Set<Edge> remaining = new LinkedHashSet<>(edges);
        remaining.remove(old);
        Snapshot view = new Snapshot(nodes, remaining);
        Port from = view.port(output), to = view.port(input);
        if (from == null || from.input() || to == null || !to.input()) return false;
        busy = true;
        try {
            if (!policy.allows(view, candidate)) return false;
        } finally { busy = false; }
        edges.remove(old);
        edges.add(candidate);
        changed(null);
        return true;
    }

    private void checkMutable() {
        if (busy) throw new IllegalStateException("Graph mutation during policy or change callback");
    }

    private void changed(Node replacement) {
        if (listeners.length == 0) return;
        Snapshot state = null;
        busy = true;
        try {
            // A failed observer must not leave other mounted editors on an older revision.
            RuntimeException failure = null;
            for (Subscription subscription : listeners) {
                try {
                    if (replacement != null && subscription.replacement != null) {
                        subscription.replacement.accept(replacement);
                    } else {
                        if (state == null) state = snapshot();
                        subscription.listener.accept(state);
                    }
                } catch (RuntimeException ex) {
                    if (failure == null) failure = ex;
                    else if (failure != ex) failure.addSuppressed(ex);
                }
            }
            if (failure != null) throw failure;
        } finally { busy = false; }
    }
}
