package dev.aika.guil;

/**
 * Per-pass layout options. When {@code round} is {@code true} (default), published coordinates are rounded to integer pixels.
 *
 * @param snapContent round the content of whole-pixel boxes relative to their own snapped edge, so a fractional
 *                    ancestor offset cannot shift it. Each axis is independent. Has no effect without {@code round}.
 */
public record LayoutOptions(boolean round, boolean snapContent) {

    public static final LayoutOptions DEFAULT = new LayoutOptions(true);
    public static final LayoutOptions UNROUNDED = new LayoutOptions(false);
    public static final LayoutOptions SNAPPED = new LayoutOptions(true, true);

    public LayoutOptions(boolean round) { this(round, false); }
}
