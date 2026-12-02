package dev.aika.guil;

/**
 * Four-sided edge values ordered clockwise starting from the top.
 *
 * @param top    top edge in pixels
 * @param right  right edge in pixels
 * @param bottom bottom edge in pixels
 * @param left   left edge in pixels
 */
public record Edges(float top, float right, float bottom, float left) {

    /**
     * Zero edges on all four sides.
     */
    public static final Edges ZERO = new Edges(0.0f, 0.0f, 0.0f, 0.0f);

    /**
     * Returns the sum of horizontal edges ({@code left + right}).
     *
     * @return horizontal sum
     */
    public float horizontalSum() {
        return left + right;
    }

    /**
     * Returns the sum of vertical edges ({@code top + bottom}).
     *
     * @return vertical sum
     */
    public float verticalSum() {
        return top + bottom;
    }
}
