package dev.aika.guil;

/**
 * Named CSS Grid template area defined by positive 1-based grid lines with exclusive end lines.
 *
 * @param name        area name
 * @param rowStart    1-based inclusive start row line
 * @param rowEnd      1-based exclusive end row line ({@code > rowStart})
 * @param columnStart 1-based inclusive start column line
 * @param columnEnd   1-based exclusive end column line ({@code > columnStart})
 */
public record GridArea(String name, int rowStart, int rowEnd, int columnStart, int columnEnd) {

    /**
     * Validates area name and positive exclusive grid line bounds.
     */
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
