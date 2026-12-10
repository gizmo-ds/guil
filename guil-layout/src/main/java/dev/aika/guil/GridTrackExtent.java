package dev.aika.guil;

/**
 * Border-box relative extent {@code [start, end)} of one resolved Grid track.
 *
 * <p>Matches Taffy's {@code DetailedGridTracksInfo.positions} entry ({@code Line<f32>}): coordinates
 * are absolute inside the grid container's border box and include padding, border, gaps, alignment
 * offsets and collapsed-track effects.
 */
public record GridTrackExtent(float start, float end) {

    /** Resolved track size, i.e. {@code end - start}. */
    public float size() {
        return end - start;
    }
}
