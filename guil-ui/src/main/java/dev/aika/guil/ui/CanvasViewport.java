package dev.aika.guil.ui;

/** A half-open rectangle in double-precision world coordinates. */
public record CanvasViewport(double left, double top, double right, double bottom) {
    /** Structural GCSS needs the full sibling list, even when nothing is visible. */
    public static final CanvasViewport ALL = new CanvasViewport(Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY,
        Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY);
    static final CanvasViewport EMPTY = new CanvasViewport(0, 0, 0, 0);

    public boolean isEmpty() { return left >= right || top >= bottom; }

    public boolean intersects(double x, double y, double width, double height) {
        return !isEmpty() && width > 0 && height > 0 && x < right && y < bottom && x + width > left && y + height > top;
    }
}
