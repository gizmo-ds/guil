package dev.aika.guil.internal.grid;

/**
 * Track counts along a single grid axis matching Taffy v0.12.2 {@code grid_track_counts.rs}.
 */
public final class GridTrackCounts {
    public int negativeImplicit;
    public int explicit;
    public int positiveImplicit;

    public GridTrackCounts() {
    }

    public GridTrackCounts(int negativeImplicit, int explicit, int positiveImplicit) {
        this.negativeImplicit = negativeImplicit;
        this.explicit = explicit;
        this.positiveImplicit = positiveImplicit;
    }

    public int len() {
        return negativeImplicit + explicit + positiveImplicit;
    }

    public int implicitStartLine() {
        return -negativeImplicit;
    }

    public int implicitEndLine() {
        return explicit + positiveImplicit;
    }

    public int ozLineToNextTrack(int ozLine) {
        return ozLine + negativeImplicit;
    }

    public int trackToPrevOzLine(int trackIdx) {
        return trackIdx - negativeImplicit;
    }
}
