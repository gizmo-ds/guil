package dev.aika.guil.ui;

/**
 * One resolved GCSS shadow layer, in local logical pixels. The mask stays fixed while the
 * shadow moves: outer shadows exclude the entire mask, inset shadows draw only inside it.
 */
public final class BoxShadow {
    private final BoxShape mask;
    private final GcssBox.Shadow layer;
    private final int color;

    BoxShadow(BoxShape mask, GcssBox.Shadow layer, int color) {
        this.mask = mask;
        this.layer = layer;
        this.color = color;
    }

    /** Unshifted border box for outer shadows, or the box inside the border for inset shadows. */
    public UiRect bounds() { return mask.bounds(); }

    /** Fitted circular corner radius of the mask, or zero for square corners. */
    public double radius() { return mask.uniformRadius(); }

    /** Horizontal offset, positive to the right. */
    public int offsetX() { return layer.x(); }

    /** Vertical offset, positive downwards. */
    public int offsetY() { return layer.y(); }

    /** Nonnegative blur radius. Zero makes a hard edge. */
    public int blur() { return layer.blur(); }

    /** Signed spread as declared. Positive values grow the outer shadow or shrink the inset hole. */
    public int spread() { return layer.spread(); }

    /** Straight ARGB with {@code currentColor} resolved, before canvas opacity. */
    public int color() { return color; }

    /** Whether the shadow is cast inside the mask. */
    public boolean inset() { return layer.inset(); }

    void paint(PaintCanvas canvas, UiRect clip) {
        BoxPainter.shadow(canvas, mask, clip, layer, color);
    }
}
