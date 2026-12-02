package dev.aika.guil.internal;

import dev.aika.guil.AvailableSpace;
import dev.aika.guil.Direction;

/**
 * Per-node layout cache matching Taffy's 1 final entry + 9 measure slots,
 * extended with resolved direction, sizing mode, collapsibility, and measure epoch.
 */
public final class LayoutCache {

    private static final int MEASURE_CACHE_SIZE = 9;

    private static final class CacheKey {
        final LayoutInput.SizingMode sizingMode;
        final LayoutInput.RequestedAxis axis;
        final int knownWidthBits;
        final int knownHeightBits;
        final int parentWidthBits;
        final int parentHeightBits;
        final AvailableSpace availableWidth;
        final AvailableSpace availableHeight;
        final Direction resolvedDirection;
        final boolean topCollapsible;
        final boolean bottomCollapsible;
        final long measureEpoch;

        CacheKey(LayoutInput input, long measureEpoch) {
            this.sizingMode = input.sizingMode;
            this.axis = input.axis;
            this.knownWidthBits = Float.floatToIntBits(input.knownWidth);
            this.knownHeightBits = Float.floatToIntBits(input.knownHeight);
            this.parentWidthBits = Float.floatToIntBits(input.parentWidth);
            this.parentHeightBits = Float.floatToIntBits(input.parentHeight);
            this.availableWidth = input.availableWidth;
            this.availableHeight = input.availableHeight;
            this.resolvedDirection = input.resolvedDirection;
            this.topCollapsible = input.verticalMarginTopCollapsible;
            this.bottomCollapsible = input.verticalMarginBottomCollapsible;
            this.measureEpoch = measureEpoch;
        }

        boolean matchesFinal(CacheKey other) {
            return sizingMode == other.sizingMode
                && axis == other.axis
                && knownWidthBits == other.knownWidthBits
                && knownHeightBits == other.knownHeightBits
                && parentWidthBits == other.parentWidthBits
                && parentHeightBits == other.parentHeightBits
                && availableWidth.equals(other.availableWidth)
                && availableHeight.equals(other.availableHeight)
                && resolvedDirection == other.resolvedDirection
                && topCollapsible == other.topCollapsible
                && bottomCollapsible == other.bottomCollapsible
                && measureEpoch == other.measureEpoch;
        }

        boolean matchesMeasure(CacheKey other) {
            return sizingMode == other.sizingMode
                && knownWidthBits == other.knownWidthBits
                && knownHeightBits == other.knownHeightBits
                && parentWidthBits == other.parentWidthBits
                && (Float.isNaN(Float.intBitsToFloat(knownWidthBits)) ? availableWidth.equals(other.availableWidth) : true)
                && (Float.isNaN(Float.intBitsToFloat(knownHeightBits)) ? availableHeight.equals(other.availableHeight) : true)
                && resolvedDirection == other.resolvedDirection
                && topCollapsible == other.topCollapsible
                && bottomCollapsible == other.bottomCollapsible
                && measureEpoch == other.measureEpoch;
        }
    }

    private static final class Entry {
        final CacheKey key;
        final LayoutOutput output;

        Entry(CacheKey key, LayoutOutput output) {
            this.key = key;
            this.output = output;
        }
    }

    private Entry finalLayoutEntry;
    private final Entry[] measureEntries = new Entry[MEASURE_CACHE_SIZE];
    private boolean empty = true;

    public LayoutOutput get(LayoutInput input, long measureEpoch) {
        if (empty || input.runMode == LayoutInput.RunMode.PERFORM_HIDDEN_LAYOUT) {
            return null;
        }
        CacheKey lookup = new CacheKey(input, measureEpoch);
        if (input.runMode == LayoutInput.RunMode.PERFORM_LAYOUT) {
            if (finalLayoutEntry != null && finalLayoutEntry.key.matchesFinal(lookup)) {
                return finalLayoutEntry.output;
            }
            return null;
        }
        for (int i = 0; i < MEASURE_CACHE_SIZE; i++) {
            Entry entry = measureEntries[i];
            if (entry != null && entry.key.matchesMeasure(lookup)) {
                return LayoutOutput.fromOuterSize(entry.output.width, entry.output.height);
            }
        }
        return null;
    }

    public void store(LayoutInput input, long measureEpoch, LayoutOutput output) {
        if (input.runMode == LayoutInput.RunMode.PERFORM_HIDDEN_LAYOUT) {
            return;
        }
        CacheKey key = new CacheKey(input, measureEpoch);
        if (input.runMode == LayoutInput.RunMode.PERFORM_LAYOUT) {
            empty = false;
            finalLayoutEntry = new Entry(key, output);
        } else {
            empty = false;
            int slot = computeCacheSlot(input.knownWidth, input.knownHeight, input.availableWidth, input.availableHeight);
            measureEntries[slot] = new Entry(key, LayoutOutput.fromOuterSize(output.width, output.height));
        }
    }

    public boolean clear() {
        if (empty) {
            return false;
        }
        empty = true;
        finalLayoutEntry = null;
        for (int i = 0; i < MEASURE_CACHE_SIZE; i++) {
            measureEntries[i] = null;
        }
        return true;
    }

    public boolean isEmpty() {
        return empty;
    }

    private static int computeCacheSlot(
        float knownWidth,
        float knownHeight,
        AvailableSpace availableWidth,
        AvailableSpace availableHeight
    ) {
        boolean hasKnownW = !Float.isNaN(knownWidth);
        boolean hasKnownH = !Float.isNaN(knownHeight);
        if (hasKnownW && hasKnownH) {
            return 0;
        }
        if (hasKnownW) {
            return 1 + (availableHeight == AvailableSpace.Intrinsic.MIN_CONTENT ? 1 : 0);
        }
        if (hasKnownH) {
            return 3 + (availableWidth == AvailableSpace.Intrinsic.MIN_CONTENT ? 1 : 0);
        }
        boolean minW = availableWidth == AvailableSpace.Intrinsic.MIN_CONTENT;
        boolean minH = availableHeight == AvailableSpace.Intrinsic.MIN_CONTENT;
        if (!minW && !minH) return 5;
        if (!minW) return 6;
        if (!minH) return 7;
        return 8;
    }
}
