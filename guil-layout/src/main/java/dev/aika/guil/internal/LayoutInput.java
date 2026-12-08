package dev.aika.guil.internal;

import dev.aika.guil.AvailableSpace;
import dev.aika.guil.Direction;

/**
 * Internal layout computation input matching Taffy's {@code LayoutInput}.
 */
public final class LayoutInput {

    public enum RunMode {
        PERFORM_LAYOUT,
        COMPUTE_SIZE,
        PERFORM_HIDDEN_LAYOUT
    }

    public enum SizingMode {
        CONTENT_SIZE,
        INHERENT_SIZE
    }

    public enum RequestedAxis {
        HORIZONTAL,
        VERTICAL,
        BOTH
    }

    public static final LayoutInput HIDDEN = new LayoutInput(
        RunMode.PERFORM_HIDDEN_LAYOUT,
        SizingMode.INHERENT_SIZE,
        RequestedAxis.BOTH,
        Float.NaN,
        Float.NaN,
        Float.NaN,
        Float.NaN,
        AvailableSpace.maxContent(),
        AvailableSpace.maxContent(),
        false,
        false,
        Direction.LTR
    );

    public final RunMode runMode;
    public final SizingMode sizingMode;
    public final RequestedAxis axis;
    public final float knownWidth;
    public final float knownHeight;
    /** A height assigned after measuring content can still be indefinite for percentage resolution. */
    public final boolean knownHeightIsDefinite;
    public final float parentWidth;
    public final float parentHeight;
    public final AvailableSpace availableWidth;
    public final AvailableSpace availableHeight;
    public final boolean verticalMarginTopCollapsible;
    public final boolean verticalMarginBottomCollapsible;
    public final Direction resolvedDirection;

    public LayoutInput(
        RunMode runMode,
        SizingMode sizingMode,
        RequestedAxis axis,
        float knownWidth,
        float knownHeight,
        float parentWidth,
        float parentHeight,
        AvailableSpace availableWidth,
        AvailableSpace availableHeight,
        boolean verticalMarginTopCollapsible,
        boolean verticalMarginBottomCollapsible,
        Direction resolvedDirection
    ) {
        this(runMode, sizingMode, axis, knownWidth, knownHeight, parentWidth, parentHeight,
            availableWidth, availableHeight, verticalMarginTopCollapsible, verticalMarginBottomCollapsible,
            resolvedDirection, FloatMath.isDefined(knownHeight));
    }

    public LayoutInput(
        RunMode runMode,
        SizingMode sizingMode,
        RequestedAxis axis,
        float knownWidth,
        float knownHeight,
        float parentWidth,
        float parentHeight,
        AvailableSpace availableWidth,
        AvailableSpace availableHeight,
        boolean verticalMarginTopCollapsible,
        boolean verticalMarginBottomCollapsible,
        Direction resolvedDirection,
        boolean knownHeightIsDefinite
    ) {
        this.runMode = runMode;
        this.sizingMode = sizingMode;
        this.axis = axis;
        this.knownWidth = knownWidth;
        this.knownHeight = knownHeight;
        this.knownHeightIsDefinite = knownHeightIsDefinite;
        this.parentWidth = parentWidth;
        this.parentHeight = parentHeight;
        this.availableWidth = availableWidth;
        this.availableHeight = availableHeight;
        this.verticalMarginTopCollapsible = verticalMarginTopCollapsible;
        this.verticalMarginBottomCollapsible = verticalMarginBottomCollapsible;
        this.resolvedDirection = resolvedDirection;
    }
}
