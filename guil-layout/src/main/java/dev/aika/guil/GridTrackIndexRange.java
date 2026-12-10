package dev.aika.guil;

/**
 * Half-open {@code [start, end)} range of logical Grid track indices.
 *
 * <p>Matches one entry of Taffy's {@code DetailedGridTracksInfo.collapsed_tracks} ({@code
 * Range<usize>}): indices address {@link DetailedGridTracksInfo#positions()} in logical track
 * order, {@code 0}-based.
 */
public record GridTrackIndexRange(int start, int end) {

    public GridTrackIndexRange {
        if (start < 0 || end <= start) {
            throw new IllegalArgumentException("Invalid Grid track index range: " + start + ".." + end);
        }
    }
}
