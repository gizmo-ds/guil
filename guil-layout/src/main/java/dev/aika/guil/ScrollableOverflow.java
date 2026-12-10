package dev.aika.guil;

/**
 * Scrollable overflow rectangle of a node, relative to its client area origin (the top-left of the
 * padding box, offset by the reserved scrollbar gutter on the inline axis for RTL).
 *
 * <p>Invariant: {@code left <= 0}, {@code top <= 0}, {@code right >= 0}, {@code bottom >= 0}. The
 * rectangle always covers the client area origin, so scrolling can never expose a gap above or
 * before the content.
 *
 * <p>{@code reversedX}/{@code reversedY} report whether the node's content flow runs in the
 * negative direction on that axis (e.g. {@code row-reverse}, {@code wrap-reverse}, or RTL). When an
 * axis is reversed the scroll origin sits at the opposite edge and the usable scroll range is the
 * {@code left}/{@code top} extent instead of {@code right}/{@code bottom}.
 */
public record ScrollableOverflow(
    float left,
    float top,
    float right,
    float bottom,
    boolean reversedX,
    boolean reversedY
) {

    public static final ScrollableOverflow ZERO = new ScrollableOverflow(0.0f, 0.0f, 0.0f, 0.0f, false, false);

    /** Overflow as a {@link Rect} with its origin at {@code (left, top)}. */
    public Rect rect() {
        return new Rect(left, top, right - left, bottom - top);
    }
}
