package dev.aika.guil.ui;

/**
 * Context passed to a {@link CustomPainter} when painting a {@link CustomNode} or themed control.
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
    UiTheme theme
) { }
