package dev.aika.guil.ui;

/** Scan converts rounded rectangles into disjoint fills with the same corner sampling as GCSS boxes. */
final class RoundedRect {
    private RoundedRect() { }

    static void fill(PaintCanvas canvas, UiRect bounds, double radius, int argb) {
        checkRadius(radius);
        if (bounds.isEmpty() || (argb >>> 24) == 0) return;
        BoxShape shape = BoxShape.rounded(bounds, radius);
        int arc = (int) Math.ceil(shape.uniformRadius());
        int middle = bounds.top() + arc;
        int end = Math.max(middle, bounds.bottom() - arc);
        for (int y = bounds.top(); y < middle && y < bounds.bottom(); y++) {
            rect(canvas, shape.left(y), y, shape.right(y), y + 1, argb);
        }
        rect(canvas, bounds.left(), middle, bounds.right(), end, argb);
        for (int y = end; y < bounds.bottom(); y++) {
            rect(canvas, shape.left(y), y, shape.right(y), y + 1, argb);
        }
    }

    static void stroke(PaintCanvas canvas, UiRect bounds, double radius, double width, int argb) {
        checkRadius(radius);
        if (!Double.isFinite(width) || width <= 0) throw new IllegalArgumentException("Invalid stroke width");
        if (bounds.isEmpty() || (argb >>> 24) == 0) return;
        long pen = Math.max(1, Math.round(width));
        if (pen >= Math.min(bounds.width(), bounds.height()) - pen) {
            fill(canvas, bounds, radius, argb);
            return;
        }
        int edge = (int) pen;
        BoxShape outer = BoxShape.rounded(bounds, radius);
        BoxShape inner = outer.inset(edge, edge, edge, edge);
        int arc = Math.max(edge, (int) Math.ceil(outer.uniformRadius()));
        int middle = bounds.top() + arc;
        int end = Math.max(middle, bounds.bottom() - arc);
        for (int y = bounds.top(); y < middle && y < bounds.bottom(); y++) strokeRow(canvas, outer, inner, y, argb);
        rect(canvas, bounds.left(), middle, bounds.left() + edge, end, argb);
        rect(canvas, bounds.right() - edge, middle, bounds.right(), end, argb);
        for (int y = end; y < bounds.bottom(); y++) strokeRow(canvas, outer, inner, y, argb);
    }

    private static void strokeRow(PaintCanvas canvas, BoxShape outer, BoxShape inner, int y, int argb) {
        if (inner.covers(y)) {
            rect(canvas, outer.left(y), y, inner.left(y), y + 1, argb);
            rect(canvas, inner.right(y), y, outer.right(y), y + 1, argb);
        } else rect(canvas, outer.left(y), y, outer.right(y), y + 1, argb);
    }

    private static void rect(PaintCanvas canvas, int left, int top, int right, int bottom, int argb) {
        if (left < right && top < bottom) canvas.fillRect(left, top, right, bottom, argb);
    }

    private static void checkRadius(double radius) {
        if (!Double.isFinite(radius) || radius < 0) throw new IllegalArgumentException("Invalid corner radius");
    }
}
