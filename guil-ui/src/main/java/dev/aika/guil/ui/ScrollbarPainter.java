package dev.aika.guil.ui;

/**
 * Custom render callback for a {@link ScrollView} or {@link TextArea} scrollbar.
 *
 * <p>The track and thumb rectangles are supplied in the owner's untransformed local
 * coordinate space, exactly as the default track/thumb fills use them. When the host canvas
 * supports transforms the runtime maps the painter's clip and drawing through the node's
 * visual geometry, so a themed scrollbar follows translation and scaling without the painter
 * compensating for them.
 */
@FunctionalInterface
public interface ScrollbarPainter {
    /**
     * Draws one scrollbar for an overflowing axis.
     *
     * @param context paint context of the owning {@link ScrollView} or {@link TextArea}
     * @param vertical {@code true} for the vertical bar, {@code false} for the horizontal bar
     * @param track full track rectangle in local coordinates
     * @param thumb draggable thumb rectangle in local coordinates, contained in {@code track}
     */
    void paint(PaintContext context, boolean vertical, UiRect track, UiRect thumb);
}
