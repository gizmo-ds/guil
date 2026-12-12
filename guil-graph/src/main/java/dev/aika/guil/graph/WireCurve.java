package dev.aika.guil.graph;

import dev.aika.guil.ui.PaintContext;
import dev.aika.guil.ui.UiRect;

/** Samples a cubic with horizontal tangents in viewport space. */
final class WireCurve {
    private static final int STEPS = 32;
    private final double[] points = new double[(STEPS + 1) * 2];

    void draw(PaintContext ctx, double x0, double y0, double x1, double y1, double zoom, int color) {
        UiRect clip = ctx.visibleBounds();
        double extent = Math.max(32 * zoom, Math.abs(x1 - x0) * 0.5);
        double width = Math.max(1, 2 * zoom);
        if (Math.min(x0, x1) - extent > clip.right() + width || Math.max(x0, x1) + extent < clip.left() - width) return;
        // Y is monotone. Trim the offscreen ends before the fallback rasterizer scans rows.
        double top = clip.top() - width, bottom = clip.bottom() + width;
        double lastX = x0, lastY = y0;
        int count = 0;
        for (int i = 1; i <= STEPS; i++) {
            double t = (double) i / STEPS, u = 1 - t;
            double blend = t * t * (3 - 2 * t);
            double x = x0 + (x1 - x0) * blend + 3 * t * u * (u - t) * extent;
            double y = y0 + (y1 - y0) * blend;
            if (Math.max(lastY, y) >= top && Math.min(lastY, y) <= bottom) {
                if (count == 0) count = append(lastX, lastY, x, y, top, bottom, count);
                count = append(x, y, lastX, lastY, top, bottom, count);
            }
            lastX = x;
            lastY = y;
        }
        if (count >= 4) ctx.canvas().strokePolyline(points, count / 2, width, color);
    }

    private int append(double x, double y, double otherX, double otherY, double top, double bottom, int index) {
        double clipped = Math.max(top, Math.min(bottom, y));
        if (clipped != y) x += (otherX - x) * (clipped - y) / (otherY - y);
        points[index] = x;
        points[index + 1] = clipped;
        return index + 2;
    }
}
