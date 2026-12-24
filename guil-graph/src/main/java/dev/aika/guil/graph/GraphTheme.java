package dev.aika.guil.graph;

import java.util.Objects;

/**
 * Immutable appearance of a graph view. By default surfaces are unstyled and text inherits
 * its color. Embedded controls and menus still use their own UI theme. Painters may be shared
 * across mounts and must not change the graph.
 */
public final class GraphTheme {
    public static final GraphTheme DEFAULT = builder().build();

    /** Translation in viewport units. World (0, 0) maps to the canvas top left plus this translation. */
    public record Viewport(double panX, double panY, double zoom) { }

    @FunctionalInterface
    public interface CanvasPainter {
        void paint(GraphPaintContext context, Viewport view);
    }

    @FunctionalInterface
    public interface NodePainter {
        void paint(GraphPaintContext context, Graph.Node node, boolean collapsed);
    }

    @FunctionalInterface
    public interface PortPainter {
        void paint(GraphPaintContext context, Graph.Node node, NodeType.Port port, boolean connected);
    }

    @FunctionalInterface
    public interface WireDecorator {
        /** The context and route are borrowed for this call only. */
        void paint(GraphPaintContext context, Graph.Edge edge, WireRoute route);
    }

    private final CanvasPainter canvas;
    private final NodePainter node, header, parameters, toggle;
    private final PortPainter port;
    private final WireDecorator wireDecorator;
    private final Integer titleColor, labelColor;
    private final Boolean textShadow;
    private final GraphMetrics metrics;
    private final WireStyle wire, previewWire;

    private GraphTheme(Builder b) {
        canvas = b.canvas;
        node = b.node;
        header = b.header;
        parameters = b.parameters;
        toggle = b.toggle;
        port = b.port;
        wireDecorator = b.wireDecorator;
        titleColor = b.titleColor;
        labelColor = b.labelColor;
        textShadow = b.textShadow;
        metrics = b.metrics;
        wire = b.wire;
        previewWire = b.previewWire;
    }

    public static Builder builder() { return new Builder(); }
    public Builder toBuilder() { return new Builder(this); }

    public CanvasPainter canvasPainter() { return canvas; }
    public NodePainter nodePainter() { return node; }
    public NodePainter headerPainter() { return header; }
    public NodePainter parametersPainter() { return parameters; }
    public NodePainter togglePainter() { return toggle; }
    public PortPainter portPainter() { return port; }
    public WireDecorator wireDecorator() { return wireDecorator; }
    /** Null inherits the enclosing text color. */
    public Integer titleColor() { return titleColor; }
    /** Null inherits the enclosing text color. */
    public Integer labelColor() { return labelColor; }
    /** Null inherits the enclosing text shadow. */
    public Boolean textShadow() { return textShadow; }
    public GraphMetrics metrics() { return metrics; }
    public WireStyle wire() { return wire; }
    public WireStyle previewWire() { return previewWire == null ? wire : previewWire; }

    public static final class Builder {
        private CanvasPainter canvas;
        private NodePainter node, header, parameters, toggle;
        private PortPainter port;
        private WireDecorator wireDecorator;
        private Integer titleColor, labelColor;
        private Boolean textShadow;
        private GraphMetrics metrics = GraphMetrics.DEFAULT;
        private WireStyle wire = WireStyle.DEFAULT, previewWire;

        private Builder() { }

        private Builder(GraphTheme theme) {
            canvas = theme.canvas;
            node = theme.node;
            header = theme.header;
            parameters = theme.parameters;
            toggle = theme.toggle;
            port = theme.port;
            wireDecorator = theme.wireDecorator;
            titleColor = theme.titleColor;
            labelColor = theme.labelColor;
            textShadow = theme.textShadow;
            metrics = theme.metrics;
            wire = theme.wire;
            previewWire = theme.previewWire;
        }

        /** Paints the canvas underneath all wires. */
        public Builder canvasPainter(CanvasPainter painter) { canvas = painter; return this; }
        /** Replaces the card background and border. */
        public Builder nodePainter(NodePainter painter) { node = painter; return this; }
        /** Paints the full title row including the area beneath the toggle. */
        public Builder headerPainter(NodePainter painter) { header = painter; return this; }
        /** Replaces the independent parameter section's fill and separator. */
        public Builder parametersPainter(NodePainter painter) { parameters = painter; return this; }
        /** Replaces the entire disclosure button, including its arrow and focus indication. */
        public Builder togglePainter(NodePainter painter) { toggle = painter; return this; }
        /** Paints sockets without an explicit {@link NodeType.PortType#painter()}. */
        public Builder portPainter(PortPainter painter) { port = painter; return this; }
        /** Paints once immediately after each drawn edge, below cards. Excludes drag previews. */
        public Builder wireDecorator(WireDecorator decorator) { wireDecorator = decorator; return this; }
        /** Pass null to inherit the title color. */
        public Builder titleColor(Integer argb) { titleColor = argb; return this; }
        /** Pass null to inherit the label color. */
        public Builder labelColor(Integer argb) { labelColor = argb; return this; }
        /** Pass null to inherit the text shadow, or false to disable it. */
        public Builder textShadow(Boolean shadow) { textShadow = shadow; return this; }
        public Builder metrics(GraphMetrics metrics) { this.metrics = Objects.requireNonNull(metrics); return this; }
        public Builder wire(WireStyle style) { wire = Objects.requireNonNull(style); return this; }
        /** Pass null to follow the normal wire style again. */
        public Builder previewWire(WireStyle style) { previewWire = style; return this; }
        public GraphTheme build() { return new GraphTheme(this); }
    }
}
