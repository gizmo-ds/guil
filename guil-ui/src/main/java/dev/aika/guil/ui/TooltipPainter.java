package dev.aika.guil.ui;

/** Draws a host tooltip above the UI using the host's cursor coordinates and placement. */
@FunctionalInterface
public interface TooltipPainter {
    void paint(PaintCanvas canvas, int mouseX, int mouseY);
}
