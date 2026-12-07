package dev.aika.guil;

import java.util.Objects;

/**
 * Immutable snapshot of a node's computed border-box geometry ({@code x}, {@code y} relative to its parent's
 * border box, or root origin), scrollable {@code contentWidth}/{@code contentHeight}, reserved scrollbar gutters,
 * and resolved box edges.
 */
public record Layout(
    int order,
    float x,
    float y,
    float width,
    float height,
    float contentWidth,
    float contentHeight,
    float scrollbarWidth,
    float scrollbarHeight,
    Edges padding,
    Edges border,
    Edges margin
) {
    public Layout {
        Objects.requireNonNull(padding, "padding must not be null");
        Objects.requireNonNull(border, "border must not be null");
        Objects.requireNonNull(margin, "margin must not be null");
    }

    /** Parent-relative border-box bounds {@code (x, y, width, height)}. */
    public Rect bounds() {
        return new Rect(x, y, width, height);
    }
}
