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
        final byte sizingMode;
        final byte axis;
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
    private int recentlyUsed;
    private int nextMeasureSlot;
    private boolean empty = true;

    LayoutOutput lastLayout() {
        return finalLayoutEntry == null ? null : finalLayoutEntry.output;
    }

    public LayoutOutput get(LayoutInput input, long measureEpoch) {
        if (empty || input.runMode == LayoutInput.RUN_HIDDEN) {
            return null;
        }
        if (input.runMode == LayoutInput.RUN_PERFORM_LAYOUT) {
            return (finalLayoutEntry != null && finalLayoutEntry.matches(input, measureEpoch))
                ? finalLayoutEntry.output : null;
        }
        Entry[] entries = measureEntries;
        if (entries == null) return null;
        for (int i = 0; i < MEASURE_CACHE_SIZE; i++) {
            Entry e = entries[i];
            if (e == null) break;
            if (e.matches(input, measureEpoch)) {
                recentlyUsed |= 1 << i;
                return e.output;
            }
        }
        return null;
    }

    public void store(LayoutInput input, long measureEpoch, LayoutOutput output) {
        if (input.runMode == LayoutInput.RUN_HIDDEN) {
            return;
        }
        if (input.runMode == LayoutInput.RUN_PERFORM_LAYOUT) {
            empty = false;
            finalLayoutEntry = new Entry(input, measureEpoch, output);
        } else {
            // Size-only entries cannot reconstruct a child's collapsed margins.
            if (output.marginsCanCollapseThrough
                || output.topMargin.positive != 0 || output.topMargin.negative != 0
                || output.bottomMargin.positive != 0 || output.bottomMargin.negative != 0) {
                return;
            }
            empty = false;
            if (measureEntries == null) {
                measureEntries = new Entry[MEASURE_CACHE_SIZE];
            } else {
                for (int i = 0; i < MEASURE_CACHE_SIZE; i++) {
                    Entry entry = measureEntries[i];
                    if (entry == null) break;
                    if (entry.matches(input, measureEpoch)) {
                        measureEntries[i] = new Entry(input, measureEpoch, LayoutOutput.fromOuterSize(output.width, output.height));
                        recentlyUsed |= 1 << i;
                        return;
                    }
                }
            }
            int slot = nextMeasureSlot;
            while ((recentlyUsed & (1 << slot)) != 0) {
                recentlyUsed &= ~(1 << slot);
                slot = (slot + 1) % MEASURE_CACHE_SIZE;
            }
            measureEntries[slot] = new Entry(input, measureEpoch, LayoutOutput.fromOuterSize(output.width, output.height));
            recentlyUsed |= 1 << slot;
            nextMeasureSlot = (slot + 1) % MEASURE_CACHE_SIZE;
        }
    }

    public boolean clear() {
        if (empty) return false;
        empty = true;
        finalLayoutEntry = null;
        recentlyUsed = 0;
        nextMeasureSlot = 0;
        if (measureEntries != null) {
            Arrays.fill(measureEntries, null);
        }
        return true;
    }
}
