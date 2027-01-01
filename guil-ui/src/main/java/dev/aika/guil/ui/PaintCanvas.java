package dev.aika.guil.ui;

/** Drawing primitives in logical coordinates supplied by a host. */
public interface PaintCanvas {
    /** Returns this canvas as a host-specific backend when it implements the requested type. */
    default <T> T unwrap(Class<T> type) {
        return type.isInstance(this) ? type.cast(this) : null;
    }

    void fillRect(int left, int top, int right, int bottom, int argb);

    /**
     * Fills the local bounds with {@code baseArgb}, then paints alternating squares of
     * {@code tileArgb} over that base, starting at the top left. Clipping does not shift
     * the pattern. Partial squares stop at the right and bottom edges.
     * @throws IllegalArgumentException if {@code tileSize} is not positive
     */
    default void fillCheckerboard(UiRect bounds, int tileSize, int baseArgb, int tileArgb) {
        if (tileSize <= 0) throw new IllegalArgumentException("tileSize must be positive");
        if (bounds.isEmpty()) return;
        if ((baseArgb >>> 24) != 0) fillRect(bounds.left(), bounds.top(), bounds.right(), bounds.bottom(), baseArgb);
        if ((tileArgb >>> 24) == 0) return;
        int offset = 0;
        for (long y = bounds.top(); y < bounds.bottom(); y += tileSize) {
            int bottom = (int) Math.min(y + tileSize, bounds.bottom());
            for (long x = (long) bounds.left() + offset; x < bounds.right(); x += 2L * tileSize) {
                fillRect((int) x, (int) y, (int) Math.min(x + tileSize, bounds.right()), bottom, tileArgb);
            }
            offset = tileSize - offset;
        }
    }

    /**
     * Fills a rectangle with a premultiplied-alpha gradient from left to right when horizontal,
     * or top to bottom otherwise. The first and last logical columns or rows use the endpoint
     * colors; a single column or row uses the start color. Empty bounds draw nothing.
     */
    default void fillGradientRect(int left, int top, int right, int bottom,
                                  int startColor, int endColor, boolean horizontal) {
        if (left >= right || top >= bottom) return;
        int first = horizontal ? left : top;
        int limit = horizontal ? right : bottom;
        if (startColor == endColor || limit == first + 1) {
            if ((startColor >>> 24) != 0) fillRect(left, top, right, bottom, startColor);
            return;
        }
        double span = (double) limit - first - 1;
        for (int i = first; i < limit; i++) {
            int color = BoxGradient.interpolate(startColor, endColor, ((double) i - first) / span);
            if ((color >>> 24) == 0) continue;
            if (horizontal) fillRect(i, top, i + 1, bottom, color);
            else fillRect(left, i, right, i + 1, color);
        }
    }

    /**
     * Paints one GCSS {@code linear-gradient} layer inside its local bounds and corner radius.
     * The local {@code clip} restricts drawing without changing the gradient's coordinates.
     * Hosts may accelerate supported layers and call the default implementation for the rest.
     * Unequal or elliptical corners use the software rasterizer directly. This hook is independent
     * of {@link #fillGradientRect}, whose endpoint colors are sampled at the first and last pixels.
     */
    default void fillLinearGradient(UiRect clip, LinearGradient gradient) {
        gradient.paint(this, gradient.bounds().intersect(clip));
    }

    /**
     * Paints one GCSS {@code box-shadow} layer within the local {@code clip}. An outer shadow
     * can extend beyond {@link BoxShadow#bounds()} but must leave the unshifted rounded box
     * clear even under a translucent background. An inset shadow stays inside the inner box.
     * Unequal or elliptical corners use the software rasterizer directly. Hosts may call
     * the default implementation for any layer they cannot accelerate.
     */
    default void fillBoxShadow(UiRect clip, BoxShadow shadow) {
        shadow.paint(this, clip);
    }

    /** Fills a disk, equivalent to {@link #fillRing} with an inner radius of zero. */
    default void fillCircle(double cx, double cy, double radius, int argb) {
        fillRing(cx, cy, 0, radius, argb);
    }

    /**
     * Fills a ring in local coordinates without painting its hole. Equal radii draw nothing.
     * The rectangle fallback covers logical pixel centers at distances in
     * {@code [innerRadius, outerRadius)} exactly once. Hosts may override for native antialiasing.
     * @throws IllegalArgumentException if any value is non-finite, the radii do not satisfy
     *         {@code 0 <= innerRadius <= outerRadius}, or the bounds exceed the integer canvas range
     */
    default void fillRing(double cx, double cy, double innerRadius, double outerRadius, int argb) {
        Circle.fill(this, cx, cy, innerRadius, outerRadius, argb);
    }

    /**
     * Fills a rectangle with four equal circular corners in local coordinates. The radius is
     * reduced to half the shorter side when it does not fit. Empty bounds draw nothing.
     * The rectangle fallback covers each logical pixel at most once. Hosts may override for
     * native antialiasing. GCSS boxes with a solid background and equal circular corners use this method.
     * @throws IllegalArgumentException if the radius is negative or non-finite
     */
    default void fillRoundedRect(int left, int top, int right, int bottom, double radius, int argb) {
        RoundedRect.fill(this, new UiRect(left, top, right, bottom), radius, argb);
    }

    /**
     * Strokes the inside edge of {@link #fillRoundedRect the same shape} without painting its hole.
     * {@code radius} is the outer radius. The inner radius is {@code max(0, radius - width)}, using
     * the reduced radius. A stroke too wide to leave a hole fills the shape.
     * The rectangle fallback rounds the width to logical pixels, at least one, and covers each
     * pixel at most once. Hosts may override this for native strokes. GCSS borders and outlines
     * with equal circular corners and one solid color and width use this method.
     * @throws IllegalArgumentException if the radius is negative or non-finite, or the width is
     *         non-finite or not positive
     */
    default void strokeRoundedRect(int left, int top, int right, int bottom, double radius, double width, int argb) {
        RoundedRect.stroke(this, new UiRect(left, top, right, bottom), radius, width, argb);
    }

    /**
     * Strokes the first {@code pointCount} interleaved x/y pairs in local coordinates.
     * Coordinates must be finite and width finite and positive. Fewer than two points draw nothing.
     * The rectangle fallback rounds to logical pixels and uses a square brush at least one pixel wide.
     * Hosts may override this for native strokes. The array is borrowed for this call only.
     */
    default void strokePolyline(double[] xy, int pointCount, double width, int argb) {
        Polyline.stroke(this, xy, pointCount, width, argb);
    }

    /** Draws text without a shadow. */
    default void drawText(String text, int x, int y, int argb) {
        drawText(text, x, y, argb, false);
    }

    /** Draws text with an optional host-native shadow. */
    void drawText(String text, int x, int y, int argb, boolean shadow);

    /** Draws a styled span without a shadow. */
    default void drawSpan(TextSpan span, int x, int y, int fallbackArgb) {
        drawSpan(span, x, y, fallbackArgb, false);
    }

    /**
     * Draws a single styled {@link TextSpan}. Hosts supporting bold/italic/underline/strikethrough
     * can override this method. The default implementation passes the resolved color and shadow
     * to {@link #drawText(String, int, int, int, boolean)}.
     */
    default void drawSpan(TextSpan span, int x, int y, int fallbackArgb, boolean shadow) {
        drawText(span.text(), x, y, span.color() != null ? span.color() : fallbackArgb, shadow);
    }

    void pushClip(int left, int top, int right, int bottom);

    void popClip();

    /** Enters an overlay or tooltip layer. The index runs from one to {@code count}, back to front. */
    default void pushLayer(int index, int count) { }

    /** Leaves the current overlay or tooltip layer. */
    default void popLayer() { }

    /**
     * Selects children to wrap with {@link #paintSubtree}. The runtime asks before entering
     * each child, even if its opacity will skip drawing. Scene and overlay roots are excluded.
     */
    default boolean interceptsSubtree(UiNode node) { return false; }

    /**
     * Wraps the selected node's own painting, descendants and foreground. The parent's clip
     * and transform are active. The node's local transform is applied inside {@code paint}.
     * Call {@code paint.run()} exactly once, synchronously, and restore any host state in
     * a {@code finally} block. Descendants can trigger nested calls. Host effects here do
     * not affect layout or hit testing.
     */
    default void paintSubtree(UiNode node, Runnable paint) { paint.run(); }

    /**
     * Whether this backend can composite a subtree as a single translucent image. Without
     * layers, opacity is applied per primitive, via transforms or the runtime's ARGB fallback.
     */
    default boolean supportsOpacityLayers() { return false; }

    /**
     * Starts a transparent group for the node, its descendants and foreground, preserving
     * the current transform and viewport clip. Groups can nest. The runtime calls this only
     * when {@link #supportsOpacityLayers()} is true and {@code 0 < opacity < 1}.
     */
    default void pushOpacityLayer(double opacity) { throw new UnsupportedOperationException(); }

    /** Composites the group once at its requested opacity and restores the parent drawing state. */
    default void popOpacityLayer() { throw new UnsupportedOperationException(); }

    /**
     * Whether this backend supports translation, uniform scaling and cumulative opacity.
     * Without this support, geometry transforms are skipped. Layout-aware text scaling
     * requires this support because the glyphs must match the measured size.
     */
    default boolean supportsTransforms() { return false; }

    /**
     * Pushes a local transform and multiplies the current opacity. Apply scale to drawing coordinates
     * before translation, then apply the parent transform. Backend clip coordinates remain in viewport space.
     */
    default void pushTransform(double translateX, double translateY, double scale, double opacity) { }

    /** Restores the transform and opacity before the last {@link #pushTransform} call. */
    default void popTransform() { }
}
