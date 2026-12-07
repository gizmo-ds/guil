package dev.aika.guil.ui;

/** Per-node render state passed to a {@link CustomPainter}. */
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
