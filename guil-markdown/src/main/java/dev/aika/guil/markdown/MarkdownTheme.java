package dev.aika.guil.markdown;

/** ARGB colors and logical spacing. A heading scale above 1 requires canvas transforms. */
public record MarkdownTheme(float blockGap, float headingScale, int headingColor, int linkColor,
                            int codeColor, int codeBackground, int quoteBarColor) {
    public static final MarkdownTheme DEFAULT = new MarkdownTheme(
        6, 1, 0xFFFFD780, 0xFF80CFFF, 0xFFA8E6B0, 0x66000000, 0xFF8794A8);

    public MarkdownTheme {
        if (!Float.isFinite(blockGap) || blockGap < 0) throw new IllegalArgumentException("Invalid block gap");
        if (!Float.isFinite(headingScale) || headingScale < 1) throw new IllegalArgumentException("Invalid heading scale");
    }
}
