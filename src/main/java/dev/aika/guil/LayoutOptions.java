package dev.aika.guil;

/**
 * Per-invocation options for layout computation.
 *
 * @param round whether to round published layout coordinates and dimensions to integer pixels
 */
public record LayoutOptions(boolean round) {

    /**
     * Default options with pixel rounding enabled.
     */
    public static final LayoutOptions DEFAULT = new LayoutOptions(true);

    /**
     * Options with pixel rounding disabled, publishing raw float coordinates.
     */
    public static final LayoutOptions UNROUNDED = new LayoutOptions(false);
}
