package dev.aika.guil.internal.grid;

/**
 * Coordinate conversions between CSS Grid lines (1-based / negative) and OriginZero lines (0-based)
 * matching Taffy v0.12.2 {@code coordinates.rs}.
 */
public final class GridCoordinates {

    private GridCoordinates() {
    }

    public static int gridLineToOriginZero(int gridLine, int explicitTrackCount) {
        int explicitLineCount = explicitTrackCount + 1;
        if (gridLine > 0) {
            return gridLine - 1;
        }
        if (gridLine < 0) {
            return gridLine + explicitLineCount;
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
