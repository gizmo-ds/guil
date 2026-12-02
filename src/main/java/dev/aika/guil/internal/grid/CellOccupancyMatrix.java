package dev.aika.guil.internal.grid;

import it.unimi.dsi.fastutil.bytes.ByteArrayList;

/**
 * 2D grid cell occupancy matrix backed by a primitive {@link ByteArrayList}
 * matching Taffy v0.12.2 {@code cell_occupancy.rs}.
 */
public final class CellOccupancyMatrix {

    public static final byte UNOCCUPIED = 0;
    public static final byte DEFINITELY_PLACED = 1;
    public static final byte AUTO_PLACED = 2;

    private ByteArrayList data;
    public final GridTrackCounts columns;
    public final GridTrackCounts rows;
    private int numRows;
    private int numCols;

    public CellOccupancyMatrix(GridTrackCounts columns, GridTrackCounts rows) {
        this.columns = new GridTrackCounts(columns.negativeImplicit, columns.explicit, columns.positiveImplicit);
        this.rows = new GridTrackCounts(rows.negativeImplicit, rows.explicit, rows.positiveImplicit);
        this.numRows = this.rows.len();
        this.numCols = this.columns.len();
        int total = numRows * numCols;
        this.data = new ByteArrayList(total);
        this.data.size(total);
    }

    public GridTrackCounts trackCounts(boolean isRowAxis) {
        return isRowAxis ? rows : columns;
    }

    public boolean isAreaInRange(boolean primaryIsRow, int pStart, int pEnd, int sStart, int sEnd) {
        int pLen = trackCounts(primaryIsRow).len();
        int sLen = trackCounts(!primaryIsRow).len();
        return pStart >= 0 && pEnd <= pLen && sStart >= 0 && sEnd <= sLen;
    }

    private void expandToFitRange(int rowStart, int rowEnd, int colStart, int colEnd) {
        int reqNegRows = Math.max(-rowStart, 0);
        int reqPosRows = Math.max(rowEnd - numRows, 0);
        int reqNegCols = Math.max(-colStart, 0);
        int reqPosCols = Math.max(colEnd - numCols, 0);

        int newRows = numRows + reqNegRows + reqPosRows;
        int newCols = numCols + reqNegCols + reqPosCols;
        ByteArrayList next = new ByteArrayList(newRows * newCols);
        next.size(newRows * newCols);

        for (int r = 0; r < numRows; r++) {
            int dstRow = r + reqNegRows;
            for (int c = 0; c < numCols; c++) {
                byte val = data.getByte(r * numCols + c);
                if (val != UNOCCUPIED) {
                    next.set(dstRow * newCols + (c + reqNegCols), val);
                }
            }
        }

        this.data = next;
        this.numRows = newRows;
        this.numCols = newCols;
        this.rows.negativeImplicit += reqNegRows;
        this.rows.positiveImplicit += reqPosRows;
        this.columns.negativeImplicit += reqNegCols;
        this.columns.positiveImplicit += reqPosCols;
    }

    public void markAreaAs(
        boolean primaryIsRow,
        int pOzStart,
        int pOzEnd,
        int sOzStart,
        int sOzEnd,
        byte value
    ) {
        int rowOzStart = primaryIsRow ? pOzStart : sOzStart;
        int rowOzEnd = primaryIsRow ? pOzEnd : sOzEnd;
        int colOzStart = primaryIsRow ? sOzStart : pOzStart;
        int colOzEnd = primaryIsRow ? sOzEnd : pOzEnd;

        int colStart = columns.ozLineToNextTrack(colOzStart);
        int colEnd = columns.ozLineToNextTrack(colOzEnd);
        int rowStart = rows.ozLineToNextTrack(rowOzStart);
        int rowEnd = rows.ozLineToNextTrack(rowOzEnd);

        if (!isAreaInRange(false, colStart, colEnd, rowStart, rowEnd)) {
            expandToFitRange(rowStart, rowEnd, colStart, colEnd);
            colStart = columns.ozLineToNextTrack(colOzStart);
            colEnd = columns.ozLineToNextTrack(colOzEnd);
            rowStart = rows.ozLineToNextTrack(rowOzStart);
            rowEnd = rows.ozLineToNextTrack(rowOzEnd);
        }

        for (int r = rowStart; r < rowEnd; r++) {
            for (int c = colStart; c < colEnd; c++) {
                data.set(r * numCols + c, value);
            }
        }
    }

    public boolean lineAreaIsUnoccupied(
        boolean primaryIsRow,
        int pOzStart,
        int pOzEnd,
        int sOzStart,
        int sOzEnd
    ) {
        GridTrackCounts pCounts = trackCounts(primaryIsRow);
        GridTrackCounts sCounts = trackCounts(!primaryIsRow);
        return trackAreaIsUnoccupied(
            primaryIsRow,
            pCounts.ozLineToNextTrack(pOzStart),
            pCounts.ozLineToNextTrack(pOzEnd),
            sCounts.ozLineToNextTrack(sOzStart),
            sCounts.ozLineToNextTrack(sOzEnd)
        );
    }

    public boolean trackAreaIsUnoccupied(
        boolean primaryIsRow,
        int pStart,
        int pEnd,
        int sStart,
        int sEnd
    ) {
        int rowStart = primaryIsRow ? pStart : sStart;
        int rowEnd = primaryIsRow ? pEnd : sEnd;
        int colStart = primaryIsRow ? sStart : pStart;
        int colEnd = primaryIsRow ? sEnd : pEnd;

        for (int r = rowStart; r < rowEnd; r++) {
            if (r < 0 || r >= numRows) continue;
            for (int c = colStart; c < colEnd; c++) {
                if (c < 0 || c >= numCols) continue;
                if (data.getByte(r * numCols + c) != UNOCCUPIED) {
                    return false;
                }
            }
        }
        return true;
    }

    public boolean rowIsOccupied(int rowIndex) {
        if (rowIndex < 0 || rowIndex >= numRows) return false;
        int base = rowIndex * numCols;
        for (int c = 0; c < numCols; c++) {
            if (data.getByte(base + c) != UNOCCUPIED) return true;
        }
        return false;
    }

    public boolean columnIsOccupied(int colIndex) {
        if (colIndex < 0 || colIndex >= numCols) return false;
        for (int r = 0; r < numRows; r++) {
            if (data.getByte(r * numCols + colIndex) != UNOCCUPIED) return true;
        }
        return false;
    }

    public int lastOfType(boolean trackTypeIsRow, int startAtOz, byte kind) {
        // trackType == Horizontal (false) -> search in row corresponding to startAtOz
        // trackType == Vertical (true) -> search in column corresponding to startAtOz
        GridTrackCounts otherCounts = trackCounts(!trackTypeIsRow);
        int idx = otherCounts.ozLineToNextTrack(startAtOz);
        int found = -1;
        if (!trackTypeIsRow) { // Horizontal -> iterate row idx
            if (idx >= 0 && idx < numRows) {
                int base = idx * numCols;
                for (int c = numCols - 1; c >= 0; c--) {
                    if (data.getByte(base + c) == kind) {
                        found = c;
                        break;
                    }
                }
            }
        } else { // Vertical -> iterate col idx
            if (idx >= 0 && idx < numCols) {
                for (int r = numRows - 1; r >= 0; r--) {
                    if (data.getByte(r * numCols + idx) == kind) {
                        found = r;
                        break;
                    }
                }
            }
        }
        return found < 0 ? Integer.MIN_VALUE : otherCounts.trackToPrevOzLine(found);
    }

    public int firstOfType(boolean trackTypeIsRow, int startAtOz, byte kind) {
        GridTrackCounts otherCounts = trackCounts(!trackTypeIsRow);
        int idx = otherCounts.ozLineToNextTrack(startAtOz);
        int found = -1;
        if (!trackTypeIsRow) {
            if (idx >= 0 && idx < numRows) {
                int base = idx * numCols;
                for (int c = 0; c < numCols; c++) {
                    if (data.getByte(base + c) == kind) {
                        found = c;
                        break;
                    }
                }
            }
        } else {
            if (idx >= 0 && idx < numCols) {
                for (int r = 0; r < numRows; r++) {
                    if (data.getByte(r * numCols + idx) == kind) {
                        found = r;
                        break;
                    }
                }
            }
        }
        return found < 0 ? Integer.MIN_VALUE : otherCounts.trackToPrevOzLine(found);
    }
}
