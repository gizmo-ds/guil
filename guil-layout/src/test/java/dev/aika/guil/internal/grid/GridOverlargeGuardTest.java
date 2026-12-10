package dev.aika.guil.internal.grid;

import dev.aika.guil.Direction;
import dev.aika.guil.GridPlacement;
import dev.aika.guil.GridTemplate;
import dev.aika.guil.Length;
import dev.aika.guil.Node;
import dev.aika.guil.Track;
import dev.aika.guil.internal.MutableStyle;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Guards for overlarge grids, limited to {@code 2 * MAX_GRID_TRACKS} tracks per axis.
 *
 * <p>See: <a href="https://www.w3.org/TR/css-grid-1/#overlarge-grids">overlarge grids</a>.
 */
class GridOverlargeGuardTest {

    @Test
    void originZeroConversionClampsToLimitedGrid() {
        assertEquals(GridCoordinates.MAX_OZ_LINE, GridCoordinates.gridLineToOriginZero(20_000, 0));
        assertEquals(GridCoordinates.MAX_OZ_LINE, GridCoordinates.gridLineToOriginZero(Integer.MAX_VALUE, 0));
        assertEquals(GridCoordinates.MIN_OZ_LINE, GridCoordinates.gridLineToOriginZero(-20_000, 0));
        assertEquals(GridCoordinates.MIN_OZ_LINE, GridCoordinates.gridLineToOriginZero(Integer.MIN_VALUE, 0));
        // Within the limit the conversion is unchanged
        assertEquals(9, GridCoordinates.gridLineToOriginZero(10, 0));
        assertEquals(9, GridCoordinates.gridLineToOriginZero(-1, 9));
    }

    @Test
    void explicitTrackCountIsClamped() {
        MutableStyle style = new MutableStyle();
        style.columnTemplate = GridTemplate.of(
            GridTemplate.repeat(10_001, GridTemplate.of(GridTemplate.track(Track.px(0))))
        );

        int[] result = ExplicitGrid.computeExplicitGridSizeInAxis(
            style,
            Float.NaN,
            ExplicitGrid.AutoRepeatStrategy.MAX_REPETITIONS_THAT_DO_NOT_OVERFLOW,
            false
        );

        assertArrayEquals(new int[] { 0, GridCoordinates.MAX_GRID_TRACKS }, result);
    }

    @Test
    void explicitTrackCountAccumulationSaturates() {
        MutableStyle style = new MutableStyle();
        GridTemplate manyTracks = GridTemplate.of(
            GridTemplate.track(Track.px(1)),
            GridTemplate.track(Track.px(1))
        );
        style.columnTemplate = GridTemplate.of(
            GridTemplate.repeat(1_000_000, manyTracks),
            GridTemplate.repeat(1_000_000, manyTracks),
            GridTemplate.autoFill(GridTemplate.of(GridTemplate.track(Track.px(1))))
        );

        int[] result = ExplicitGrid.computeExplicitGridSizeInAxis(
            style,
            1_000_000.0f,
            ExplicitGrid.AutoRepeatStrategy.MAX_REPETITIONS_THAT_DO_NOT_OVERFLOW,
            false
        );

        assertArrayEquals(new int[] { 0, GridCoordinates.MAX_GRID_TRACKS }, result);
    }

    @Test
    void autoRepeatClampingPreservesTemplateSourceOrder() {
        MutableStyle autoFillFirst = new MutableStyle();
        autoFillFirst.columnTemplate = GridTemplate.of(
            GridTemplate.autoFill(GridTemplate.of(GridTemplate.track(Track.px(2)))),
            GridTemplate.repeat(10_000, GridTemplate.of(GridTemplate.track(Track.px(37))))
        );

        int[] first = ExplicitGrid.computeExplicitGridSizeInAxis(
            autoFillFirst,
            Float.NaN,
            ExplicitGrid.AutoRepeatStrategy.MAX_REPETITIONS_THAT_DO_NOT_OVERFLOW,
            false
        );
        assertArrayEquals(new int[] { 1, GridCoordinates.MAX_GRID_TRACKS }, first);

        ArrayList<GridTrack> tracks = new ArrayList<>();
        ExplicitGrid.initializeGridTracks(
            tracks,
            new GridTrackCounts(0, first[1], 0),
            first[0],
            autoFillFirst,
            false,
            index -> false
        );
        // Track 0 is preceded by the collapsed leading gutter
        assertEquals(Length.px(2), tracks.get(1).minLength);
        assertEquals(Length.px(37), tracks.get(3).minLength);

        MutableStyle countFirst = new MutableStyle();
        countFirst.columnTemplate = GridTemplate.of(
            GridTemplate.repeat(10_000, GridTemplate.of(GridTemplate.track(Track.px(37)))),
            GridTemplate.autoFill(GridTemplate.of(GridTemplate.track(Track.px(2))))
        );

        int[] second = ExplicitGrid.computeExplicitGridSizeInAxis(
            countFirst,
            Float.NaN,
            ExplicitGrid.AutoRepeatStrategy.MAX_REPETITIONS_THAT_DO_NOT_OVERFLOW,
            false
        );
        assertArrayEquals(new int[] { 0, GridCoordinates.MAX_GRID_TRACKS }, second);
    }

    @Test
    void trackInitializationNeverExceedsLimitedGrid() {
        MutableStyle style = new MutableStyle();
        style.columnTemplate = GridTemplate.of(
            GridTemplate.repeat(20_000, GridTemplate.of(GridTemplate.track(Track.px(1))))
        );

        ArrayList<GridTrack> tracks = new ArrayList<>();
        ExplicitGrid.initializeGridTracks(
            tracks,
            new GridTrackCounts(0, GridCoordinates.MAX_GRID_TRACKS, 0),
            0,
            style,
            false,
            index -> false
        );

        // 10_000 tracks, one leading gutter and one gutter after each track
        assertEquals((GridCoordinates.MAX_GRID_TRACKS * 2) + 1, tracks.size());
    }

    @Test
    void mirroredSpansAreClampedBeforeMirroring() {
        // line(-19_005) with 9_000 explicit tracks clamps to -10_000 in origin zero coordinates
        int start = GridCoordinates.gridLineToOriginZero(-19_005, 9_000);
        assertEquals(GridCoordinates.MIN_OZ_LINE, start);

        int[] mirrored = GridPlacementEngine.maybeMirror(
            new int[] { start, start + 1 },
            true,
            Direction.RTL,
            9_000
        );
        assertArrayEquals(new int[] { 18_999, 19_000 }, mirrored);
    }

    @Test
    void mirroredAxisClampBoundsSpans() {
        assertArrayEquals(
            new int[] { 18_999, 19_000 },
            GridPlacementEngine.clampSpanForAxis(new int[] { 18_999, 19_000 }, true, Direction.RTL, 9_000)
        );
        assertArrayEquals(
            new int[] { 18_999, 19_000 },
            GridPlacementEngine.clampSpanForAxis(new int[] { 25_000, 25_001 }, true, Direction.RTL, 9_000)
        );
        assertArrayEquals(
            new int[] { -10_000, -9_999 },
            GridPlacementEngine.clampSpanForAxis(new int[] { -20_000, -19_990 }, false, Direction.LTR, 0)
        );
    }

    @Test
    void oversizeSpanIsClampedDuringLayout() {
        var child = Node.leaf().editStyle(b -> b.gridColumn(GridPlacement.line(1), GridPlacement.span(20_000)));
        var grid = Node.grid(child)
            .editStyle(b -> b.autoColumns(Track.px(1)).autoRows(Track.px(1)));
        grid.computeLayout(20, 20);

        assertEquals(GridCoordinates.MAX_GRID_TRACKS, child.layout().width());
    }
}
