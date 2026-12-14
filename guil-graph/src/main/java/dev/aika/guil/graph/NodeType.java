package dev.aika.guil.graph;

import dev.aika.guil.ui.CustomPainter;
import dev.aika.guil.ui.Element;
import dev.aika.guil.ui.PaintContext;
import dev.aika.guil.ui.State;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Function;

/** Reusable node declaration. Port and parameter IDs are local to this type. */
public final class NodeType {
    /** PORTS keeps sockets interactive. TITLE_ONLY routes existing wires to the card edges. */
    public enum CollapseMode { PORTS, TITLE_ONLY }

    public record PortType(String id, int color, CustomPainter painter) {
        public PortType { checkId(id); }
        public PortType(String id, int color) { this(id, color, null); }
    }

    /** Values should be immutable. Reuse the declared instance as the key for {@link Graph.Node#value} and {@link Graph#set}; each mounted editor gets its own state backed by the graph. */
    public record Parameter<T>(String id, T initial, Function<State<T>, Element> editor) {
        public Parameter {
            checkId(id);
            Objects.requireNonNull(initial);
            Objects.requireNonNull(editor);
        }
    }

    public record Port(String id, String label, boolean input, PortType type, Parameter<?> local) {
        public Port {
            checkId(id);
            Objects.requireNonNull(label);
            Objects.requireNonNull(type);
        }
    }

    private final String id, title;
    private final int color;
    private final BiConsumer<Graph.Node, PaintContext> icon;
    private final CollapseMode collapseMode;
    private final List<Port> ports;
    private final List<Parameter<?>> parameters;

    private NodeType(Builder b) {
        id = b.id;
        title = b.title;
        color = b.color;
        icon = b.icon;
        collapseMode = b.collapseMode;
        ports = List.copyOf(b.ports.values());
        parameters = List.copyOf(b.parameters.values());
    }

    public String id() { return id; }
    public String title() { return title; }
    public int color() { return color; }
    /** The header icon painter, or null when the title has no icon. */
    public BiConsumer<Graph.Node, PaintContext> icon() { return icon; }
    public CollapseMode collapseMode() { return collapseMode; }
    public List<Port> ports() { return ports; }
    public List<Parameter<?>> parameters() { return parameters; }
    public Port port(String id) {
        return ports.stream().filter(p -> p.id().equals(id)).findFirst().orElse(null);
    }

    private static void checkId(String id) {
        if (id.isBlank()) throw new IllegalArgumentException("Blank ID");
    }

    public static Builder builder(String id) { return new Builder(id); }

    public static final class Builder {
        private final String id;
        private String title;
        private int color = 0xFF50B8DA;
        private BiConsumer<Graph.Node, PaintContext> icon;
        private CollapseMode collapseMode = CollapseMode.PORTS;
        private final Map<String, Port> ports = new LinkedHashMap<>();
        private final Map<String, Parameter<?>> parameters = new LinkedHashMap<>();

        private Builder(String id) {
            checkId(id);
            this.title = this.id = id;
        }

        public Builder title(String title) { this.title = Objects.requireNonNull(title); return this; }
        public Builder color(int color) { this.color = color; return this; }

        /** Paints a shared icon in a clipped slot before the title (16 by 16 by default). */
        public Builder icon(CustomPainter painter) {
            Objects.requireNonNull(painter);
            return icon((node, context) -> painter.paint(context));
        }

        /** Paints the same slot with the current node snapshot on each frame. */
        public Builder icon(BiConsumer<Graph.Node, PaintContext> painter) {
            icon = Objects.requireNonNull(painter);
            return this;
        }

        /** Sets what remains visible after collapsing. Defaults to {@link CollapseMode#PORTS}. */
        public Builder collapseMode(CollapseMode mode) { collapseMode = Objects.requireNonNull(mode); return this; }
        public Builder input(String id, PortType type) { return input(id, id, type, null); }
        public Builder input(String id, String label, PortType type, Parameter<?> local) {
            return port(new Port(id, label, true, type, local));
        }
        public Builder output(String id, PortType type) { return output(id, id, type); }
        public Builder output(String id, String label, PortType type) {
            return port(new Port(id, label, false, type, null));
        }
        private Builder port(Port port) {
            if (ports.containsKey(port.id())) throw new IllegalArgumentException("Duplicate port: " + port.id());
            if (port.local() != null) parameter(port.local());
            ports.put(port.id(), port);
            return this;
        }
        public Builder parameter(Parameter<?> parameter) {
            if (parameters.putIfAbsent(parameter.id(), parameter) != null) {
                throw new IllegalArgumentException("Duplicate parameter: " + parameter.id());
            }
            return this;
        }
        public NodeType build() { return new NodeType(this); }
    }
}
