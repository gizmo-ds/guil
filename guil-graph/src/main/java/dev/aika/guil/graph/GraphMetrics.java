package dev.aika.guil.graph;

/** Immutable node layout dimensions in logical pixels. Custom painters retain the same layout space. */
public final class GraphMetrics {
    public static final GraphMetrics DEFAULT = builder().build();

    private final int nodeWidth, editorWidth, headerHeight, socketSize, toggleWidth, iconSize;
    private final int iconGap, rowGap, collapsedRowGap, columnGap, borderWidth, accentWidth;
    private final int headerPaddingX, headerPaddingY, portPaddingX, portPaddingY, socketInset;
    private final int collapsedPortPaddingY, parameterPaddingX, parameterPaddingY;

    private GraphMetrics(Builder b) {
        nodeWidth = positive(b.nodeWidth, "nodeWidth");
        editorWidth = positive(b.editorWidth, "editorWidth");
        headerHeight = positive(b.headerHeight, "headerHeight");
        socketSize = positive(b.socketSize, "socketSize");
        toggleWidth = positive(b.toggleWidth, "toggleWidth");
        iconSize = positive(b.iconSize, "iconSize");
        iconGap = nonNegative(b.iconGap, "iconGap");
        rowGap = nonNegative(b.rowGap, "rowGap");
        collapsedRowGap = nonNegative(b.collapsedRowGap, "collapsedRowGap");
        columnGap = nonNegative(b.columnGap, "columnGap");
        borderWidth = nonNegative(b.borderWidth, "borderWidth");
        accentWidth = nonNegative(b.accentWidth, "accentWidth");
        headerPaddingX = nonNegative(b.headerPaddingX, "headerPaddingX");
        headerPaddingY = nonNegative(b.headerPaddingY, "headerPaddingY");
        portPaddingX = nonNegative(b.portPaddingX, "portPaddingX");
        portPaddingY = nonNegative(b.portPaddingY, "portPaddingY");
        socketInset = nonNegative(b.socketInset, "socketInset");
        collapsedPortPaddingY = nonNegative(b.collapsedPortPaddingY, "collapsedPortPaddingY");
        parameterPaddingX = nonNegative(b.parameterPaddingX, "parameterPaddingX");
        parameterPaddingY = nonNegative(b.parameterPaddingY, "parameterPaddingY");
    }

    private static int positive(int value, String name) {
        if (value <= 0) throw new IllegalArgumentException(name + " must be positive");
        return value;
    }

    private static int nonNegative(int value, String name) {
        if (value < 0) throw new IllegalArgumentException(name + " must be non-negative");
        return value;
    }

    public static Builder builder() { return new Builder(); }
    public Builder toBuilder() { return new Builder(this); }

    public int nodeWidth() { return nodeWidth; }
    public int editorWidth() { return editorWidth; }
    /** Minimum height of the full header row. The title and icon may require more space. */
    public int headerHeight() { return headerHeight; }
    public int socketSize() { return socketSize; }
    public int toggleWidth() { return toggleWidth; }
    public int iconSize() { return iconSize; }
    public int iconGap() { return iconGap; }
    public int rowGap() { return rowGap; }
    public int collapsedRowGap() { return collapsedRowGap; }
    /** Horizontal space between items in a port or parameter row. */
    public int columnGap() { return columnGap; }
    /** Thickness of the card border and the divider above the parameters. */
    public int borderWidth() { return borderWidth; }
    /** Space reserved for the stripe on the left of the header. */
    public int accentWidth() { return accentWidth; }
    public int headerPaddingX() { return headerPaddingX; }
    public int headerPaddingY() { return headerPaddingY; }
    /** Padding on the side of a port row opposite its socket. */
    public int portPaddingX() { return portPaddingX; }
    public int portPaddingY() { return portPaddingY; }
    /** Padding between a socket and the inner edge of the card. */
    public int socketInset() { return socketInset; }
    public int collapsedPortPaddingY() { return collapsedPortPaddingY; }
    public int parameterPaddingX() { return parameterPaddingX; }
    public int parameterPaddingY() { return parameterPaddingY; }

    /** Sizes must be positive. Gaps, padding, insets and border widths may be zero. */
    public static final class Builder {
        private int nodeWidth = 212, editorWidth = 120, headerHeight = 24;
        private int socketSize = 16, toggleWidth = 24, iconSize = 16;
        private int iconGap = 4, rowGap = 4, collapsedRowGap = 1, columnGap = 4, borderWidth = 1, accentWidth = 3;
        private int headerPaddingX = 7, headerPaddingY = 4, portPaddingX = 8, portPaddingY = 5, socketInset = 2;
        private int collapsedPortPaddingY = 2, parameterPaddingX = 8, parameterPaddingY = 6;

        private Builder() { }

        private Builder(GraphMetrics m) {
            nodeWidth = m.nodeWidth;
            editorWidth = m.editorWidth;
            headerHeight = m.headerHeight;
            socketSize = m.socketSize;
            toggleWidth = m.toggleWidth;
            iconSize = m.iconSize;
            iconGap = m.iconGap;
            rowGap = m.rowGap;
            collapsedRowGap = m.collapsedRowGap;
            columnGap = m.columnGap;
            borderWidth = m.borderWidth;
            accentWidth = m.accentWidth;
            headerPaddingX = m.headerPaddingX;
            headerPaddingY = m.headerPaddingY;
            portPaddingX = m.portPaddingX;
            portPaddingY = m.portPaddingY;
            socketInset = m.socketInset;
            collapsedPortPaddingY = m.collapsedPortPaddingY;
            parameterPaddingX = m.parameterPaddingX;
            parameterPaddingY = m.parameterPaddingY;
        }

        public Builder nodeWidth(int value) { nodeWidth = value; return this; }
        public Builder editorWidth(int value) { editorWidth = value; return this; }
        public Builder headerHeight(int value) { headerHeight = value; return this; }
        public Builder socketSize(int value) { socketSize = value; return this; }
        public Builder toggleWidth(int value) { toggleWidth = value; return this; }
        public Builder iconSize(int value) { iconSize = value; return this; }
        public Builder iconGap(int value) { iconGap = value; return this; }
        public Builder rowGap(int value) { rowGap = value; return this; }
        public Builder collapsedRowGap(int value) { collapsedRowGap = value; return this; }
        public Builder columnGap(int value) { columnGap = value; return this; }
        public Builder borderWidth(int value) { borderWidth = value; return this; }
        public Builder accentWidth(int value) { accentWidth = value; return this; }
        public Builder headerPaddingX(int value) { headerPaddingX = value; return this; }
        public Builder headerPaddingY(int value) { headerPaddingY = value; return this; }
        public Builder portPaddingX(int value) { portPaddingX = value; return this; }
        public Builder portPaddingY(int value) { portPaddingY = value; return this; }
        public Builder socketInset(int value) { socketInset = value; return this; }
        public Builder collapsedPortPaddingY(int value) { collapsedPortPaddingY = value; return this; }
        public Builder parameterPaddingX(int value) { parameterPaddingX = value; return this; }
        public Builder parameterPaddingY(int value) { parameterPaddingY = value; return this; }

        public GraphMetrics build() { return new GraphMetrics(this); }
    }
}
