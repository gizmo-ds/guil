package dev.aika.guil.markdown;

import java.util.Objects;

/** Optional Markdown defaults. Unspecified colors and the table width limit are null. */
public final class MarkdownTheme {
    public static final MarkdownTheme DEFAULT = builder().build();

    private final float blockGap;
    private final float[] headingScales;
    private final float[] headingGaps;
    private final Integer headingColor, linkColor, codeColor, codeBackground, quoteBarColor;
    private final String bulletMarker, uncheckedMarker, checkedMarker;
    private final Integer tableBorderColor, tableHeaderBackground;
    private final Float tableCellMaxWidth;
    private final float tableCellPaddingX, tableCellPaddingY;

    private MarkdownTheme(Builder b) {
        blockGap = b.blockGap;
        if (!Float.isFinite(blockGap) || blockGap < 0) throw new IllegalArgumentException("Invalid block gap");
        headingScales = b.headingScales.clone();
        for (float scale : headingScales) {
            if (!Float.isFinite(scale) || scale < 1) throw new IllegalArgumentException("Invalid heading scale");
        }
        headingGaps = b.headingGaps.clone();
        for (float gap : headingGaps) {
            if (!Float.isFinite(gap) || gap < 0) throw new IllegalArgumentException("Invalid heading gap");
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
        tableCellPaddingX = b.tableCellPaddingX;
        tableCellPaddingY = b.tableCellPaddingY;
        if (!Float.isFinite(tableCellPaddingX) || !Float.isFinite(tableCellPaddingY)
                || tableCellPaddingX < 0 || tableCellPaddingY < 0) {
            throw new IllegalArgumentException("Invalid table cell padding");
        }
        if (tableCellMaxWidth != null && (!Float.isFinite(tableCellMaxWidth) || tableCellMaxWidth <= 0)) {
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
    public float headingGap(int level) { return headingGaps[headingIndex(level)]; }
    public Integer headingColor() { return headingColor; }
    public Integer linkColor() { return linkColor; }
    public Integer codeColor() { return codeColor; }
    public Integer codeBackground() { return codeBackground; }
    public Integer quoteBarColor() { return quoteBarColor; }
    public String bulletMarker() { return bulletMarker; }
    public String taskMarker(boolean checked) { return checked ? checkedMarker : uncheckedMarker; }
    public Integer tableBorderColor() { return tableBorderColor; }
    public Integer tableHeaderBackground() { return tableHeaderBackground; }
    public Float tableCellMaxWidth() { return tableCellMaxWidth; }
    public float tableCellPaddingX() { return tableCellPaddingX; }
    public float tableCellPaddingY() { return tableCellPaddingY; }

    private static int headingIndex(int level) {
        if (level < 1 || level > 6) throw new IllegalArgumentException("Heading level must be 1 to 6");
        return level - 1;
    }

    /** Pass null to a color or background setter to remove its theme override. */
    public static final class Builder {
        private float blockGap;
        private final float[] headingScales, headingGaps;
        private Integer headingColor, linkColor, codeColor, codeBackground, quoteBarColor;
        private String bulletMarker = "•", uncheckedMarker = "☐", checkedMarker = "☑";
        private Integer tableBorderColor, tableHeaderBackground;
        private Float tableCellMaxWidth;
        private float tableCellPaddingX, tableCellPaddingY;

        private Builder() {
            headingScales = new float[]{1, 1, 1, 1, 1, 1};
            headingGaps = new float[6];
        }

        private Builder(MarkdownTheme theme) {
            blockGap = theme.blockGap;
            headingScales = theme.headingScales.clone();
            headingGaps = theme.headingGaps.clone();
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
            tableCellPaddingX = theme.tableCellPaddingX;
            tableCellPaddingY = theme.tableCellPaddingY;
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
        /** Extra space before a non-initial heading of this level. */
        public Builder headingGap(int level, float gap) {
            headingGaps[headingIndex(level)] = gap;
            return this;
        }
        public Builder headingColor(Integer argb) { headingColor = argb; return this; }
        public Builder linkColor(Integer argb) { linkColor = argb; return this; }
        public Builder codeColor(Integer argb) { codeColor = argb; return this; }
        public Builder codeBackground(Integer argb) { codeBackground = argb; return this; }
        public Builder quoteBarColor(Integer argb) { quoteBarColor = argb; return this; }
        /** Marker for ordinary unordered items. Defaults to •. */
        public Builder bulletMarker(String marker) { bulletMarker = marker; return this; }
        /** Task markers in unchecked, checked order. Defaults to ☐ and ☑. */
        public Builder taskMarkers(String unchecked, String checked) {
            uncheckedMarker = unchecked;
            checkedMarker = checked;
            return this;
        }
        public Builder tableBorderColor(Integer argb) { tableBorderColor = argb; return this; }
        public Builder tableHeaderBackground(Integer argb) { tableHeaderBackground = argb; return this; }
        public Builder tableCellPadding(float vertical, float horizontal) {
            tableCellPaddingY = vertical;
            tableCellPaddingX = horizontal;
            return this;
        }
        /** Positive finite width including padding and borders, leaving at least one content pixel. */
        public Builder tableCellMaxWidth(float width) { return tableCellMaxWidth(Float.valueOf(width)); }
        /** Pass null to remove the width limit. */
        public Builder tableCellMaxWidth(Float width) { tableCellMaxWidth = width; return this; }
        public MarkdownTheme build() { return new MarkdownTheme(this); }
    }
}
