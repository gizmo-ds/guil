package dev.aika.guil.ui;

/**
 * Per-node render state passed to a {@link CustomPainter}. Bounds, cursor coordinates, and
 * canvas drawing and clip coordinates share the node's untransformed coordinate space.
 * The opacity is the product of the node's and ancestors' visual opacities. The canvas
 * drawing methods already apply it. Native drawing through {@link PaintCanvas#unwrap(Class)}
 * should apply it only when the backend does not already apply it via a layer or transform.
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
) {
    public ComputedStyle computedStyle() { return node.computedStyle(); }

    /** Current frame, including transitions. The canvas already applies node transforms and opacity. */
    public Visual visual() { return node.visuals == null ? Visual.EMPTY : node.visuals.displayed; }

    public Integer backgroundColor() { return node.paintedBackground(this); }

    public void paintCssBox() {
        CssBox.paint(this, node.style(), bounds, visibleBounds, backgroundColor());
    }

    public void paintCssBox(StylePart part, UiRect area) {
        UiNode owner = part.owner();
        if (owner != node) throw new IllegalArgumentException("Part belongs to another node");
        ControlPart.paint(this, owner, part.key, part.style(), area, 0);
    }
}
