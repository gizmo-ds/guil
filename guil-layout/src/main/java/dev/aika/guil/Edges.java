package dev.aika.guil;

/** Resolved four-sided pixel edge widths ordered clockwise from {@code top}. */
public record Edges(float top, float right, float bottom, float left) {

    public static final Edges ZERO = new Edges(0.0f, 0.0f, 0.0f, 0.0f);

    public float horizontalSum() {
        return left + right;
    }

    public float verticalSum() {
        return top + bottom;
    }
}
