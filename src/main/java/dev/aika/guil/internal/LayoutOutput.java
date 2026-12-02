package dev.aika.guil.internal;

/**
 * Internal layout computation output matching Taffy's {@code LayoutOutput}.
 */
public final class LayoutOutput {

    public static final LayoutOutput HIDDEN = new LayoutOutput(
        0.0f, 0.0f, 0.0f, 0.0f,
        Float.NaN, Float.NaN,
        CollapsibleMarginSet.ZERO, CollapsibleMarginSet.ZERO,
        false
    );

    public final float width;
    public final float height;
    public final float contentWidth;
    public final float contentHeight;
    public final float firstBaselineX;
    public final float firstBaselineY;
    public final CollapsibleMarginSet topMargin;
    public final CollapsibleMarginSet bottomMargin;
    public final boolean marginsCanCollapseThrough;

    public LayoutOutput(
        float width,
        float height,
        float contentWidth,
        float contentHeight,
        float firstBaselineX,
        float firstBaselineY,
        CollapsibleMarginSet topMargin,
        CollapsibleMarginSet bottomMargin,
        boolean marginsCanCollapseThrough
    ) {
        this.width = width;
        this.height = height;
        this.contentWidth = contentWidth;
        this.contentHeight = contentHeight;
        this.firstBaselineX = firstBaselineX;
        this.firstBaselineY = firstBaselineY;
        this.topMargin = topMargin;
        this.bottomMargin = bottomMargin;
        this.marginsCanCollapseThrough = marginsCanCollapseThrough;
    }

    public static LayoutOutput fromOuterSize(float width, float height) {
        return new LayoutOutput(
            width, height, 0.0f, 0.0f,
            Float.NaN, Float.NaN,
            CollapsibleMarginSet.ZERO, CollapsibleMarginSet.ZERO,
            false
        );
    }
}
