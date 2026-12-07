package dev.aika.guil;

/** Two-dimensional pixel dimensions. */
public record Size(float width, float height) {

    public static final Size ZERO = new Size(0.0f, 0.0f);
}
