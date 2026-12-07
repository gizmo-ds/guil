package dev.aika.guil;

/** Per-pass layout options. When {@code round} is {@code true} (default), published coordinates are rounded to integer pixels. */
public record LayoutOptions(boolean round) {

    public static final LayoutOptions DEFAULT = new LayoutOptions(true);
    public static final LayoutOptions UNROUNDED = new LayoutOptions(false);
}
