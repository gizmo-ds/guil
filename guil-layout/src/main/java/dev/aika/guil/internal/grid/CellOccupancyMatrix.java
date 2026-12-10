package dev.aika.guil.internal.grid;

import java.util.ArrayList;

/**
 * 2D grid cell occupancy matrix matching Taffy v0.12.2 {@code cell_occupancy.rs}.
 */
public final class CellOccupancyMatrix {

    public static final byte UNOCCUPIED = 0;
    public static final byte DEFINITELY_PLACED = 1;
    public static final byte AUTO_PLACED = 2;

    private static final long DENSE_CELL_LIMIT = 1L << 20;

    private byte[] data;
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
            this.data = new byte[(int) total];
        }
    }

    public GridTrackCounts trackCounts(boolean isRowAxis) {
        return isRowAxis ? rows : columns;
    }

    public boolean isAreaInRange(boolean primaryIsRow, int pStart, int pEnd, int sStart, int sEnd) {
        return pStart >= 0 && pEnd <= trackCounts(primaryIsRow).len()
            && sStart >= 0 && sEnd <= trackCounts(!primaryIsRow).len();
    }

    private void expandToFitRange(int rowStart, int rowEnd, int colStart, int colEnd) {
        long reqNegRows = Math.max(-(long) rowStart, 0L);
        long reqPosRows = Math.max((long) rowEnd - numRows, 0L);
        long reqNegCols = Math.max(-(long) colStart, 0L);
        long reqPosCols = Math.max((long) colEnd - numCols, 0L);

        long newRows = (long) numRows + reqNegRows + reqPosRows;
        long newCols = (long) numCols + reqNegCols + reqPosCols;
        if (newRows > Integer.MAX_VALUE || newCols > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Grid track count overflow after expansion: " + newRows + " x " + newCols);
        }
        long newArea = newRows * newCols;

        if (data != null && newArea > DENSE_CELL_LIMIT) {
            migrateToSparse();
        }
        if (data != null) {
            byte[] next = new byte[(int) newArea];
            int nc = (int) newCols;
            int negR = (int) reqNegRows;
            int negC = (int) reqNegCols;
            for (int r = 0; r < numRows; r++) {
                System.arraycopy(data, r * numCols, next, (r + negR) * nc + negC, numCols);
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
        for (int r = 0; r < numRows; r++) {
            int rowStartOz = rows.trackToPrevOzLine(r);
            int rowEndOz = rows.trackToPrevOzLine(r + 1);
            int base = r * numCols;
            int c = 0;
            while (c < numCols) {
                byte kind = data[base + c];
                if (kind == UNOCCUPIED) { c++; continue; }
                int start = c;
                do { c++; } while (c < numCols && data[base + c] == kind);
                areas.add(new OccupiedArea(rowStartOz, rowEndOz, columns.trackToPrevOzLine(start), columns.trackToPrevOzLine(c), kind));
            }
        }
        this.sparseAreas = areas;
        this.data = null;
    }

    public void markAreaAs(boolean primaryIsRow, int pOzStart, int pOzEnd, int sOzStart, int sOzEnd, byte value) {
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
                    data[base + c] = value;
                }
            }
        } else if (rowStartOz < rowEndOz && colStartOz < colEndOz) {
            sparseAreas.add(new OccupiedArea(rowStartOz, rowEndOz, colStartOz, colEndOz, value));
        }
    }

    public boolean lineAreaIsUnoccupied(boolean primaryIsRow, int pOzStart, int pOzEnd, int sOzStart, int sOzEnd) {
        int rowStartOz = primaryIsRow ? pOzStart : sOzStart;
        int rowEndOz = primaryIsRow ? pOzEnd : sOzEnd;
        int colStartOz = primaryIsRow ? sOzStart : pOzStart;
        int colEndOz = primaryIsRow ? sOzEnd : pOzEnd;
        if (data == null) {
            return sparseAreaIsUnoccupied(rowStartOz, rowEndOz, colStartOz, colEndOz);
        }
        return trackAreaIsUnoccupied(
            false,
            columns.ozLineToNextTrack(colStartOz), columns.ozLineToNextTrack(colEndOz),
            rows.ozLineToNextTrack(rowStartOz), rows.ozLineToNextTrack(rowEndOz)
        );
    }

    public boolean trackAreaIsUnoccupied(boolean primaryIsRow, int pStart, int pEnd, int sStart, int sEnd) {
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
        int r0 = Math.max(rowStart, 0), r1 = Math.min(rowEnd, numRows);
        int c0 = Math.max(colStart, 0), c1 = Math.min(colEnd, numCols);
        for (int r = r0; r < r1; r++) {
            int base = r * numCols;
            for (int c = c0; c < c1; c++) {
                if (data[base + c] != UNOCCUPIED) return false;
            }
        }
        return true;
    }

    private boolean sparseAreaIsUnoccupied(int rowStartOz, int rowEndOz, int colStartOz, int colEndOz) {
        if (rowStartOz >= rowEndOz || colStartOz >= colEndOz) return true;
        for (OccupiedArea area : sparseAreas) {
            if (area.rowStart < rowEndOz && area.rowEnd > rowStartOz
                && area.colStart < colEndOz && area.colEnd > colStartOz) {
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
                if (data[base + c] != UNOCCUPIED) return true;
            }
            return false;
        }
        int rowOz = rows.trackToPrevOzLine(rowIndex);
        for (OccupiedArea area : sparseAreas) {
            if (area.rowStart <= rowOz && rowOz < area.rowEnd) return true;
        }
        return false;
    }

    public boolean columnIsOccupied(int colIndex) {
        if (colIndex < 0 || colIndex >= numCols) return false;
        if (data != null) {
            for (int r = 0; r < numRows; r++) {
                if (data[r * numCols + colIndex] != UNOCCUPIED) return true;
            }
            return false;
        }
        int colOz = columns.trackToPrevOzLine(colIndex);
        for (OccupiedArea area : sparseAreas) {
            if (area.colStart <= colOz && colOz < area.colEnd) return true;
        }
        return false;
    }

    public int lastOfType(boolean trackTypeIsRow, int startAtOz, byte kind) {
        return edgeOfType(trackTypeIsRow, startAtOz, kind, true);
    }

    public int firstOfType(boolean trackTypeIsRow, int startAtOz, byte kind) {
        return edgeOfType(trackTypeIsRow, startAtOz, kind, false);
    }

    private int edgeOfType(boolean trackTypeIsRow, int startAtOz, byte kind, boolean fromEnd) {
        checkPlacementState(kind);
        GridTrackCounts otherCounts = trackCounts(!trackTypeIsRow);
        int idx = otherCounts.ozLineToNextTrack(startAtOz);
        int found = -1;
        if (data != null) {
            if (!trackTypeIsRow) {
                if (idx >= 0 && idx < numRows) {
                    int base = idx * numCols;
                    for (int c = fromEnd ? numCols - 1 : 0; fromEnd ? c >= 0 : c < numCols; c += fromEnd ? -1 : 1) {
                        if (data[base + c] == kind) { found = c; break; }
                    }
                }
            } else if (idx >= 0 && idx < numCols) {
                for (int r = fromEnd ? numRows - 1 : 0; fromEnd ? r >= 0 : r < numRows; r += fromEnd ? -1 : 1) {
                    if (data[r * numCols + idx] == kind) { found = r; break; }
                }
            }
        } else {
            boolean rowAxis = !trackTypeIsRow;
            GridTrackCounts searchCounts = trackCounts(!rowAxis);
            for (OccupiedArea area : sparseAreas) {
                if (area.kind != kind) continue;
                int candidateOz;
                if (rowAxis) {
                    if (startAtOz < area.rowStart || startAtOz >= area.rowEnd) continue;
                    candidateOz = fromEnd ? area.colEnd - 1 : area.colStart;
                } else {
                    if (startAtOz < area.colStart || startAtOz >= area.colEnd) continue;
                    candidateOz = fromEnd ? area.rowEnd - 1 : area.rowStart;
                }
                int candidate = searchCounts.ozLineToNextTrack(candidateOz);
                if (candidate >= 0 && (found == -1 || (fromEnd ? candidate > found : candidate < found))) {
                    found = candidate;
                }
            }
        }
        return found < 0 ? Integer.MIN_VALUE : otherCounts.trackToPrevOzLine(found);
    }

    private static void checkPlacementState(byte state) {
        if (state != DEFINITELY_PLACED && state != AUTO_PLACED) {
            throw new IllegalArgumentException("Expected a placement state, got: " + state);
        }
    }

    private static final class OccupiedArea {
        final int rowStart, rowEnd, colStart, colEnd;
        final byte kind;

        OccupiedArea(int rowStart, int rowEnd, int colStart, int colEnd, byte kind) {
            this.rowStart = rowStart;
            this.rowEnd = rowEnd;
            this.colStart = colStart;
            this.colEnd = colEnd;
            this.kind = kind;
        }
    }
}
