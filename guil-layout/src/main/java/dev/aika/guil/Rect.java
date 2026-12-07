package dev.aika.guil;

import java.util.Objects;

/** Axis-aligned pixel rectangle {@code (x, y, width, height)}. */
public record Rect(float x, float y, float width, float height) {

    public static final Rect ZERO = new Rect(0.0f, 0.0f, 0.0f, 0.0f);

    public float left() {
        return x;
    }

    public float top() {
        return y;
    }

    public float right() {
        return x + width;
    }

    public float bottom() {
        return y + height;
    }

    /** Returns {@code true} when {@code width <= 0} or {@code height <= 0}. */
    public boolean isEmpty() {
        return width <= 0.0f || height <= 0.0f;
    }

    /** Half-open containment test over {@code [left, right) x [top, bottom)}; always {@code false} when empty. */
    public boolean contains(float px, float py) {
        return !isEmpty() && px >= x && px < right() && py >= y && py < bottom();
    }

    public boolean contains(double px, double py) {
        return !isEmpty() && px >= x && px < right() && py >= y && py < bottom();
    }

    /** Clamped intersection with {@code other} (dimensions are never negative). */
    public Rect intersect(Rect other) {
        Objects.requireNonNull(other, "other must not be null");
        float l = Math.max(left(), other.left());
        float t = Math.max(top(), other.top());
        float r = Math.min(right(), other.right());
        float b = Math.min(bottom(), other.bottom());
        return new Rect(l, t, Math.max(0.0f, r - l), Math.max(0.0f, b - t));
    }

    public Rect translate(float dx, float dy) {
        return new Rect(x + dx, y + dy, width, height);
    }
}
