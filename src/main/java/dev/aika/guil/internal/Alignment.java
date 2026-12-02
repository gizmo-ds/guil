package dev.aika.guil.internal;

import dev.aika.guil.Align;
import dev.aika.guil.Justify;

/**
 * Shared CSS Box Alignment helpers matching Taffy v0.12.2 {@code src/compute/common/alignment.rs}.
 */
public final class Alignment {

    private Alignment() {
    }

    public static boolean isSafe(Align align) {
        return switch (align) {
            case SAFE_START, SAFE_END, SAFE_FLEX_START, SAFE_FLEX_END, SAFE_CENTER -> true;
            default -> false;
        };
    }

    public static boolean isSafe(Justify justify) {
        return switch (justify) {
            case SAFE_START, SAFE_END, SAFE_FLEX_START, SAFE_FLEX_END, SAFE_CENTER -> true;
            default -> false;
        };
    }

    public static Align bareKeyword(Align align) {
        return switch (align) {
            case SAFE_START -> Align.START;
            case SAFE_END -> Align.END;
            case SAFE_FLEX_START -> Align.FLEX_START;
            case SAFE_FLEX_END -> Align.FLEX_END;
            case SAFE_CENTER -> Align.CENTER;
            default -> align;
        };
    }

    public static Justify bareKeyword(Justify justify) {
        return switch (justify) {
            case SAFE_START -> Justify.START;
            case SAFE_END -> Justify.END;
            case SAFE_FLEX_START -> Justify.FLEX_START;
            case SAFE_FLEX_END -> Justify.FLEX_END;
            case SAFE_CENTER -> Justify.CENTER;
            default -> justify;
        };
    }

    public static Align resolveSelfAlignmentSafety(Align alignment, boolean overflows) {
        if (isSafe(alignment) && overflows) {
            return Align.START;
        }
        return bareKeyword(alignment);
    }

    public static Justify reversedForRtl(Justify justify) {
        return switch (justify) {
            case START -> Justify.END;
            case END -> Justify.START;
            case FLEX_START -> Justify.FLEX_END;
            case FLEX_END -> Justify.FLEX_START;
            case STRETCH -> Justify.END;
            default -> justify;
        };
    }

    public static Justify applyAlignmentFallback(float freeSpace, int numItems, Justify alignmentMode) {
        Justify keyword = bareKeyword(alignmentMode);
        boolean isSafe = isSafe(alignmentMode);

        if (numItems <= 1 || freeSpace <= 0.0f) {
            switch (keyword) {
                case STRETCH, SPACE_BETWEEN -> {
                    keyword = Justify.FLEX_START;
                    isSafe = true;
                }
                case SPACE_AROUND, SPACE_EVENLY -> {
                    keyword = Justify.CENTER;
                    isSafe = true;
                }
                default -> {
                }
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
            return switch (alignmentMode) {
                case START, STRETCH, SPACE_BETWEEN -> 0.0f;
                case FLEX_START -> layoutIsFlexReversed ? freeSpace : 0.0f;
                case END -> freeSpace;
                case FLEX_END -> layoutIsFlexReversed ? 0.0f : freeSpace;
                case CENTER -> freeSpace / 2.0f;
                case SPACE_AROUND -> freeSpace >= 0.0f ? (freeSpace / numItems) / 2.0f : freeSpace / 2.0f;
                case SPACE_EVENLY -> freeSpace >= 0.0f ? freeSpace / (numItems + 1) : freeSpace / 2.0f;
                default -> 0.0f;
            };
        } else {
            float clampedFree = Math.max(freeSpace, 0.0f);
            return gap + switch (alignmentMode) {
                case SPACE_BETWEEN -> clampedFree / (numItems - 1);
                case SPACE_AROUND -> clampedFree / numItems;
                case SPACE_EVENLY -> clampedFree / (numItems + 1);
                default -> 0.0f;
            };
        }
    }
}
