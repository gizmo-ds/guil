package dev.aika.guil.ui;

/** Custom render callback for {@link CustomNode} or themed control rendering (e.g. sprites, nine-slice). */
@FunctionalInterface
public interface CustomPainter {
    void paint(PaintContext context);
}
