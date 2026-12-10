package dev.aika.guil.internal;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Tests for {@link FlexBalance}, the balanced line breaking used by {@code flex-wrap: balance}.
 *
 * <p>The expected results come from the naive {@code O(lineCount * itemCount^2)} dynamic program
 * described by the CSS Flexbox Level 2 balancing algorithm, implemented here independently of the
 * optimized implementation under test.
 */
class FlexBalanceTest {

    private static final double INFEASIBLE = Double.POSITIVE_INFINITY;

    @Test
    void singleItemUsesOneLine() {
        assertArrayEquals(new int[] {1}, FlexBalance.lineItemCounts(new float[] {10.0f}, 100.0f, 0.0f, 1));
        assertArrayEquals(new int[] {1}, FlexBalance.lineItemCounts(new float[] {1000.0f}, 100.0f, 0.0f, 5));
    }

    @Test
    void noItemsUsesNoLines() {
        assertArrayEquals(new int[0], FlexBalance.lineItemCounts(new float[0], 100.0f, 0.0f, 1));
    }

    @Test
    void balancesIntoGreedyLineCount() {
        // Greedy breaking produces two lines, so the items are balanced across two lines.
        assertArrayEquals(new int[] {2, 2}, FlexBalance.lineItemCounts(
            new float[] {31.0f, 32.0f, 33.0f, 34.0f}, 100.0f, 0.0f, 1));
        // A limit that only fits one item per line keeps one item per line.
        assertArrayEquals(new int[] {1, 1, 1}, FlexBalance.lineItemCounts(
            new float[] {60.0f, 60.0f, 60.0f}, 100.0f, 0.0f, 1));
    }

    @Test
    void balancedLinesNeedNotFillTheLimit() {
        // Two items per line fit comfortably, and balancing three items across two lines is
        // 40 + 40 / 40 rather than 40 + 40 + 40 on one line, because the greedy line count is two.
        assertArrayEquals(new int[] {2, 1}, FlexBalance.lineItemCounts(
            new float[] {40.0f, 40.0f, 40.0f}, 100.0f, 0.0f, 1));
    }

    @Test
    void minimumLineCountIsRaisedTo() {
        // Greedy breaking would use a single line; the requested minimum forces five.
        assertArrayEquals(new int[] {2, 2, 1, 1, 1}, FlexBalance.lineItemCounts(
            new float[] {25.0f, 25.0f, 25.0f, 25.0f, 25.0f, 25.0f, 25.0f}, 100.0f, 10.0f, 5));
    }

    @Test
    void minimumLineCountAboveItemCountIsClamped() {
        assertArrayEquals(new int[] {1, 1, 1}, FlexBalance.lineItemCounts(
            new float[] {10.0f, 10.0f, 10.0f}, 100.0f, 0.0f, 10_000));
    }

    @Test
    void infiniteLimitEqualizesLines() {
        // Without a limit the lines are equalized, and ties assign the most items to the
        // earliest lines.
        assertArrayEquals(new int[] {2, 2}, FlexBalance.lineItemCounts(
            new float[] {10.0f, 10.0f, 10.0f, 10.0f}, Float.POSITIVE_INFINITY, 0.0f, 2));
        assertArrayEquals(new int[] {2, 2, 1}, FlexBalance.lineItemCounts(
            new float[] {10.0f, 10.0f, 10.0f, 10.0f, 10.0f}, Float.POSITIVE_INFINITY, 0.0f, 3));
    }

    @Test
    void oversizedItemGetsItsOwnLine() {
        // A single overflowing item is allowed on a line of its own.
        assertArrayEquals(new int[] {1, 2}, FlexBalance.lineItemCounts(
            new float[] {150.0f, 20.0f, 20.0f}, 100.0f, 0.0f, 1));
    }

    @Test
    void negativeSizesAreFlooredAtZero() {
        assertArrayEquals(
            FlexBalance.lineItemCounts(new float[] {0.0f, 0.0f, 50.0f}, 100.0f, 0.0f, 1),
            FlexBalance.lineItemCounts(new float[] {-20.0f, -30.0f, 50.0f}, 100.0f, 0.0f, 1));
    }

    @Test
    void zeroSizedItemsGlueToThePrecedingLine() {
        // The zero item joins the first line even though the gap it brings makes the score
        // worse: [70, 0] / [20] has line sizes 80 / 20 (score 6800), while [70] / [0, 20]
        // would have line sizes 70 / 30 (score 5800).
        assertArrayEquals(new int[] {2, 1}, FlexBalance.lineItemCounts(
            new float[] {70.0f, 0.0f, 20.0f}, 100.0f, 10.0f, 1));
        // The zero item is not glued to a single overflowing item's line.
        assertArrayEquals(new int[] {1, 2}, FlexBalance.lineItemCounts(
            new float[] {150.0f, 0.0f, 30.0f}, 100.0f, 0.0f, 1));
        // Zero items are glued as far as the requested line count allows.
        assertArrayEquals(new int[] {2, 1}, FlexBalance.lineItemCounts(
            new float[] {70.0f, 0.0f, 0.0f}, 100.0f, 0.0f, 2));
    }

    @Test
    void matchesNaiveDynamicProgram() {
        // A simple xorshift PRNG so the test is deterministic and dependency-free.
        long[] state = {0x243F6A8885A308D3L};
        for (int caseIndex = 0; caseIndex < 5000; caseIndex++) {
            // Mostly small item counts (quantized sizes maximize ties, exercising the tie-break
            // rules), with some larger ones exercising the recursion.
            int itemCount = caseIndex % 20 == 0 ? random(state, 60) + 1 : random(state, 15) + 1;
            float[] itemSizes = new float[itemCount];
            for (int i = 0; i < itemCount; i++) {
                itemSizes[i] = switch (random(state, 8)) {
                    // Frequent zero items exercise the zero-sized-item rule.
                    case 0, 1 -> 0.0f;
                    case 2 -> -10.0f;
                    default -> random(state, 8) * 25.0f;
                };
            }
            float lineLimit = random(state, 5) == 0 ? Float.POSITIVE_INFINITY : random(state, 10) * 30.0f;
            float gap = random(state, 4) * 5.0f;
            int minLineCount = random(state, itemCount + 2);

            int[] expected = naiveLineItemCounts(itemSizes, lineLimit, gap, minLineCount);
            int[] actual = FlexBalance.lineItemCounts(itemSizes, lineLimit, gap, minLineCount);
            assertArrayEquals(expected, actual,
                "case " + caseIndex + ": sizes=" + java.util.Arrays.toString(itemSizes)
                    + " limit=" + lineLimit + " gap=" + gap + " minLineCount=" + minLineCount);
        }
    }

    @Test
    void balancesLargeInputAcrossTheRequestedLineCount() {
        float[] itemSizes = new float[5000];
        java.util.Arrays.fill(itemSizes, 10.0f);
        int[] counts = FlexBalance.lineItemCounts(itemSizes, 100.0f, 0.0f, 1000);

        assertEquals(1000, counts.length);
        for (int count : counts) {
            assertEquals(5, count);
        }
    }

    private static int random(long[] state, int bound) {
        state[0] ^= state[0] << 13;
        state[0] ^= state[0] >>> 7;
        state[0] ^= state[0] << 17;
        return (int) ((state[0] >>> 32) % bound);
    }

    /**
     * The naive {@code O(lineCount * itemCount^2)} dynamic program described by the balancing
     * algorithm, used as the oracle for the optimized implementation.
     */
    private static int[] naiveLineItemCounts(float[] itemSizes, float lineLimit, float gap, int minLineCount) {
        int itemCount = itemSizes.length;
        double gapSize = toSize(gap);
        double limit = lineLimit;
        double[] sums = new double[itemCount];
        boolean[] zero = new boolean[itemCount];
        double sum = 0.0;
        for (int i = 0; i < itemCount; i++) {
            double size = toSize(itemSizes[i]);
            sum += size + gapSize;
            sums[i] = sum;
            zero[i] = size == 0.0;
        }

        int lineCount = Math.max(greedyLineCount(sums, zero, gapSize, limit), Math.min(Math.max(minLineCount, 1), itemCount));

        // `minErrors[(lines - 1) * itemCount + start]` is the minimum total score of any valid
        // division of items `start..` into exactly `lines` lines.
        double[] minErrors = new double[lineCount * itemCount];
        for (int start = 0; start < itemCount; start++) {
            minErrors[start] = lineCost(sums, gapSize, limit, start, itemCount - 1);
        }
        for (int lines = 2; lines <= lineCount; lines++) {
            int row = (lines - 1) * itemCount;
            for (int start = 0; start < itemCount; start++) {
                double minError = INFEASIBLE;
                int end = start;
                while (end + lines <= itemCount) {
                    double cost = lineCost(sums, gapSize, limit, start, end);
                    if (cost == INFEASIBLE) {
                        break;
                    }
                    if (zeroBoundaryValid(sums, zero, gapSize, limit, minErrors, lines, start, end)) {
                        double error = cost + minErrors[row - itemCount + end + 1];
                        if (error < minError) {
                            minError = error;
                        }
                    }
                    end++;
                }
                minErrors[row + start] = minError;
            }
        }

        // For each line, the largest end whose score plus the minimum remaining score adds up to
        // the feasible minimum is chosen.
        int[] counts = new int[lineCount];
        int start = 0;
        for (int index = 0; index < lineCount; index++) {
            int linesAfter = lineCount - 1 - index;
            double target = minErrors[linesAfter * itemCount + start];
            int end = itemCount - 1 - linesAfter;
            while (true) {
                if (lineCost(sums, gapSize, limit, start, end) != INFEASIBLE
                    && (linesAfter == 0
                        || zeroBoundaryValid(sums, zero, gapSize, limit, minErrors, linesAfter + 1, start, end))) {
                    double remainingError = linesAfter == 0 ? 0.0 : minErrors[(linesAfter - 1) * itemCount + end + 1];
                    if (lineCost(sums, gapSize, limit, start, end) + remainingError == target) {
                        break;
                    }
                }
                end--;
            }
            counts[index] = end - start + 1;
            start = end + 1;
        }
        return counts;
    }

    /** The number of lines greedy line breaking produces. */
    private static int greedyLineCount(double[] sums, boolean[] zero, double gap, double limit) {
        int itemCount = sums.length;
        int lineCount = 1;
        int index = 0;
        while (index < itemCount) {
            int next = index;
            while (next < itemCount && lineSize(sums, gap, index, next) <= limit) {
                next++;
            }
            if (next == index) {
                next = index + 1;
            }
            index = next;
            if (index < itemCount) {
                lineCount++;
            }
        }
        return lineCount;
    }

    /**
     * The zero-sized-item rule, brute force: a line {@code start..end} (of a division of
     * {@code start..} into {@code lines} lines) may only end before a zero-sized item if no
     * division that extends the line through the item exists.
     */
    private static boolean zeroBoundaryValid(
        double[] sums, boolean[] zero, double gap, double limit, double[] minErrors, int lines, int start, int end
    ) {
        int itemCount = sums.length;
        if (!zero[end + 1]) {
            return true;
        }
        for (int gluedEnd = end + 1; gluedEnd <= itemCount - lines; gluedEnd++) {
            if (lineSize(sums, gap, start, gluedEnd) > limit) {
                break;
            }
            if (!Double.isInfinite(minErrors[(lines - 2) * itemCount + gluedEnd + 1])) {
                return false;
            }
        }
        return true;
    }

    private static double lineSize(double[] sums, double gap, int start, int end) {
        double startSum = start == 0 ? 0.0 : sums[start - 1];
        return sums[end] - startSum - gap;
    }

    private static double lineCost(double[] sums, double gap, double limit, int start, int end) {
        double size = lineSize(sums, gap, start, end);
        if (end > start && size > limit) {
            return INFEASIBLE;
        }
        return size * size;
    }

    private static double toSize(float value) {
        return Math.min(Math.max((double) value, 0.0), (double) Float.MAX_VALUE);
    }
}
