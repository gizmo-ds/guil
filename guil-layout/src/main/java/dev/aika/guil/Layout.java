package dev.aika.guil;

import java.util.Objects;

/**
 * Immutable snapshot of a node's computed border-box geometry ({@code x}, {@code y} relative to its parent's
 * border box, or root origin), scrollable {@code contentWidth}/{@code contentHeight}, reserved scrollbar gutters,
 * resolved box edges, and the {@link ScrollableOverflow} rectangle.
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
    Edges margin,
    ScrollableOverflow scrollableOverflow
) {
    public Layout {
        Objects.requireNonNull(padding, "padding must not be null");
        Objects.requireNonNull(border, "border must not be null");
        Objects.requireNonNull(margin, "margin must not be null");
        Objects.requireNonNull(scrollableOverflow, "scrollableOverflow must not be null");
    }

    /** Creates a layout with an empty {@link ScrollableOverflow#ZERO scrollable overflow}. */
    public Layout(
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
        this(order, x, y, width, height, contentWidth, contentHeight, scrollbarWidth, scrollbarHeight,
            padding, border, margin, ScrollableOverflow.ZERO);
    }

    /** Magnitude of the reachable horizontal scroll range in pixels. */
    public float scrollWidth() {
        return scrollableOverflow.reversedX()
            ? Math.max(0f, -scrollableOverflow.left())
            : Math.max(0f, scrollableOverflow.right() - Math.max(0f, width - border.horizontalSum() - scrollbarWidth));
    }

    /** Magnitude of the reachable vertical scroll range in pixels. */
    public float scrollHeight() {
        return scrollableOverflow.reversedY()
            ? Math.max(0f, -scrollableOverflow.top())
            : Math.max(0f, scrollableOverflow.bottom() - Math.max(0f, height - border.verticalSum() - scrollbarHeight));
    }

    /** Parent-relative border-box bounds {@code (x, y, width, height)}. */
    public Rect bounds() {
        return new Rect(x, y, width, height);
    }
}
