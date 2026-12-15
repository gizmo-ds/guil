package dev.aika.guil.markdown;

import java.util.Objects;

/** Immutable Markdown appearance with ARGB colors and logical spacing. */
public final class MarkdownTheme {
    public static final MarkdownTheme DEFAULT = builder().build();

    private final float blockGap;
    private final float[] headingScales;
    private final int headingColor, linkColor, codeColor, codeBackground, quoteBarColor;
    private final String bulletMarker, uncheckedMarker, checkedMarker;
    private final int tableBorderColor, tableHeaderBackground;
    private final float tableCellMaxWidth;

    private MarkdownTheme(Builder b) {
        blockGap = b.blockGap;
        if (!Float.isFinite(blockGap) || blockGap < 0) throw new IllegalArgumentException("Invalid block gap");
        headingScales = b.headingScales.clone();
        for (float scale : headingScales) {
            if (!Float.isFinite(scale) || scale < 1) throw new IllegalArgumentException("Invalid heading scale");
        }
        headingColor = b.headingColor;
        linkColor = b.linkColor;
        codeColor = b.codeColor;
        codeBackground = b.codeBackground;
        quoteBarColor = b.quoteBarColor;
        bulletMarker = Objects.requireNonNull(b.bulletMarker, "bulletMarker");
        uncheckedMarker = Objects.requireNonNull(b.uncheckedMarker, "uncheckedMarker");
        checkedMarker = Objects.requireNonNull(b.checkedMarker, "checkedMarker");
        tableBorderColor = b.tableBorderColor;
        tableHeaderBackground = b.tableHeaderBackground;
        tableCellMaxWidth = b.tableCellMaxWidth;
        if (!Float.isFinite(tableCellMaxWidth) || tableCellMaxWidth <= 0) {
            throw new IllegalArgumentException("Table cell maximum width must be positive and finite");
        }
    }

    public static Builder builder() { return new Builder(); }
    public Builder toBuilder() { return new Builder(this); }

    public float blockGap() { return blockGap; }
    /** Returns the level-one heading scale. */
    public float headingScale() { return headingScale(1); }
    /** Returns the scale for a heading level from 1 to 6. */
    public float headingScale(int level) { return headingScales[headingIndex(level)]; }
    public int headingColor() { return headingColor; }
    public int linkColor() { return linkColor; }
    public int codeColor() { return codeColor; }
    public int codeBackground() { return codeBackground; }
    public int quoteBarColor() { return quoteBarColor; }
    public String bulletMarker() { return bulletMarker; }
    public String taskMarker(boolean checked) { return checked ? checkedMarker : uncheckedMarker; }
    public int tableBorderColor() { return tableBorderColor; }
    public int tableHeaderBackground() { return tableHeaderBackground; }
    public float tableCellMaxWidth() { return tableCellMaxWidth; }

    private static int headingIndex(int level) {
        if (level < 1 || level > 6) throw new IllegalArgumentException("Heading level must be 1 to 6");
        return level - 1;
    }

    public static final class Builder {
        private float blockGap = 6;
        private final float[] headingScales;
        private int headingColor = 0xFFFFD780, linkColor = 0xFF80CFFF, codeColor = 0xFFA8E6B0;
        private int codeBackground = 0x66000000, quoteBarColor = 0xFF8794A8;
        private String bulletMarker = "•", uncheckedMarker = "☐", checkedMarker = "☑";
        private int tableBorderColor = 0xFF8794A8, tableHeaderBackground = 0x66000000;
        private float tableCellMaxWidth = 240;

        private Builder() { headingScales = new float[]{1, 1, 1, 1, 1, 1}; }

        private Builder(MarkdownTheme theme) {
            blockGap = theme.blockGap;
            headingScales = theme.headingScales.clone();
            headingColor = theme.headingColor;
            linkColor = theme.linkColor;
            codeColor = theme.codeColor;
            codeBackground = theme.codeBackground;
            quoteBarColor = theme.quoteBarColor;
            bulletMarker = theme.bulletMarker;
            uncheckedMarker = theme.uncheckedMarker;
            checkedMarker = theme.checkedMarker;
            tableBorderColor = theme.tableBorderColor;
            tableHeaderBackground = theme.tableHeaderBackground;
            tableCellMaxWidth = theme.tableCellMaxWidth;
        }

        /** Non-negative spacing between blocks, in logical pixels. */
        public Builder blockGap(float gap) { blockGap = gap; return this; }
        /** Resets all six scales using linear interpolation from the given H1 scale to 1 at H6. */
        public Builder headingScale(float scale) {
            for (int i = 0; i < headingScales.length; i++) {
                headingScales[i] = (float) (1 + (scale - 1) * ((5 - i) / 5.0));
            }
            return this;
        }
        /** Sets only the given level (1–6). Scales must be at least 1 and larger values require canvas transforms. */
        public Builder headingScale(int level, float scale) {
            headingScales[headingIndex(level)] = scale;
            return this;
        }
        public Builder headingColor(int argb) { headingColor = argb; return this; }
        /** Link color for hosts that use {@link MarkdownRenderer#forEachSpan} to render interactive links. */
        public Builder linkColor(int argb) { linkColor = argb; return this; }
        public Builder codeColor(int argb) { codeColor = argb; return this; }
        public Builder codeBackground(int argb) { codeBackground = argb; return this; }
        public Builder quoteBarColor(int argb) { quoteBarColor = argb; return this; }
        /** Marker for ordinary unordered items. Defaults to •. */
        public Builder bulletMarker(String marker) { bulletMarker = marker; return this; }
        /** Task markers in unchecked, checked order. Defaults to ☐ and ☑. */
        public Builder taskMarkers(String unchecked, String checked) {
            uncheckedMarker = unchecked;
            checkedMarker = checked;
            return this;
        }
        public Builder tableBorderColor(int argb) { tableBorderColor = argb; return this; }
        public Builder tableHeaderBackground(int argb) { tableHeaderBackground = argb; return this; }
        /** Positive, finite width including padding and borders. Defaults to 240 logical pixels. The renderer treats values below 13 as 13. */
        public Builder tableCellMaxWidth(float width) { tableCellMaxWidth = width; return this; }
        public MarkdownTheme build() { return new MarkdownTheme(this); }
    }
}
