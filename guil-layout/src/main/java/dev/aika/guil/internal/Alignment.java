package dev.aika.guil.internal;

import dev.aika.guil.Align;
import dev.aika.guil.Justify;

/**
 * Shared CSS Box Alignment helpers matching Taffy v0.12.2 {@code src/compute/common/alignment.rs}.
 */
public final class Alignment {

    private static final Align[] ALIGN_VALUES = Align.values();
    private static final Justify[] JUSTIFY_VALUES = Justify.values();
    private static final int ALIGN_SAFE_START = Align.SAFE_START.ordinal();
    private static final int JUSTIFY_SAFE_START = Justify.SAFE_START.ordinal();

    private Alignment() {
    }

    public static boolean isSafe(Align align) {
        return align.ordinal() >= ALIGN_SAFE_START;
    }

    public static boolean isSafe(Justify justify) {
        return justify.ordinal() >= JUSTIFY_SAFE_START;
    }

    public static Align bareKeyword(Align align) {
        int o = align.ordinal();
        return o >= ALIGN_SAFE_START ? ALIGN_VALUES[o - (ALIGN_SAFE_START - 1)] : align;
    }

    public static Justify bareKeyword(Justify justify) {
        int o = justify.ordinal();
        return o >= JUSTIFY_SAFE_START ? JUSTIFY_VALUES[o - (JUSTIFY_SAFE_START - 1)] : justify;
    }

    public static Align resolveSelfAlignmentSafety(Align alignment, boolean overflows) {
        if (isSafe(alignment) && overflows) {
            return Align.START;
        }
        return bareKeyword(alignment);
    }

    public static Justify reversedForRtl(Justify justify) {
        if (justify == Justify.START || justify == Justify.STRETCH) return Justify.END;
        if (justify == Justify.END) return Justify.START;
        if (justify == Justify.FLEX_START) return Justify.FLEX_END;
        if (justify == Justify.FLEX_END) return Justify.FLEX_START;
        return justify;
    }

    public static Justify applyAlignmentFallback(float freeSpace, int numItems, Justify alignmentMode) {
        Justify keyword = bareKeyword(alignmentMode);
        boolean isSafe = isSafe(alignmentMode);

        if (numItems <= 1 || freeSpace <= 0.0f) {
            if (keyword == Justify.STRETCH || keyword == Justify.SPACE_BETWEEN) {
                keyword = Justify.FLEX_START;
                isSafe = true;
            } else if (keyword == Justify.SPACE_AROUND || keyword == Justify.SPACE_EVENLY) {
                keyword = Justify.CENTER;
                isSafe = true;
            }
        }

        if (freeSpace <= 0.0f && isSafe) {
            keyword = Justify.START;
        }

        return keyword;
    }

    public static float computeAlignmentOffset(
        float freeSpace,
        int numItems,
        float gap,
        Justify alignmentMode,
        boolean layoutIsFlexReversed,
        boolean isFirst
    ) {
        if (isFirst) {
            if (alignmentMode == Justify.FLEX_START) return layoutIsFlexReversed ? freeSpace : 0.0f;
            if (alignmentMode == Justify.END) return freeSpace;
            if (alignmentMode == Justify.FLEX_END) return layoutIsFlexReversed ? 0.0f : freeSpace;
            if (alignmentMode == Justify.CENTER) return freeSpace / 2.0f;
            if (alignmentMode == Justify.SPACE_AROUND) return freeSpace >= 0.0f ? (freeSpace / numItems) / 2.0f : freeSpace / 2.0f;
            if (alignmentMode == Justify.SPACE_EVENLY) return freeSpace >= 0.0f ? freeSpace / (numItems + 1) : freeSpace / 2.0f;
            return 0.0f;
        }
        float clampedFree = Math.max(freeSpace, 0.0f);
        if (alignmentMode == Justify.SPACE_BETWEEN) return gap + clampedFree / (numItems - 1);
        if (alignmentMode == Justify.SPACE_AROUND) return gap + clampedFree / numItems;
        if (alignmentMode == Justify.SPACE_EVENLY) return gap + clampedFree / (numItems + 1);
        return gap;
    }
}
