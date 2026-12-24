package dev.aika.guil.ui;

/** Scan converts concentric disks into disjoint horizontal spans. */
final class Circle {
    private Circle() { }

    static void fill(PaintCanvas canvas, double cx, double cy, double inner, double outer, int argb) {
        if (!(inner >= 0 && inner <= outer
                && cx - outer >= Integer.MIN_VALUE && cx + outer <= Integer.MAX_VALUE
                && cy - outer >= Integer.MIN_VALUE && cy + outer <= Integer.MAX_VALUE)) {
            throw new IllegalArgumentException("Invalid radii or circle outside integer canvas range");
        }
        if (inner == outer || (argb >>> 24) == 0) return;

        int bottom = (int) Math.ceil(cy + outer);
        for (int y = (int) Math.floor(cy - outer); y < bottom; y++) {
            double dy = Math.abs(y + .5 - cy);
            if (dy >= outer) continue;
            double extent = halfWidth(outer, dy);
            int left = left(cx, extent);
            int right = right(cx, extent);
            if (left >= right) continue;
            if (dy < inner) {
                double hole = halfWidth(inner, dy);
                int holeLeft = left(cx, hole);
                int holeRight = right(cx, hole);
                if (holeLeft < holeRight) {
                    if (left < holeLeft) canvas.fillRect(left, y, holeLeft, y + 1, argb);
                    if (holeRight < right) canvas.fillRect(holeRight, y, right, y + 1, argb);
                    continue;
                }
            }
            canvas.fillRect(left, y, right, y + 1, argb);
        }
    }

    private static double halfWidth(double radius, double dy) {
        return dy == 0 ? radius : Math.sqrt((radius - dy) * (radius + dy));
    }

    // Compare in center-relative coordinates so rounding cx +/- extent cannot move a boundary pixel.
    private static int left(double cx, double extent) {
        int x = (int) Math.floor(cx - extent);
        return cx - (x + .5) >= extent ? x + 1 : x;
    }

    private static int right(double cx, double extent) {
        int x = (int) Math.ceil(cx + extent);
        return x - .5 - cx >= extent ? x - 1 : x;
    }
}
