package dev.aika.guil.internal.grid;

/**
 * Coordinate conversions between CSS Grid lines (1-based / negative) and OriginZero lines (0-based)
 * matching Taffy v0.12.2 {@code coordinates.rs}.
 */
public final class GridCoordinates {

    /**
     * The maximum number of tracks in each direction from the start of the explicit grid (line 0 in
     * OriginZero coordinates), and the maximum span of a single grid item. This limits the grid to
     * {@code 2 * MAX_GRID_TRACKS} total tracks in each axis (including explicit tracks, which count
     * against the positive limit). Grids larger than this limit are clamped.
     *
     * <p>See: <a href="https://www.w3.org/TR/css-grid-1/#overlarge-grids">overlarge grids</a>.
     */
    public static final int MAX_GRID_TRACKS = 10_000;

    /** The lowest valid grid line in OriginZero coordinates. */
    public static final int MIN_OZ_LINE = -MAX_GRID_TRACKS;

    /** The highest valid grid line in OriginZero coordinates. */
    public static final int MAX_OZ_LINE = MAX_GRID_TRACKS;

    private GridCoordinates() {
    }

    /**
     * Convert into OriginZero coordinates using the specified explicit track count.
     *
     * <p>The result is clamped into the limited grid {@code [-MAX_GRID_TRACKS, MAX_GRID_TRACKS]}.
     */
    public static int gridLineToOriginZero(int gridLine, int explicitTrackCount) {
        int explicitLineCount = explicitTrackCount + 1;
        if (gridLine > 0) {
            return Math.min(gridLine - 1, MAX_OZ_LINE);
        }
        if (gridLine < 0) {
            return Math.max(gridLine + explicitLineCount, MIN_OZ_LINE);
        }
        throw new IllegalStateException("Grid line of 0 is invalid");
    }

    public static int originZeroToTrackVecIndex(int ozLine, GridTrackCounts counts) {
        int idx = tryOriginZeroToTrackVecIndex(ozLine, counts);
        if (idx < 0) {
            throw new IllegalStateException("OriginZero line out of bounds: " + ozLine);
        }
        return idx;
    }

    public static int tryOriginZeroToTrackVecIndex(int ozLine, GridTrackCounts counts) {
        if (ozLine < -counts.negativeImplicit) {
            return -1;
        }
        if (ozLine > counts.explicit + counts.positiveImplicit) {
            return -1;
        }
        return 2 * (ozLine + counts.negativeImplicit);
    }

    public static int impliedNegativeImplicitTracks(int ozLine) {
        return ozLine < 0 ? -ozLine : 0;
    }

    public static int impliedPositiveImplicitTracks(int ozLine, int explicitTrackCount) {
        return ozLine > explicitTrackCount ? (ozLine - explicitTrackCount) : 0;
    }

    public static int span(int startOz, int endOz) {
        return Math.max(endOz - startOz, 0);
    }
}
