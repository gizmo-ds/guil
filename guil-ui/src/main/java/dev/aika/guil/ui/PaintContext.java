package dev.aika.guil.ui;

/**
 * Per-node render state passed to a {@link CustomPainter}. Bounds, cursor coordinates, and
 * canvas drawing and clip coordinates share the node's untransformed coordinate space.
 * The opacity is the product of the node's and ancestors' visual opacities, or {@code 1.0}
 * when the canvas does not support transforms. Use it for native drawing through
 * {@link PaintCanvas#unwrap(Class)}. The canvas drawing methods already apply it.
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
    UiTheme theme,
    double opacity
) {
    /** Creates a context with full opacity. */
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
        boolean textShadow,
        long nanoTime,
        UiTheme theme
    ) {
        this(canvas, node, bounds, visibleBounds, hovered, focused, pressed, disabled,
            mouseX, mouseY, textColor, textShadow, nanoTime, theme, 1.0);
    }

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
