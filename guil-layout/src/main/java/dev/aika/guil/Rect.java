package dev.aika.guil;

import java.util.Objects;

/**
 * Axis-aligned rectangle in pixel coordinates with origin {@code (x, y)} and extents {@code (width, height)}.
 *
 * @param x      left coordinate in pixels
 * @param y      top coordinate in pixels
 * @param width  width in pixels
 * @param height height in pixels
 */
public record Rect(float x, float y, float width, float height) {

    /**
     * An empty zero-sized rectangle at the origin.
     */
    public static final Rect ZERO = new Rect(0.0f, 0.0f, 0.0f, 0.0f);

    /**
     * Returns the left edge coordinate ({@code x}).
     *
     * @return left coordinate
     */
    public float left() {
        return x;
    }

    /**
     * Returns the top edge coordinate ({@code y}).
     *
     * @return top coordinate
     */
    public float top() {
        return y;
    }

    /**
     * Returns the right edge coordinate ({@code x + width}).
     *
     * @return right coordinate
     */
    public float right() {
        return x + width;
    }

    /**
     * Returns the bottom edge coordinate ({@code y + height}).
     *
     * @return bottom coordinate
     */
    public float bottom() {
        return y + height;
    }

    /**
     * Returns {@code true} if either {@code width} or {@code height} is non-positive.
     *
     * @return {@code true} when empty
     */
    public boolean isEmpty() {
        return width <= 0.0f || height <= 0.0f;
    }

    /**
     * Returns {@code true} if the point {@code (px, py)} lies inside the half-open bounds
     * {@code [left, right) x [top, bottom)}.
     *
     * @param px x coordinate
     * @param py y coordinate
     * @return {@code true} if contained
     */
    public boolean contains(float px, float py) {
        return !isEmpty() && px >= x && px < right() && py >= y && py < bottom();
    }

    /**
     * Returns {@code true} if the point {@code (px, py)} lies inside the half-open bounds
     * {@code [left, right) x [top, bottom)}.
     *
     * @param px x coordinate
     * @param py y coordinate
     * @return {@code true} if contained
     */
    public boolean contains(double px, double py) {
        return !isEmpty() && px >= x && px < right() && py >= y && py < bottom();
    }

    /**
     * Returns the intersection of this rectangle with {@code other}, clamping dimensions to non-negative values.
     *
     * @param other another rectangle
     * @return intersected rectangle
     */
    public Rect intersect(Rect other) {
        Objects.requireNonNull(other, "other must not be null");
        float l = Math.max(left(), other.left());
        float t = Math.max(top(), other.top());
        float r = Math.min(right(), other.right());
        float b = Math.min(bottom(), other.bottom());
        return new Rect(l, t, Math.max(0.0f, r - l), Math.max(0.0f, b - t));
    }

    /**
     * Returns this rectangle translated by {@code (dx, dy)}.
     *
     * @param dx horizontal offset
     * @param dy vertical offset
     * @return translated rectangle
     */
    public Rect translate(float dx, float dy) {
        return new Rect(x + dx, y + dy, width, height);
    }
}
