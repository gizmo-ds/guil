package dev.aika.guil.internal;

import dev.aika.guil.AvailableSpace;
import dev.aika.guil.Direction;

/**
 * Internal layout computation input matching Taffy's {@code LayoutInput}.
 */
public final class LayoutInput {

    public static final byte RUN_PERFORM_LAYOUT = 0;
    public static final byte RUN_COMPUTE_SIZE = 1;
    public static final byte RUN_HIDDEN = 2;

    public static final byte SIZE_CONTENT = 0;
    public static final byte SIZE_INHERENT = 1;

    public static final byte AXIS_HORIZONTAL = 0;
    public static final byte AXIS_VERTICAL = 1;
    public static final byte AXIS_BOTH = 2;

    public static final LayoutInput HIDDEN = new LayoutInput(
        RUN_HIDDEN,
        SIZE_INHERENT,
        AXIS_BOTH,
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

    public final byte runMode;
    public final byte sizingMode;
    public final byte axis;
    public final float knownWidth;
    public final float knownHeight;
    public final boolean knownHeightIsDefinite;
    public final float parentWidth;
    public final float parentHeight;
    public final AvailableSpace availableWidth;
    public final AvailableSpace availableHeight;
    public final boolean verticalMarginTopCollapsible;
    public final boolean verticalMarginBottomCollapsible;
    public final Direction resolvedDirection;

    public LayoutInput(
        byte runMode,
        byte sizingMode,
        byte axis,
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
        byte runMode,
        byte sizingMode,
        byte axis,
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
