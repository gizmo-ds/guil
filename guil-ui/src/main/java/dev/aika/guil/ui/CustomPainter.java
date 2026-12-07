package dev.aika.guil.ui;

/** Custom render callback for a {@link CustomNode} or themed control. */
@FunctionalInterface
public interface CustomPainter {
    void paint(PaintContext context);
}
