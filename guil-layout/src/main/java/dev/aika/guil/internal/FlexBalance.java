package dev.aika.guil.internal;

/**
 * Balanced line breaking for {@link dev.aika.guil.FlexWrap#BALANCE}, ported from Taffy's
 * {@code balance} module (CSS Flexbox Level 2, <a
 * href="https://drafts.csswg.org/css-flexbox-2/#balancing">balancing</a>).
 *
 * <p>Items are divided into exactly {@code lineCount} contiguous lines, where {@code lineCount}
 * is the number of lines greedy line breaking would produce (with item sizes floored at zero),
 * raised to the requested minimum line count and clamped to the item count, such that:
 *
 * <ul>
 *   <li>every line holds at least one item;
 *   <li>no line's size exceeds the given line limit, unless the line holds a single
 *       (overflowing) item;
 *   <li>a zero-sized item is assigned to the end of the preceding line rather than the
 *       beginning of a line, unless no valid division can glue it there;
 *   <li>the sum of the squared line sizes is minimized (equivalent to minimizing the sum of
 *       squared errors against the limit, since every division has the same line count, total
 *       item size and total gap size);
 *   <li>ties are broken by assigning the most items to the first line, then the most items to
 *       the second line, and so on.
 * </ul>
 *
 * <p>The minimization is a dynamic program over (line count, first item of the suffix),
 * accelerated with the divide-and-conquer optimization: {@code O(lineCount * itemCount *
 * log(itemCount))} time and {@code O(lineCount * itemCount)} transient memory. All arithmetic
 * uses {@code double}: finite {@code float} sizes convert exactly, and the squares and sums stay
 * far from {@code double}'s limits, so equally balanced divisions compare equal and are resolved
 * by the tie-break rather than by rounding noise.
 */
final class FlexBalance {

    /** Score assigned to divisions that violate the line size constraint. */
    private static final double INFEASIBLE = Double.POSITIVE_INFINITY;

    private FlexBalance() {}

    /**
     * Determine the number of items on each line that balances items across lines.
     *
     * @param itemSizes outer main sizes of the items, in order; must be non-empty
     * @param lineLimit the container's inner main size, which lines may not exceed (unless they
     *     hold a single item); may be {@link Float#POSITIVE_INFINITY}
     * @param gapBetweenItems the main-axis gap between adjacent items on a line
     * @param minLineCount the requested minimum number of lines
     * @return per-line item counts, all non-zero and summing to {@code itemSizes.length}
     */
    static int[] lineItemCounts(float[] itemSizes, float lineLimit, float gapBetweenItems, int minLineCount) {
        int itemCount = itemSizes.length;
        if (itemCount == 0) {
            return new int[0];
        }
        return new Solver(itemSizes, lineLimit, gapBetweenItems, minLineCount).solve();
    }

    /**
     * Convert an item size in pixels to a {@code double}, flooring negative sizes at zero. An
     * infinite size is clamped to the largest finite {@code float} so that sums stay meaningful;
     * {@code NaN} propagates.
     */
    private static double toSize(float value) {
        return Math.min(Math.max((double) value, 0.0), (double) Float.MAX_VALUE);
    }

    /** Line sizing shared by the scoring and readback phases. */
    private static final class LineSizes {
        /** Per item, the prefix sum of the item sizes through it, each contributing one trailing gap. */
        final double[] sums;
        /** Per item, whether the item's (floored) size is zero. */
        final boolean[] zero;
        /** The size of the gap between adjacent items on a line. */
        final double gap;
        /** The container's inner main size, which lines may not exceed (unless they hold a single item). */
        final double limit;

        LineSizes(double[] sums, boolean[] zero, double gap, double limit) {
            this.sums = sums;
            this.zero = zero;
            this.gap = gap;
            this.limit = limit;
        }

        int itemCount() {
            return sums.length;
        }

        boolean isZeroItem(int index) {
            return zero[index];
        }

        /** The size of the line holding items {@code start..end} (inclusive). */
        double lineSize(int start, int end) {
            double startSum = start == 0 ? 0.0 : sums[start - 1];
            return sums[end] - startSum - gap;
        }

        /** The squared size of the line holding items {@code start..end}, or {@link #INFEASIBLE}. */
        double lineCost(int start, int end) {
            double size = lineSize(start, end);
            if (end > start && size > limit) {
                return INFEASIBLE;
            }
            return size * size;
        }

        /**
         * For every suffix of the items, the number of lines greedy line breaking produces for it
         * (the entry for the empty suffix is zero). This is also the fewest lines each suffix can
         * validly be divided into, and a suffix can validly be divided into any number of lines
         * from that count up to its item count.
         */
        int[] suffixGreedyLineCounts() {
            int itemCount = itemCount();
            int[] counts = new int[itemCount + 1];
            int lineEnd = itemCount;
            for (int start = itemCount - 1; start >= 0; start--) {
                while (lineEnd > start + 1 && lineSize(start, lineEnd - 1) > limit) {
                    lineEnd--;
                }
                counts[start] = 1 + counts[lineEnd];
            }
            return counts;
        }

        /**
         * For every {@code start}, the largest {@code end} such that the line holding items
         * {@code start..end} does not exceed the limit (or {@code start} itself if even that one
         * item overflows).
         */
        int[] fitEnds() {
            int itemCount = itemCount();
            int[] fitEnds = new int[itemCount];
            int fitEnd = 0;
            for (int start = 0; start < itemCount; start++) {
                if (fitEnd < start) {
                    fitEnd = start;
                }
                while (fitEnd + 1 < itemCount && lineSize(start, fitEnd + 1) <= limit) {
                    fitEnd++;
                }
                fitEnds[start] = fitEnd;
            }
            return fitEnds;
        }
    }

    /** One run of the balancing dynamic program. */
    private static final class Solver {
        private final LineSizes sizes;
        private final int[] fitEnds;
        /** Line ends that precede a non-zero item, ascending. */
        private final int[] nonzeroEnds;
        /** The previous row: minimum score of a division of the suffix into one fewer line. */
        private double[] prev;
        private double[] cur;
        /** Largest possible end of the first line for the row being computed. */
        private int maxEnd;
        private final int minLineCount;

        Solver(float[] itemSizes, float lineLimit, float gapBetweenItems, int minLineCount) {
            int itemCount = itemSizes.length;
            double gap = toSize(gapBetweenItems);
            double[] sums = new double[itemCount];
            boolean[] zero = new boolean[itemCount];
            double sum = 0.0;
            for (int i = 0; i < itemCount; i++) {
                double size = toSize(itemSizes[i]);
                sum += size + gap;
                sums[i] = sum;
                zero[i] = size == 0.0;
            }
            this.sizes = new LineSizes(sums, zero, gap, (double) lineLimit);
            this.minLineCount = minLineCount;
            this.fitEnds = sizes.fitEnds();
            int nonzeroCount = 0;
            for (int end = 0; end < itemCount - 1; end++) {
                if (!sizes.isZeroItem(end + 1)) {
                    nonzeroCount++;
                }
            }
            this.nonzeroEnds = new int[nonzeroCount];
            int index = 0;
            for (int end = 0; end < itemCount - 1; end++) {
                if (!sizes.isZeroItem(end + 1)) {
                    nonzeroEnds[index++] = end;
                }
            }
        }

        int[] solve() {
            int itemCount = sizes.itemCount();
            int[] suffixGreedy = sizes.suffixGreedyLineCounts();
            int lineCount = Math.max(suffixGreedy[0], Math.min(Math.max(minLineCount, 1), itemCount));

            if (lineCount == itemCount) {
                // One item per line is the only division: this covers a minimum line count of at
                // least the item count, as well as every item overflowing a line of its own.
                int[] counts = new int[itemCount];
                java.util.Arrays.fill(counts, 1);
                return counts;
            }

            // `prev[start]` is the minimum total score of any valid division of items `start..`
            // into exactly `lines - 1` lines; `cur` is the row being computed for `lines` lines.
            // `opts[(lines - 2) * itemCount + start]` records the largest `end` achieving
            // `cur[start]`, from which the chosen division is read back.
            prev = new double[itemCount];
            for (int start = 0; start < itemCount; start++) {
                prev[start] = sizes.lineCost(start, itemCount - 1);
            }
            cur = new double[itemCount];
            java.util.Arrays.fill(cur, INFEASIBLE);
            int[] opts = new int[(lineCount - 1) * itemCount];

            for (int lines = 2; lines <= lineCount; lines++) {
                // The remaining `lines - 1` lines need one item each, bounding this line's end.
                maxEnd = itemCount - lines;
                // Starts whose suffix doesn't fit in `lines` lines even with greedy breaking are
                // infeasible; they form a prefix, and excluding them keeps every solved state
                // feasible.
                int firstStart = 0;
                while (firstStart < maxEnd && suffixGreedy[firstStart] > lines) {
                    cur[firstStart] = INFEASIBLE;
                    firstStart++;
                }
                int colHi = countLessOrEqual(nonzeroEnds, maxEnd);
                fillRow(cur, opts, (lines - 2) * itemCount, firstStart, maxEnd, 0, colHi);
                double[] swap = prev;
                prev = cur;
                cur = swap;
            }

            // Read the division back out front to back.
            int[] counts = new int[lineCount];
            int start = 0;
            int index = 0;
            for (int lines = lineCount; lines >= 2; lines--) {
                int end = opts[(lines - 2) * itemCount + start];
                counts[index++] = end - start + 1;
                start = end + 1;
            }
            counts[index] = itemCount - start;
            return counts;
        }

        /**
         * Compute {@code cur[start]} and {@code opts[start]} for {@code start} in
         * {@code startLo..startHi}, where {@code cur[start]} is the minimum over valid ends
         * {@code end} of {@code lineCost(start, end) + prev[end + 1]} and {@code opts[start]} is
         * the largest {@code end} achieving that minimum.
         *
         * <p>Uses the divide-and-conquer dynamic programming optimization: over the ends
         * preceding non-zero items the largest minimizing end is non-decreasing in {@code start},
         * so solving the middle {@code start} splits the end range in two. Ends preceding a zero
         * item are constrained by the zero-sized-item rule and are not monotone this way, so the
         * (at most one) allowed such end is merged in separately.
         */
        private void fillRow(double[] row, int[] opts, int optsOffset, int startLo, int startHi, int colLo, int colHi) {
            if (startLo > startHi) {
                return;
            }
            int start = startLo + (startHi - startLo) / 2;

            // Minimize over the in-range ends preceding a non-zero item, starting from `start`
            // (the line must hold at least one item).
            int firstCol = colLo + countLess(nonzeroEnds, colLo, colHi, start);
            double minCost = INFEASIBLE;
            int minCol = -1;
            for (int col = firstCol; col < colHi; col++) {
                int end = nonzeroEnds[col];
                double lineCost = sizes.lineCost(start, end);
                if (lineCost == INFEASIBLE) {
                    // Every longer line also exceeds the limit.
                    break;
                }
                double cost = lineCost + prev[end + 1];
                // `<=` keeps the largest minimizing end, assigning the most items to the earliest
                // lines as the tie-break requires.
                if (cost <= minCost) {
                    minCost = cost;
                    minCol = col;
                }
            }

            // Merge the single end preceding a zero item that the zero-sized-item rule allows.
            int minEnd = minCol < 0 ? -1 : nonzeroEnds[minCol];
            int zeroEnd = Math.min(fitEnds[start], maxEnd);
            if (sizes.isZeroItem(zeroEnd + 1)) {
                double cost = sizes.lineCost(start, zeroEnd) + prev[zeroEnd + 1];
                if (cost < minCost || (cost == minCost && (minEnd < 0 || minEnd < zeroEnd))) {
                    minCost = cost;
                    minEnd = zeroEnd;
                }
            }

            row[start] = minCost;
            opts[optsOffset + start] = minEnd < 0 ? start : minEnd;

            // The zero-rule end is excluded from the narrowing: only the non-zero ends' minima are
            // monotone.
            if (start > startLo) {
                int leftColHi = minCol < 0 ? colHi : minCol + 1;
                fillRow(row, opts, optsOffset, startLo, start - 1, colLo, leftColHi);
            }
            if (start < startHi) {
                int rightColLo = minCol < 0 ? firstCol : minCol;
                fillRow(row, opts, optsOffset, start + 1, startHi, rightColLo, colHi);
            }
        }

        /** The number of entries in {@code values[lo..hi)} that are less than {@code value}. */
        private static int countLess(int[] values, int lo, int hi, int value) {
            int low = lo;
            int high = hi;
            while (low < high) {
                int mid = (low + high) >>> 1;
                if (values[mid] < value) {
                    low = mid + 1;
                } else {
                    high = mid;
                }
            }
            return low - lo;
        }

        /** The number of leading entries of {@code values} that are less than or equal to {@code value}. */
        private static int countLessOrEqual(int[] values, int value) {
            int low = 0;
            int high = values.length;
            while (low < high) {
                int mid = (low + high) >>> 1;
                if (values[mid] <= value) {
                    low = mid + 1;
                } else {
                    high = mid;
                }
            }
            return low;
        }
    }
}
