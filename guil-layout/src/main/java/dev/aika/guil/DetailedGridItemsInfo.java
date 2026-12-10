package dev.aika.guil;

/**
 * Grid area of one in-flow Grid item, expressed as 1-based Grid lines (end lines exclusive).
 *
 * <p>Equivalent to Taffy's {@code DetailedGridItemsInfo}: {@code row_start}/{@code row_end} are
 * 1-based lines in the full grid (implicit tracks included), so a single-track item at the first
 * row is {@code rowStart == 1, rowEnd == 2}. Absolutely positioned children are not Grid items and
 * therefore never appear here.
 */
public record DetailedGridItemsInfo(int rowStart, int rowEnd, int columnStart, int columnEnd) {

    public DetailedGridItemsInfo {
        if (rowStart < 1 || columnStart < 1 || rowEnd <= rowStart || columnEnd <= columnStart) {
            throw new IllegalArgumentException(
                "Invalid Grid item area: row=" + rowStart + ".." + rowEnd
                    + ", column=" + columnStart + ".." + columnEnd);
        }
    }
}
