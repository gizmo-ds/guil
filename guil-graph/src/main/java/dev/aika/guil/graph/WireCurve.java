package dev.aika.guil.graph;

import dev.aika.guil.ui.CanvasViewport;
import dev.aika.guil.ui.PaintCanvas;
import dev.aika.guil.ui.PaintContext;
import dev.aika.guil.ui.UiRect;

import java.util.Objects;

/** Reuses viewport-space route and clipped run buffers across wires. */
final class WireCurve implements WireRoute {
    private static final int STEPS = 32;
    private static final int MIN_EXTENT = 32, ELBOW = 16;
    private final double[] route = new double[(STEPS + 1) * 2];
    private final double[] run = new double[route.length];
    private int usedCoordinates;
    private double zoom;
    private double[] distances;
    private boolean measured;
    private double left, top, right, bottom;

    /** Conservative route envelope before mounting either socket. Allow the one-pixel
     * brush at minimum zoom, both outlines and rounding of the two card positions. */
    static boolean intersects(CanvasViewport area, Graph.Node a, Graph.Node b, double width, double height,
                              WireStyle style, double worldPixel) {
        if (area.isEmpty()) return false;
        double pad = Math.max(worldPixel, style.width()) + 2 * style.outlineWidth() + 2;
        boolean elbows = style.path() == WirePath.ORTHOGONAL;
        if (Math.min(a.y(), b.y()) - pad - (elbows ? ELBOW : 0) > area.bottom()
                || Math.max(a.y(), b.y()) + height + pad < area.top()) return false;
        double extent = elbows ? ELBOW : Math.max(MIN_EXTENT, (Math.abs(a.x() - b.x()) + width) * 0.5);
        return Math.min(a.x(), b.x()) - pad - extent <= area.right()
            && Math.max(a.x(), b.x()) + width + pad + extent >= area.left();
    }

    boolean draw(PaintContext ctx, double x0, double y0, double x1, double y1, double zoom, int color, WireStyle style) {
        UiRect clip = ctx.visibleBounds();
        double width = Math.max(1, style.width() * zoom);
        double outer = width + 2 * style.outlineWidth() * zoom;
        if (clip.isEmpty() || !(outer <= Integer.MAX_VALUE)) return false;
        // Polyline rounds the center and reserves the brush footprint on both sides.
        long size = Math.round(outer);
        double min = Integer.MIN_VALUE + size / 2;
        double max = Integer.MAX_VALUE - (size - size / 2);
        left = Math.max(min, clip.left() - outer);
        right = Math.min(max, clip.right() + outer);
        top = Math.max(min, clip.top() - outer);
        bottom = Math.min(max, clip.bottom() + outer);

        usedCoordinates = 0;
        this.zoom = zoom;
        measured = false;
        point(x0, y0);
        if (style.path() == WirePath.ORTHOGONAL) {
            elbows(x0, y0, x1, y1, ELBOW * zoom);
        } else {
            double extent = Math.max(MIN_EXTENT * zoom, Math.abs(x1 - x0) * 0.5);
            if (Math.min(x0, x1) - extent > right || Math.max(x0, x1) + extent < left
                    || Math.min(y0, y1) > bottom || Math.max(y0, y1) < top) return false;
            for (int i = 1; i < STEPS; i++) {
                double t = (double) i / STEPS, u = 1 - t;
                double blend = t * t * (3 - 2 * t);
                point(x0 + (x1 - x0) * blend + 3 * t * u * (u - t) * extent, y0 + (y1 - y0) * blend);
            }
        }
        point(x1, y1);
        if (outer > width) stroke(ctx.canvas(), outer, style.outlineColor());
        return stroke(ctx.canvas(), width, style.color() == null ? color : style.color());
    }

    private void point(double x, double y) {
        route[usedCoordinates++] = x;
        route[usedCoordinates++] = y;
    }

    @Override public int pointCount() { return usedCoordinates / 2; }
    @Override public double x(int index) { return route[2 * Objects.checkIndex(index, pointCount())]; }
    @Override public double y(int index) { return route[2 * Objects.checkIndex(index, pointCount()) + 1]; }
    @Override public double zoom() { return zoom; }

    @Override public double length() {
        if (!measured) {
            if (distances == null) distances = new double[STEPS + 1];
            for (int i = 1; i < pointCount(); i++) {
                distances[i] = distances[i - 1] + Math.hypot(x(i) - x(i - 1), y(i) - y(i - 1));
            }
            measured = true;
        }
        return distances[pointCount() - 1];
    }

    @Override public Point pointAt(double fraction) {
        if (!(fraction >= 0 && fraction <= 1)) throw new IllegalArgumentException("Fraction must be in [0, 1]");
        if (fraction == 1) return new Point(x(pointCount() - 1), y(pointCount() - 1));
        double distance = fraction * length();
        if (distance == 0) return new Point(x(0), y(0));
        int i = 1;
        while (distances[i] < distance) i++;
        double t = (distance - distances[i - 1]) / (distances[i] - distances[i - 1]);
        return new Point(x(i - 1) + (x(i) - x(i - 1)) * t, y(i - 1) + (y(i) - y(i - 1)) * t);
    }

    private void elbows(double x0, double y0, double x1, double y1, double gap) {
        if (x1 > x0) {
            double mid = (x0 + x1) * 0.5;
            point(mid, y0);
            point(mid, y1);
        } else {
            double mid = Math.abs(y1 - y0) >= 2 * gap ? (y0 + y1) * 0.5 : Math.min(y0, y1) - gap;
            point(x0 + gap, y0);
            point(x0 + gap, mid);
            point(x1 - gap, mid);
            point(x1 - gap, y1);
        }
    }

    private boolean stroke(PaintCanvas canvas, double width, int color) {
        boolean drawn = false;
        int used = 0;
        for (int i = 2; i < usedCoordinates; i += 2) {
            double x = route[i - 2], y = route[i - 1], endX = route[i], endY = route[i + 1];
            if (Math.min(x, endX) > right || Math.max(x, endX) < left) continue;
            if (x < left || x > right) {
                double edge = x < left ? left : right;
                y += (endY - y) * ((edge - x) / (endX - x));
                x = edge;
            }
            if (endX < left || endX > right) {
                double edge = endX < left ? left : right;
                endY = y + (endY - y) * ((edge - x) / (endX - x));
                endX = edge;
            }
            if (Math.min(y, endY) > bottom || Math.max(y, endY) < top) continue;
            if (y < top || y > bottom) {
                double edge = y < top ? top : bottom;
                x += (endX - x) * ((edge - y) / (endY - y));
                y = edge;
            }
            if (endY < top || endY > bottom) {
                double edge = endY < top ? top : bottom;
                endX = x + (endX - x) * ((edge - y) / (endY - y));
                endY = edge;
            }
            // A clipped exit ends this run even if the next segment re-enters the viewport.
            if (used == 0) {
                run[used++] = x;
                run[used++] = y;
            }
            run[used++] = endX;
            run[used++] = endY;
            if (endX != route[i] || endY != route[i + 1]) {
                canvas.strokePolyline(run, used / 2, width, color);
                drawn = true;
                used = 0;
            }
        }
        if (used > 0) canvas.strokePolyline(run, used / 2, width, color);
        return drawn || used > 0;
    }
}
