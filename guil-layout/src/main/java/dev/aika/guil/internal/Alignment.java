package dev.aika.guil.internal;

import dev.aika.guil.Align;
import dev.aika.guil.Direction;
import dev.aika.guil.Justify;
import dev.aika.guil.Overflow;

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

    public static float childFirstBaseline(float baseline, float height, Overflow overflowY) {
        return FloatMath.isScrollContainer(overflowY)
            ? Math.max(0.0f, Math.min(FloatMath.or(baseline, height), height))
            : baseline;
    }

    public static boolean isSafe(Align align) {
        return align.ordinal() >= ALIGN_SAFE_START && align.ordinal() <= Align.SAFE_CENTER.ordinal()
            || align == Align.SAFE_SELF_START || align == Align.SAFE_SELF_END;
    }

    public static boolean isSafe(Justify justify) {
        return justify.ordinal() >= JUSTIFY_SAFE_START;
    }

    static boolean isUnsafe(Align align) {
        return align.ordinal() >= Align.UNSAFE_START.ordinal();
    }

    /** The alignment without its {@code SAFE_} / {@code UNSAFE_} qualifier. */
    public static Align bareKeyword(Align align) {
        if (isSafe(align)) {
            // The safe keywords are declared in bare-keyword order right after their bare form.
            if (align == Align.SAFE_SELF_START) return Align.SELF_START;
            if (align == Align.SAFE_SELF_END) return Align.SELF_END;
            return ALIGN_VALUES[align.ordinal() - (ALIGN_SAFE_START - 1)];
        }
        if (align == Align.UNSAFE_START) return Align.START;
        if (align == Align.UNSAFE_END) return Align.END;
        if (align == Align.UNSAFE_FLEX_START) return Align.FLEX_START;
        if (align == Align.UNSAFE_FLEX_END) return Align.FLEX_END;
        if (align == Align.UNSAFE_CENTER) return Align.CENTER;
        if (align == Align.UNSAFE_SELF_START) return Align.SELF_START;
        if (align == Align.UNSAFE_SELF_END) return Align.SELF_END;
        return align;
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

    public static Align resolveSelfRelative(Align align, Direction itemDirection, Direction containerDirection, boolean inlineAxis) {
        boolean flip = inlineAxis && itemDirection != Direction.INHERIT && itemDirection != containerDirection;
        if (align == Align.SELF_START) return flip ? Align.END : Align.START;
        if (align == Align.SELF_END) return flip ? Align.START : Align.END;
        if (align == Align.SAFE_SELF_START) return flip ? Align.SAFE_END : Align.SAFE_START;
        if (align == Align.SAFE_SELF_END) return flip ? Align.SAFE_START : Align.SAFE_END;
        if (align == Align.UNSAFE_SELF_START) return flip ? Align.UNSAFE_END : Align.UNSAFE_START;
        if (align == Align.UNSAFE_SELF_END) return flip ? Align.UNSAFE_START : Align.UNSAFE_END;
        return align;
    }

    public static boolean usesStretchSize(Align align) {
        return align == Align.AUTO || align == Align.STRETCH;
    }

    public static float selfAlignmentOffset(Align alignment, float freeSpace, boolean reverse) {
        Align keyword = resolveSelfAlignmentSafety(alignment, freeSpace < 0.0f);
        if (keyword == Align.CENTER) return freeSpace / 2.0f;
        if (keyword == Align.END || keyword == Align.FLEX_END) return reverse ? 0.0f : freeSpace;
        return reverse ? freeSpace : 0.0f;
    }

    /** The main-axis alignment {@code justify-content} resolves to. */
    public static Align alignFor(Justify justify) {
        if (justify == Justify.END || justify == Justify.FLEX_END) return Align.END;
        if (justify == Justify.CENTER || justify == Justify.SPACE_AROUND || justify == Justify.SPACE_EVENLY) {
            return Align.CENTER;
        }
        return Align.START;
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
            if (keyword == Justify.STRETCH) {
                keyword = Justify.FLEX_START;
            } else if (keyword == Justify.SPACE_BETWEEN) {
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
