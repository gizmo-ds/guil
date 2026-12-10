package dev.aika.guil;

import java.util.ArrayList;
import java.util.List;

/**
 * Immutable resolved track snapshot for one Grid axis, matching Taffy's
 * {@code DetailedGridTracksInfo}.
 *
 * <p>{@link #positions()} is ordered by <em>logical</em> track index: index {@code 0} is the track
 * at the start edge in writing order, so for right-to-left layouts it stays congruent with the
 * {@code grid-template-columns} order even though the coordinates themselves are physical
 * (border-box relative, increasing to the right).
 *
 * <p>{@link #lineNames()} has exactly one group per Grid line of the full grid (implicit tracks
 * included), so {@code lineNames().size() == positions().size() + 1}; group {@code i} belongs to
 * 1-based line {@code i + 1}. Only line names written in the template are reported (implicit
 * {@code <area>-start}/{@code <area>-end} names are intentionally omitted, as upstream does), and
 * groups are empty where no name was written.
 */
public record DetailedGridTracksInfo(
    int negativeImplicitTracks,
    int explicitTracks,
    int positiveImplicitTracks,
    List<GridTrackExtent> positions,
    List<List<String>> lineNames
) {

    public DetailedGridTracksInfo {
        if (negativeImplicitTracks < 0 || explicitTracks < 0 || positiveImplicitTracks < 0) {
            throw new IllegalArgumentException("Grid track counts must be non-negative");
        }
        positions = List.copyOf(positions);
        if (lineNames.size() != positions.size() + 1) {
            throw new IllegalArgumentException(
                "lineNames must hold one group per line: expected " + (positions.size() + 1)
                    + " but got " + lineNames.size());
        }
        List<List<String>> immutableNames = new ArrayList<>(lineNames.size());
        for (List<String> names : lineNames) {
            immutableNames.add(List.copyOf(names));
        }
        lineNames = List.copyOf(immutableNames);
    }

    /** Number of resolved tracks, i.e. implicit + explicit + implicit. */
    public int trackCount() {
        return positions.size();
    }

    /** Number of Grid lines spanned by {@link #positions()}, i.e. {@code trackCount() + 1}. */
    public int lineCount() {
        return positions.size() + 1;
    }

    /** Resolved size of the track at logical index {@code index}. */
    public float trackSize(int index) {
        return positions.get(index).size();
    }

    /**
     * Line names for 1-based Grid line {@code lineNumber}; empty when out of range.
     *
     * <p>Mirrors Taffy's {@code names_for_line}: implicit tracks before the explicit grid shift the
     * explicit template names, so line {@code negativeImplicitTracks + 1} is the first explicit line.
     */
    public List<String> namesForLine(int lineNumber) {
        int index = lineNumber - 1;
        return index >= 0 && index < lineNames.size() ? lineNames.get(index) : List.of();
    }

    /**
     * Resolved track list, e.g. {@code "[a] 40px [b] 60px [c]"}, or {@code "none"} when the axis has
     * no tracks — matching Taffy's {@code to_track_list_string} at zoom {@code 1}.
     */
    public String resolvedTrackList() {
        if (positions.isEmpty()) {
            return "none";
        }
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < positions.size(); i++) {
            appendLineNames(out, lineNames.get(i));
            if (out.length() > 0) {
                out.append(' ');
            }
            out.append(formatSize(positions.get(i).size())).append("px");
        }
        appendLineNames(out, lineNames.get(positions.size()));
        return out.toString();
    }

    private static void appendLineNames(StringBuilder out, List<String> names) {
        if (names.isEmpty()) {
            return;
        }
        if (out.length() > 0) {
            out.append(' ');
        }
        out.append('[');
        for (int i = 0; i < names.size(); i++) {
            if (i > 0) {
                out.append(' ');
            }
            out.append(names.get(i));
        }
        out.append(']');
    }

    private static String formatSize(float size) {
        if (size == Math.rint(size) && Math.abs(size) < 1.0e7f) {
            return Long.toString((long) size);
        }
        return Float.toString(size);
    }
}
