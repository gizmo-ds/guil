package dev.aika.guil.internal;

import dev.aika.guil.AvailableSpace;
import dev.aika.guil.Direction;

import java.util.Arrays;

/**
 * Per-node layout cache matching Taffy's 1 final entry + 9 measure slots.
 */
public final class LayoutCache {

    private static final int MEASURE_CACHE_SIZE = 9;

    private static final class Entry {
        final LayoutInput.SizingMode sizingMode;
        final LayoutInput.RequestedAxis axis;
        final int knownWidthBits;
        final int knownHeightBits;
        final boolean knownHeightIsDefinite;
        final int parentWidthBits;
        final int parentHeightBits;
        final AvailableSpace availableWidth;
        final AvailableSpace availableHeight;
        final Direction resolvedDirection;
        final boolean topCollapsible;
        final boolean bottomCollapsible;
        final long measureEpoch;
        final LayoutOutput output;

        Entry(LayoutInput input, long measureEpoch, LayoutOutput output) {
            this.sizingMode = input.sizingMode;
            this.axis = input.axis;
            this.knownWidthBits = Float.floatToIntBits(input.knownWidth);
            this.knownHeightBits = Float.floatToIntBits(input.knownHeight);
            this.knownHeightIsDefinite = input.knownHeightIsDefinite;
            this.parentWidthBits = Float.floatToIntBits(input.parentWidth);
            this.parentHeightBits = Float.floatToIntBits(input.parentHeight);
            this.availableWidth = input.availableWidth;
            this.availableHeight = input.availableHeight;
            this.resolvedDirection = input.resolvedDirection;
            this.topCollapsible = input.verticalMarginTopCollapsible;
            this.bottomCollapsible = input.verticalMarginBottomCollapsible;
            this.measureEpoch = measureEpoch;
            this.output = output;
        }

        boolean matches(LayoutInput in, long epoch) {
            return measureEpoch == epoch
                && sizingMode == in.sizingMode
                && axis == in.axis
                && knownWidthBits == Float.floatToIntBits(in.knownWidth)
                && knownHeightBits == Float.floatToIntBits(in.knownHeight)
                && knownHeightIsDefinite == in.knownHeightIsDefinite
                && parentWidthBits == Float.floatToIntBits(in.parentWidth)
                && parentHeightBits == Float.floatToIntBits(in.parentHeight)
                && resolvedDirection == in.resolvedDirection
                && topCollapsible == in.verticalMarginTopCollapsible
                && bottomCollapsible == in.verticalMarginBottomCollapsible
                && availableWidth.equals(in.availableWidth)
                && availableHeight.equals(in.availableHeight);
        }
    }

    private Entry finalLayoutEntry;
    private Entry[] measureEntries;
    private boolean empty = true;

    public LayoutOutput get(LayoutInput input, long measureEpoch) {
        if (empty || input.runMode == LayoutInput.RunMode.PERFORM_HIDDEN_LAYOUT) {
            return null;
        }
        if (input.runMode == LayoutInput.RunMode.PERFORM_LAYOUT) {
            return (finalLayoutEntry != null && finalLayoutEntry.matches(input, measureEpoch))
                ? finalLayoutEntry.output : null;
        }
        Entry[] entries = measureEntries;
        if (entries == null) return null;
        for (int i = 0; i < MEASURE_CACHE_SIZE; i++) {
            Entry e = entries[i];
            if (e != null && e.matches(input, measureEpoch)) {
                return e.output;
            }
        }
        return null;
    }

    public void store(LayoutInput input, long measureEpoch, LayoutOutput output) {
        if (input.runMode == LayoutInput.RunMode.PERFORM_HIDDEN_LAYOUT) {
            return;
        }
        empty = false;
        if (input.runMode == LayoutInput.RunMode.PERFORM_LAYOUT) {
            finalLayoutEntry = new Entry(input, measureEpoch, output);
        } else {
            if (measureEntries == null) {
                measureEntries = new Entry[MEASURE_CACHE_SIZE];
            }
            int slot = computeCacheSlot(input.knownWidth, input.knownHeight, input.availableWidth, input.availableHeight);
            measureEntries[slot] = new Entry(input, measureEpoch, LayoutOutput.fromOuterSize(output.width, output.height));
        }
    }

    public boolean clear() {
        if (empty) return false;
        empty = true;
        finalLayoutEntry = null;
        if (measureEntries != null) {
            Arrays.fill(measureEntries, null);
        }
        return true;
    }

    private static int computeCacheSlot(
        float knownWidth,
        float knownHeight,
        AvailableSpace availableWidth,
        AvailableSpace availableHeight
    ) {
        boolean hasKnownW = !Float.isNaN(knownWidth);
        boolean hasKnownH = !Float.isNaN(knownHeight);
        if (hasKnownW && hasKnownH) return 0;
        if (hasKnownW) return 1 + (availableHeight == AvailableSpace.Intrinsic.MIN_CONTENT ? 1 : 0);
        if (hasKnownH) return 3 + (availableWidth == AvailableSpace.Intrinsic.MIN_CONTENT ? 1 : 0);
        boolean minW = availableWidth == AvailableSpace.Intrinsic.MIN_CONTENT;
        boolean minH = availableHeight == AvailableSpace.Intrinsic.MIN_CONTENT;
        if (!minW && !minH) return 5;
        if (!minW) return 6;
        if (!minH) return 7;
        return 8;
    }
}
