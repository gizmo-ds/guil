package dev.aika.guil.internal;

/**
 * Internal layout computation output matching Taffy's {@code LayoutOutput}.
 */
public final class LayoutOutput {

    public static final LayoutOutput HIDDEN = new LayoutOutput(
        0.0f, 0.0f, 0.0f, 0.0f,
        Float.NaN,
        CollapsibleMarginSet.ZERO, CollapsibleMarginSet.ZERO,
        false
    );

    public final float width;
    public final float height;
    public final float contentWidth;
    public final float contentHeight;
    public final float firstBaselineY;
    public final float lastBaselineY;
    public final CollapsibleMarginSet topMargin;
    public final CollapsibleMarginSet bottomMargin;
    public final boolean marginsCanCollapseThrough;
    final PositionedLayout.Result positioning;

    public LayoutOutput(
        float width,
        float height,
        float contentWidth,
        float contentHeight,
        float firstBaselineY,
        CollapsibleMarginSet topMargin,
        CollapsibleMarginSet bottomMargin,
        boolean marginsCanCollapseThrough
    ) {
        this(width, height, contentWidth, contentHeight, firstBaselineY, Float.NaN, topMargin, bottomMargin,
            marginsCanCollapseThrough, null);
    }

    public LayoutOutput(
        float width, float height, float contentWidth, float contentHeight, float firstBaselineY, float lastBaselineY,
        CollapsibleMarginSet topMargin, CollapsibleMarginSet bottomMargin, boolean marginsCanCollapseThrough
    ) {
        this(width, height, contentWidth, contentHeight, firstBaselineY, lastBaselineY,
            topMargin, bottomMargin, marginsCanCollapseThrough, null);
    }

    private LayoutOutput(
        float width, float height, float contentWidth, float contentHeight, float firstBaselineY, float lastBaselineY,
        CollapsibleMarginSet topMargin, CollapsibleMarginSet bottomMargin, boolean marginsCanCollapseThrough,
        PositionedLayout.Result positioning
    ) {
        this.width = width;
        this.height = height;
        this.contentWidth = contentWidth;
        this.contentHeight = contentHeight;
        this.firstBaselineY = firstBaselineY;
        this.lastBaselineY = lastBaselineY;
        this.topMargin = topMargin;
        this.bottomMargin = bottomMargin;
        this.marginsCanCollapseThrough = marginsCanCollapseThrough;
        this.positioning = positioning;
    }

    LayoutOutput withPositioning(float contentWidth, float contentHeight, PositionedLayout.Result positioning) {
        return new LayoutOutput(width, height, contentWidth, contentHeight, firstBaselineY, lastBaselineY,
            topMargin, bottomMargin, marginsCanCollapseThrough, positioning);
    }

    LayoutOutput withoutBaselines() {
        return Float.isNaN(firstBaselineY) && Float.isNaN(lastBaselineY) ? this
            : new LayoutOutput(width, height, contentWidth, contentHeight, Float.NaN, Float.NaN,
                topMargin, bottomMargin, marginsCanCollapseThrough, positioning);
    }

    public static LayoutOutput fromOuterSize(float width, float height) {
        return new LayoutOutput(
            width, height, 0.0f, 0.0f,
            Float.NaN,
            CollapsibleMarginSet.ZERO, CollapsibleMarginSet.ZERO,
            false
        );
    }
}
