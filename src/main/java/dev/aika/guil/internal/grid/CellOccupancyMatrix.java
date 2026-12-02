package dev.aika.guil.internal.grid;

import it.unimi.dsi.fastutil.bytes.ByteArrayList;

import java.util.ArrayList;

/**
 * 2D grid cell occupancy matrix backed by a primitive {@link ByteArrayList}
 * matching Taffy v0.12.2 {@code cell_occupancy.rs}.
 *
 * <p>Ordinary grids use the dense byte matrix. Grids whose dense area would be
 * large (or whose area overflows an {@code int}) switch to immutable
 * origin-zero placement rectangles. Placement guarantees that definite items
 * are marked first and every auto-placed item is checked unoccupied before it
 * is marked, so sparse rectangles never need last-write-wins cleanup.</p>
 */
public final class CellOccupancyMatrix {

    public static final byte UNOCCUPIED = 0;
    public static final byte DEFINITELY_PLACED = 1;
    public static final byte AUTO_PLACED = 2;

    /** Maximum number of cells allocated eagerly for the dense representation. */
    private static final long DENSE_CELL_LIMIT = 1L << 20;

    private ByteArrayList data;
    private ArrayList<OccupiedArea> sparseAreas;
    public final GridTrackCounts columns;
    public final GridTrackCounts rows;
    private int numRows;
    private int numCols;

    public CellOccupancyMatrix(GridTrackCounts columns, GridTrackCounts rows) {
        this.columns = new GridTrackCounts(columns.negativeImplicit, columns.explicit, columns.positiveImplicit);
        this.rows = new GridTrackCounts(rows.negativeImplicit, rows.explicit, rows.positiveImplicit);
        long rowCount = (long) this.rows.negativeImplicit + this.rows.explicit + this.rows.positiveImplicit;
        long colCount = (long) this.columns.negativeImplicit + this.columns.explicit + this.columns.positiveImplicit;
        if (this.rows.negativeImplicit < 0 || this.rows.explicit < 0 || this.rows.positiveImplicit < 0
            || this.columns.negativeImplicit < 0 || this.columns.explicit < 0 || this.columns.positiveImplicit < 0
            || rowCount > Integer.MAX_VALUE || colCount > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Grid track count overflow: " + rowCount + " x " + colCount);
        }
        this.numRows = (int) rowCount;
        this.numCols = (int) colCount;
        long total = rowCount * colCount;
        if (total > DENSE_CELL_LIMIT) {
            this.sparseAreas = new ArrayList<>();
        } else {
            int totalCells = (int) total;
            this.data = new ByteArrayList(totalCells);
            this.data.size(totalCells);
        }
    }

    public GridTrackCounts trackCounts(boolean isRowAxis) {
        return isRowAxis ? rows : columns;
    }

    public boolean isAreaInRange(boolean primaryIsRow, int pStart, int pEnd, int sStart, int sEnd) {
        int pLen = trackCounts(primaryIsRow).len();
        int sLen = trackCounts(!primaryIsRow).len();
        return pStart >= 0 && pEnd <= pLen && sStart >= 0 && sEnd <= sLen;
    }

    /**
     * Expands the matrix so the given track ranges fit. Sparse rectangles use
     * origin-zero lines, so they stay valid when negative implicit tracks grow.
     */
    private void expandToFitRange(int rowStart, int rowEnd, int colStart, int colEnd) {
        long reqNegRows = Math.max(-(long) rowStart, 0);
        long reqPosRows = Math.max((long) rowEnd - numRows, 0);
        long reqNegCols = Math.max(-(long) colStart, 0);
        long reqPosCols = Math.max((long) colEnd - numCols, 0);

        long newRows = (long) numRows + reqNegRows + reqPosRows;
        long newCols = (long) numCols + reqNegCols + reqPosCols;
        if (newRows > Integer.MAX_VALUE || newCols > Integer.MAX_VALUE) {
            throw new IllegalArgumentException(
                "Grid track count overflow after expansion: " + newRows + " x " + newCols
            );
        }
        long newArea = newRows * newCols;

        if (data != null && newArea > DENSE_CELL_LIMIT) {
            migrateToSparse();
        }

        if (data != null) {
            int area = (int) newArea;
            ByteArrayList next = new ByteArrayList(area);
            next.size(area);
            for (int r = 0; r < numRows; r++) {
                int srcBase = r * numCols;
                int dstBase = (int) (r + reqNegRows) * (int) newCols + (int) reqNegCols;
                for (int c = 0; c < numCols; c++) {
                    byte val = data.getByte(srcBase + c);
                    if (val != UNOCCUPIED) {
                        next.set(dstBase + c, val);
                    }
                }
            }
            this.data = next;
        }

        this.numRows = (int) newRows;
        this.numCols = (int) newCols;
        this.rows.negativeImplicit += (int) reqNegRows;
        this.rows.positiveImplicit += (int) reqPosRows;
        this.columns.negativeImplicit += (int) reqNegCols;
        this.columns.positiveImplicit += (int) reqPosCols;
    }

    private void migrateToSparse() {
        ArrayList<OccupiedArea> areas = new ArrayList<>();
        if (data.isEmpty()) {
            this.sparseAreas = areas;
            this.data = null;
            return;
        }
        for (int r = 0; r < numRows; r++) {
            int rowStartOz = rows.trackToPrevOzLine(r);
            int rowEndOz = rows.trackToPrevOzLine(r + 1);
            int base = r * numCols;
            int c = 0;
            while (c < numCols) {
                byte kind = data.getByte(base + c);
                if (kind == UNOCCUPIED) {
                    c++;
                    continue;
                }
                int start = c;
                do {
                    c++;
                } while (c < numCols && data.getByte(base + c) == kind);
                areas.add(new OccupiedArea(
                    rowStartOz, rowEndOz,
                    columns.trackToPrevOzLine(start), columns.trackToPrevOzLine(c),
                    kind
                ));
            }
        }
        this.sparseAreas = areas;
        this.data = null;
    }

    public void markAreaAs(
        boolean primaryIsRow,
        int pOzStart,
        int pOzEnd,
        int sOzStart,
        int sOzEnd,
        byte value
    ) {
        checkPlacementState(value);
        int rowStartOz = primaryIsRow ? pOzStart : sOzStart;
        int rowEndOz = primaryIsRow ? pOzEnd : sOzEnd;
        int colStartOz = primaryIsRow ? sOzStart : pOzStart;
        int colEndOz = primaryIsRow ? sOzEnd : pOzEnd;

        int colStart = columns.ozLineToNextTrack(colStartOz);
        int colEnd = columns.ozLineToNextTrack(colEndOz);
        int rowStart = rows.ozLineToNextTrack(rowStartOz);
        int rowEnd = rows.ozLineToNextTrack(rowEndOz);

        if (!isAreaInRange(false, colStart, colEnd, rowStart, rowEnd)) {
            expandToFitRange(rowStart, rowEnd, colStart, colEnd);
            colStart = columns.ozLineToNextTrack(colStartOz);
            colEnd = columns.ozLineToNextTrack(colEndOz);
            rowStart = rows.ozLineToNextTrack(rowStartOz);
            rowEnd = rows.ozLineToNextTrack(rowEndOz);
        }

        if (data != null) {
            for (int r = rowStart; r < rowEnd; r++) {
                int base = r * numCols;
                for (int c = colStart; c < colEnd; c++) {
                    data.set(base + c, value);
                }
            }
        } else if (rowStartOz < rowEndOz && colStartOz < colEndOz) {
            sparseAreas.add(new OccupiedArea(rowStartOz, rowEndOz, colStartOz, colEndOz, value));
        }
    }

    public boolean lineAreaIsUnoccupied(
        boolean primaryIsRow,
        int pOzStart,
        int pOzEnd,
        int sOzStart,
        int sOzEnd
    ) {
        int rowStartOz = primaryIsRow ? pOzStart : sOzStart;
        int rowEndOz = primaryIsRow ? pOzEnd : sOzEnd;
        int colStartOz = primaryIsRow ? sOzStart : pOzStart;
        int colEndOz = primaryIsRow ? sOzEnd : pOzEnd;
        if (data == null) {
            return sparseAreaIsUnoccupied(rowStartOz, rowEndOz, colStartOz, colEndOz);
        }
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

        if (data == null) {
            return sparseAreaIsUnoccupied(
                rows.trackToPrevOzLine(rowStart), rows.trackToPrevOzLine(rowEnd),
                columns.trackToPrevOzLine(colStart), columns.trackToPrevOzLine(colEnd)
            );
        }
        for (int r = rowStart; r < rowEnd; r++) {
            if (r < 0 || r >= numRows) continue;
            int base = r * numCols;
            for (int c = colStart; c < colEnd; c++) {
                if (c < 0 || c >= numCols) continue;
                if (data.getByte(base + c) != UNOCCUPIED) {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean sparseAreaIsUnoccupied(int rowStartOz, int rowEndOz, int colStartOz, int colEndOz) {
        if (rowStartOz >= rowEndOz || colStartOz >= colEndOz) {
            return true;
        }
        for (int i = 0; i < sparseAreas.size(); i++) {
            if (sparseAreas.get(i).intersects(rowStartOz, rowEndOz, colStartOz, colEndOz)) {
                return false;
            }
        }
        return true;
    }

    public boolean rowIsOccupied(int rowIndex) {
        if (rowIndex < 0 || rowIndex >= numRows) return false;
        if (data != null) {
            int base = rowIndex * numCols;
            for (int c = 0; c < numCols; c++) {
                if (data.getByte(base + c) != UNOCCUPIED) return true;
            }
            return false;
        }
        int rowOz = rows.trackToPrevOzLine(rowIndex);
        for (int i = 0; i < sparseAreas.size(); i++) {
            OccupiedArea area = sparseAreas.get(i);
            if (area.rowStart <= rowOz && rowOz < area.rowEnd) return true;
        }
        return false;
    }

    public boolean columnIsOccupied(int colIndex) {
        if (colIndex < 0 || colIndex >= numCols) return false;
        if (data != null) {
            for (int r = 0; r < numRows; r++) {
                if (data.getByte(r * numCols + colIndex) != UNOCCUPIED) return true;
            }
            return false;
        }
        int colOz = columns.trackToPrevOzLine(colIndex);
        for (int i = 0; i < sparseAreas.size(); i++) {
            OccupiedArea area = sparseAreas.get(i);
            if (area.colStart <= colOz && colOz < area.colEnd) return true;
        }
        return false;
    }

    public int lastOfType(boolean trackTypeIsRow, int startAtOz, byte kind) {
        checkPlacementState(kind);
        // trackType == Horizontal (false) -> search in row corresponding to startAtOz
        // trackType == Vertical (true) -> search in column corresponding to startAtOz
        GridTrackCounts otherCounts = trackCounts(!trackTypeIsRow);
        int idx = otherCounts.ozLineToNextTrack(startAtOz);
        int found;
        if (data != null) {
            found = -1;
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
        } else {
            found = sparseLineEdgeOfType(!trackTypeIsRow, startAtOz, kind, true);
        }
        return found < 0 ? Integer.MIN_VALUE : otherCounts.trackToPrevOzLine(found);
    }

    public int firstOfType(boolean trackTypeIsRow, int startAtOz, byte kind) {
        checkPlacementState(kind);
        GridTrackCounts otherCounts = trackCounts(!trackTypeIsRow);
        int idx = otherCounts.ozLineToNextTrack(startAtOz);
        int found;
        if (data != null) {
            found = -1;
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
        } else {
            found = sparseLineEdgeOfType(!trackTypeIsRow, startAtOz, kind, false);
        }
        return found < 0 ? Integer.MIN_VALUE : otherCounts.trackToPrevOzLine(found);
    }

    private int sparseLineEdgeOfType(boolean rowAxis, int lineOz, byte kind, boolean fromEnd) {
        GridTrackCounts searchCounts = trackCounts(!rowAxis);
        int found = -1;
        for (int i = 0; i < sparseAreas.size(); i++) {
            OccupiedArea area = sparseAreas.get(i);
            if (area.kind != kind) continue;
            int candidateOz;
            if (rowAxis) {
                if (lineOz < area.rowStart || lineOz >= area.rowEnd) continue;
                candidateOz = fromEnd ? area.colEnd - 1 : area.colStart;
            } else {
                if (lineOz < area.colStart || lineOz >= area.colEnd) continue;
                candidateOz = fromEnd ? area.rowEnd - 1 : area.rowStart;
            }
            int candidate = searchCounts.ozLineToNextTrack(candidateOz);
            if (candidate < 0) continue;
            if (found == -1 || (fromEnd ? candidate > found : candidate < found)) {
                found = candidate;
            }
        }
        return found;
    }

    private static void checkPlacementState(byte state) {
        if (state != DEFINITELY_PLACED && state != AUTO_PLACED) {
            throw new IllegalArgumentException("Expected a placement state, got: " + state);
        }
    }

    private record OccupiedArea(int rowStart, int rowEnd, int colStart, int colEnd, byte kind) {
        boolean intersects(int otherRowStart, int otherRowEnd, int otherColStart, int otherColEnd) {
            return rowStart < otherRowEnd && rowEnd > otherRowStart
                && colStart < otherColEnd && colEnd > otherColStart;
        }
    }
}
