package dev.aika.guil.ui;

/**
 * A read-only GCSS gradient resolved for one background layer. All distances are in local logical pixels.
 * At logical pixel {@code (x, y)}, sample the stops at
 * {@code start() + (y - bounds().top()) * dy() + (x - bounds().left()) * dx()}.
 * For continuous coordinates, subtract another half pixel from each coordinate before projecting.
 * Interpolate in premultiplied alpha, extending the first and last colors beyond their stops.
 * At coincident stops the last color wins at the boundary.
 */
public final class LinearGradient {
    private final BoxGradient source;
    private final BoxShape shape;
    private final double dx, dy, start;
    private final double[] positions;
    private final int current;

    LinearGradient(BoxGradient source, BoxShape shape, double dx, double dy, double start, double[] positions, int current) {
        this.source = source;
        this.shape = shape;
        this.dx = dx;
        this.dy = dy;
        this.start = start;
        this.positions = positions;
        this.current = current;
    }

    /** The full local box, before clipping. */
    public UiRect bounds() { return shape.bounds(); }

    /** The fitted circular corner radius, or zero for a rectangle. */
    public double radius() { return shape.uniformRadius(); }

    /** Horizontal component of the unit direction, positive to the right. */
    public double dx() { return dx; }

    /** Vertical component of the unit direction, positive downwards. */
    public double dy() { return dy; }

    /** Distance at the center of the top-left logical pixel of the unclipped box. */
    public double start() { return start; }

    /** Number of color stops, at least two. */
    public int stopCount() { return positions.length; }

    /** Nondecreasing stop distance, possibly outside the box. */
    public double position(int index) { return positions[index]; }

    /** Straight ARGB with {@code currentColor} resolved, before canvas opacity. */
    public int color(int index) { return source.color(index, current); }

    void paint(PaintCanvas canvas, UiRect clip) {
        UiRect bounds = bounds();
        if (dy == 0 && !shape.rounded()) {
            for (int col = clip.left(); col < clip.right(); col++) {
                int color = sample(start + (col - bounds.left()) * dx);
                if ((color >>> 24) != 0) canvas.fillRect(col, clip.top(), col + 1, clip.bottom(), color);
            }
            return;
        }
        for (int row = clip.top(); row < clip.bottom(); row++) {
            int left = Math.max(clip.left(), shape.left(row));
            int right = Math.min(clip.right(), shape.right(row));
            if (left >= right) continue;
            double offset = start + (row - bounds.top()) * dy;
            int color = sample(offset + (left - bounds.left()) * dx);
            if (dx != 0) {
                for (int col = left + 1; col < right; col++) {
                    int next = sample(offset + (col - bounds.left()) * dx);
                    if (color == next) continue;
                    if ((color >>> 24) != 0) canvas.fillRect(left, row, col, row + 1, color);
                    left = col;
                    color = next;
                }
            }
            if ((color >>> 24) != 0) canvas.fillRect(left, row, right, row + 1, color);
        }
    }

    private int sample(double offset) {
        int index = 0;
        while (index < positions.length && positions[index] <= offset) index++;
        if (index == 0) return color(0);
        int a = color(index - 1);
        if (index == positions.length) return a;
        int b = color(index);
        if (a == b) return a;
        double t = (offset - positions[index - 1]) / (positions[index] - positions[index - 1]);
        return BoxGradient.interpolate(a, b, t);
    }
}
