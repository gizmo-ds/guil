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
    double opacity,
    boolean focusVisible
) { }
