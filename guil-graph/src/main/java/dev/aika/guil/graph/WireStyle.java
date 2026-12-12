package dev.aika.guil.graph;

import java.util.Objects;

/** Widths are in graph units. A null color inherits the port's ARGB color. */
public record WireStyle(WirePath path, double width, double outlineWidth, int outlineColor, Integer color) {
    public static final WireStyle DEFAULT = new WireStyle(WirePath.BEZIER, 2, 0, 0, null);

    public WireStyle {
        Objects.requireNonNull(path, "path");
        if (!Double.isFinite(width) || width <= 0) throw new IllegalArgumentException("Invalid wire width");
        if (!Double.isFinite(outlineWidth) || outlineWidth < 0) throw new IllegalArgumentException("Invalid outline width");
    }

    public static Builder builder() { return DEFAULT.toBuilder(); }
    public Builder toBuilder() { return new Builder(this); }

    public static final class Builder {
        private WirePath path;
        private double width, outlineWidth;
        private int outlineColor;
        private Integer color;

        private Builder(WireStyle style) {
            path = style.path;
            width = style.width;
            outline(style.outlineWidth, style.outlineColor);
            color = style.color;
        }

        public Builder path(WirePath path) { this.path = path; return this; }
        public Builder width(double width) { this.width = width; return this; }
        public Builder outline(double width, int color) {
            outlineWidth = width;
            outlineColor = color;
            return this;
        }
        public Builder color(Integer color) { this.color = color; return this; }
        public WireStyle build() { return new WireStyle(path, width, outlineWidth, outlineColor, color); }
    }
}
