package dev.aika.guil.ui;

import java.util.Objects;

/** Immutable theme settings for layout, clipping and hit testing. Dimensions are in logical pixels. */
public record UiMetrics(
    int scrollbarThickness,
    int dropdownArrowWidth, IndicatorLayout dropdownArrowLayout, int dropdownMenuInset,
    int cycleIndicatorWidth, IndicatorLayout cycleIndicatorLayout,
    int tabGap, int tabPaddingVertical, int tabPaddingHorizontal, int tabContentGap,
    int tabIconSize, int tabIconGap, int tabArrowWidth,
    int treeIndent
) {
    /** Reserve a natural-sized indicator only when styled or painted. */
    public static final int AUTO_INDICATOR = -2;
    public static final UiMetrics DEFAULT = new UiMetrics(4, AUTO_INDICATOR, IndicatorLayout.INLINE, 0,
        AUTO_INDICATOR, IndicatorLayout.INLINE, 0, 0, 0, 0, 12, 0, 16);

    /** Uses the default tree indentation of 24 logical pixels. */
    public UiMetrics(int scrollbarThickness, int dropdownArrowWidth, IndicatorLayout dropdownArrowLayout,
                     int dropdownMenuInset, int cycleIndicatorWidth, IndicatorLayout cycleIndicatorLayout,
                     int tabGap, int tabPaddingVertical, int tabPaddingHorizontal, int tabContentGap,
                     int tabIconSize, int tabIconGap, int tabArrowWidth) {
        this(scrollbarThickness, dropdownArrowWidth, dropdownArrowLayout, dropdownMenuInset,
            cycleIndicatorWidth, cycleIndicatorLayout, tabGap, tabPaddingVertical, tabPaddingHorizontal,
            tabContentGap, tabIconSize, tabIconGap, tabArrowWidth, 24);
    }

    public UiMetrics {
        Objects.requireNonNull(dropdownArrowLayout, "dropdownArrowLayout");
        Objects.requireNonNull(cycleIndicatorLayout, "cycleIndicatorLayout");
        if (scrollbarThickness <= 0) throw new IllegalArgumentException("scrollbarThickness must be positive");
        if (dropdownArrowWidth < AUTO_INDICATOR) throw new IllegalArgumentException("dropdownArrowWidth must be at least -2");
        if (dropdownMenuInset < 0) throw new IllegalArgumentException("dropdownMenuInset must be non-negative");
        if (cycleIndicatorWidth < AUTO_INDICATOR) throw new IllegalArgumentException("cycleIndicatorWidth must be at least -2");
        if (tabGap < 0) throw new IllegalArgumentException("tabGap must be non-negative");
        if (tabPaddingVertical < 0 || tabPaddingHorizontal < 0) throw new IllegalArgumentException("tabPadding must be non-negative");
        if (tabContentGap < 0) throw new IllegalArgumentException("tabContentGap must be non-negative");
        if (tabIconSize < 0) throw new IllegalArgumentException("tabIconSize must be non-negative");
        if (tabIconGap < 0) throw new IllegalArgumentException("tabIconGap must be non-negative");
        if (tabArrowWidth <= 0) throw new IllegalArgumentException("tabArrowWidth must be positive");
        if (treeIndent <= 0) throw new IllegalArgumentException("treeIndent must be positive");
    }

    public static Builder builder() { return DEFAULT.toBuilder(); }
    public Builder toBuilder() { return new Builder(this); }

    public static final class Builder {
        private int scrollbarThickness;
        private int dropdownArrowWidth, dropdownMenuInset, cycleIndicatorWidth;
        private IndicatorLayout dropdownArrowLayout, cycleIndicatorLayout;
        private int tabGap, tabPaddingVertical, tabPaddingHorizontal, tabContentGap;
        private int tabIconSize, tabIconGap, tabArrowWidth;
        private int treeIndent;

        private Builder(UiMetrics metrics) {
            scrollbarThickness = metrics.scrollbarThickness;
            dropdownArrowWidth = metrics.dropdownArrowWidth;
            dropdownArrowLayout = metrics.dropdownArrowLayout;
            dropdownMenuInset = metrics.dropdownMenuInset;
            cycleIndicatorWidth = metrics.cycleIndicatorWidth;
            cycleIndicatorLayout = metrics.cycleIndicatorLayout;
            tabGap = metrics.tabGap;
            tabPaddingVertical = metrics.tabPaddingVertical;
            tabPaddingHorizontal = metrics.tabPaddingHorizontal;
            tabContentGap = metrics.tabContentGap;
            tabIconSize = metrics.tabIconSize;
            tabIconGap = metrics.tabIconGap;
            tabArrowWidth = metrics.tabArrowWidth;
            treeIndent = metrics.treeIndent;
        }

        /** Positive track thickness (default 4). Hide tracks with {@link ScrollView#showScrollbar} or {@link TextArea#showScrollbar}. */
        public Builder scrollbarThickness(int pixels) { scrollbarThickness = pixels; return this; }
        /** Defaults to {@link UiMetrics#AUTO_INDICATOR}. Use -1 for a natural glyph or 0 to hide the slot. */
        public Builder dropdownArrowWidth(int pixels) { dropdownArrowWidth = pixels; return this; }
        public Builder dropdownArrowLayout(IndicatorLayout layout) { dropdownArrowLayout = layout; return this; }
        /** Reserves a fixed frame around the scrolling menu contents on all sides (default 0). */
        public Builder dropdownMenuInset(int pixels) { dropdownMenuInset = pixels; return this; }
        /** Defaults to {@link UiMetrics#AUTO_INDICATOR}. Use -1 for a natural glyph or 0 to hide the slot. */
        public Builder cycleIndicatorWidth(int pixels) { cycleIndicatorWidth = pixels; return this; }
        public Builder cycleIndicatorLayout(IndicatorLayout layout) { cycleIndicatorLayout = layout; return this; }
        public Builder tabGap(int pixels) { tabGap = pixels; return this; }
        /** Padding around each label and its optional icon. */
        public Builder tabPadding(int vertical, int horizontal) {
            tabPaddingVertical = vertical;
            tabPaddingHorizontal = horizontal;
            return this;
        }
        public Builder tabContentGap(int pixels) { tabContentGap = pixels; return this; }
        public Builder tabIconSize(int pixels) { tabIconSize = pixels; return this; }
        public Builder tabIconGap(int pixels) { tabIconGap = pixels; return this; }
        /** Defaults to 16. Each overflow button occupies at most a quarter of the strip. */
        public Builder tabArrowWidth(int pixels) { tabArrowWidth = pixels; return this; }
        /** Positive indentation per tree level and width of the indicator slot (default 24). */
        public Builder treeIndent(int pixels) { treeIndent = pixels; return this; }

        public UiMetrics build() {
            return new UiMetrics(scrollbarThickness, dropdownArrowWidth, dropdownArrowLayout, dropdownMenuInset,
                cycleIndicatorWidth, cycleIndicatorLayout, tabGap, tabPaddingVertical, tabPaddingHorizontal,
                tabContentGap, tabIconSize, tabIconGap, tabArrowWidth, treeIndent);
        }
    }
}
