package dev.aika.guil;

import java.util.Objects;

/**
 * Immutable snapshot of a node's computed layout geometry.
 *
 * @param order           paint order index
 * @param x               x-coordinate relative to the parent's border box (or viewport for root)
 * @param y               y-coordinate relative to the parent's border box (or viewport for root)
 * @param width           border-box width
 * @param height          border-box height
 * @param contentWidth    content width (for overflow/scroll regions)
 * @param contentHeight   content height (for overflow/scroll regions)
 * @param scrollbarWidth  reserved horizontal space for vertical scrollbar
 * @param scrollbarHeight reserved vertical space for horizontal scrollbar
 * @param padding         resolved padding edges
 * @param border          resolved border edges
 * @param margin          resolved margin edges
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
    /**
     * Validates non-null edge components.
     */
    public Layout {
        Objects.requireNonNull(padding, "padding must not be null");
        Objects.requireNonNull(border, "border must not be null");
        Objects.requireNonNull(margin, "margin must not be null");
    }

    /**
     * Returns the border-box rectangle relative to the parent's border box.
     *
     * @return relative border-box bounds
     */
    public Rect bounds() {
        return new Rect(x, y, width, height);
    }
}
