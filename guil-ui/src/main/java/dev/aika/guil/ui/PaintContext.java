package dev.aika.guil.ui;

/**
 * Per-node render state passed to a {@link CustomPainter}. Bounds, cursor coordinates, and
 * canvas drawing and clip coordinates share the node's untransformed coordinate space.
 */
public record PaintContext(
    PaintCanvas canvas,
    UiNode node,
    UiRect bounds,
    UiRect visibleBounds,
    boolean hovered,
    boolean focused,
    boolean pressed,
    boolean disabled,
    double mouseX,
    double mouseY,
    int textColor,
    boolean textShadow,
    long nanoTime,
    UiTheme theme
) {
    /** Compatibility constructor for callers using the original 12-component context. */
    public PaintContext(
        PaintCanvas canvas,
        UiNode node,
        UiRect bounds,
        UiRect visibleBounds,
        boolean hovered,
        boolean focused,
        boolean pressed,
        boolean disabled,
        double mouseX,
        double mouseY,
        int textColor,
        UiTheme theme
    ) {
        this(canvas, node, bounds, visibleBounds, hovered, focused, pressed, disabled,
            mouseX, mouseY, textColor, theme.textShadow(), 0L, theme);
    }
}
