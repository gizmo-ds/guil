package dev.aika.guil;

/** Named CSS Grid area bounded by 1-based start lines (inclusive) and end lines (exclusive). */
public record GridArea(String name, int rowStart, int rowEnd, int columnStart, int columnEnd) {

    public GridArea {
        if (name == null || name.isEmpty()) {
            throw new IllegalArgumentException("GridArea name must not be null or empty");
        }
        if (rowStart < 1 || columnStart < 1 || rowEnd <= rowStart || columnEnd <= columnStart) {
            throw new IllegalArgumentException(
                "Invalid GridArea bounds: row=" + rowStart + ".." + rowEnd
                    + ", column=" + columnStart + ".." + columnEnd);
        }
    }
}
