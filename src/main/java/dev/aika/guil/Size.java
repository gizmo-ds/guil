package dev.aika.guil;

/**
 * A two-dimensional size with width and height in pixels.
 *
 * @param width  width in pixels
 * @param height height in pixels
 */
public record Size(float width, float height) {

    /**
     * A zero-sized {@code Size(0, 0)}.
     */
    public static final Size ZERO = new Size(0.0f, 0.0f);
}
