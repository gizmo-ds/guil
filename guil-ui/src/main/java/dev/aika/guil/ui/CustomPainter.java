package dev.aika.guil.ui;

import java.util.Objects;

/** Custom render callback for a {@link CustomNode} or themed control. Draw within the visible bounds. */
@FunctionalInterface
public interface CustomPainter {
    void paint(PaintContext context);

    /** Strictly clips to the current node or part's visible bounds, including any delegated drawing. */
    static CustomPainter clipped(CustomPainter painter) {
        Objects.requireNonNull(painter, "painter must not be null");
        return context -> {
            UiRect visible = context.visibleBounds();
            if (visible.isEmpty()) return;
            PaintCanvas canvas = context.canvas();
            canvas.pushClip(visible.left(), visible.top(), visible.right(), visible.bottom());
            try {
                painter.paint(context);
            } finally {
                canvas.popClip();
            }
        };
    }
}
