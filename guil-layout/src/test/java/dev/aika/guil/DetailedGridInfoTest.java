package dev.aika.guil;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DetailedGridInfoTest {

    private static Node namedLineGrid() {
        Node child = Node.leaf().editStyle(b -> b
            .gridRow(GridPlacement.line(1), GridPlacement.line(2))
            .gridColumn(GridPlacement.line(1), GridPlacement.line(2)));
        return Node.grid(child)
            .editStyle(b -> b
                .columnTemplate(GridTemplate.of(
                    GridTemplate.line("a"), GridTemplate.track(Track.px(40)),
                    GridTemplate.line("b"), GridTemplate.track(Track.px(60)),
                    GridTemplate.line("c")))
                .rowTemplate(GridTemplate.of(
                    GridTemplate.line("a"), GridTemplate.track(Track.px(20)),
                    GridTemplate.line("b"), GridTemplate.track(Track.px(50)),
                    GridTemplate.line("c"))))
            .width(100).height(70);
    }

    @Test
    void resolvedTrackListsMatchUpstreamFormat() {
        Node grid = namedLineGrid();
        grid.computeLayout(100, 70);

        DetailedGridInfo info = grid.detailedGridInfo();
        assertNotNull(info);
        assertEquals("[a] 40px [b] 60px [c]", info.gridTemplateColumns());
        assertEquals("[a] 20px [b] 50px [c]", info.gridTemplateRows());

        DetailedGridTracksInfo columns = info.columns();
        assertEquals(2, columns.trackCount());
        assertEquals(3, columns.lineCount());
        assertEquals(List.of("a"), columns.namesForLine(1));
        assertEquals(List.of("b"), columns.namesForLine(2));
        assertEquals(List.of("c"), columns.namesForLine(3));
        assertEquals(40.0f, columns.trackSize(0), 0.01f);
        assertEquals(60.0f, columns.trackSize(1), 0.01f);

        assertEquals(1, info.items().size());
        assertEquals(new DetailedGridItemsInfo(1, 2, 1, 2), info.items().get(0));
        Rect area = info.itemGridArea(0);
        assertNotNull(area);
        assertEquals(0.0f, area.x(), 0.01f);
        assertEquals(0.0f, area.y(), 0.01f);
        assertEquals(40.0f, area.width(), 0.01f);
        assertEquals(20.0f, area.height(), 0.01f);
    }

    @Test
    void emptyGridWithOnlyOutOfFlowChildrenResolvesToNone() {
        Node absolute = Node.leaf().size(10, 10).absolute().left(0).top(0);
        Node grid = Node.grid(absolute).width(50).height(40);
        grid.computeLayout(50, 40);

        DetailedGridInfo info = grid.detailedGridInfo();
        assertNotNull(info);
        assertEquals("none", info.gridTemplateColumns());
        assertEquals("none", info.gridTemplateRows());
        assertTrue(info.items().isEmpty());
        assertNull(info.itemGridArea(0));
        assertNull(info.itemGridArea(-1));
        // No tracks at all: no collapsed ranges, and one content-aligned Grid line per axis.
        assertTrue(info.columns().collapsedTracks().isEmpty());
        assertTrue(info.rows().collapsedTracks().isEmpty());
        assertEquals(0.0f, info.columns().emptyAxisLine(), 0.01f);
        assertEquals(0.0f, info.rows().emptyAxisLine(), 0.01f);
    }

    @Test
    void emptyGridAxisLineFollowsContentAlignment() {
        // An empty axis still has a single Grid line, moved by align-content/justify-content.
        Node absolute = Node.leaf().size(10, 10).absolute().left(0).top(0);
        Node grid = Node.grid(absolute)
            .editStyle(b -> b.justifyContent(Justify.CENTER).alignContent(Justify.CENTER))
            .width(50).height(40);
        grid.computeLayout(50, 40);

        DetailedGridInfo info = grid.detailedGridInfo();
        assertNotNull(info);
        assertEquals("none", info.gridTemplateColumns());
        assertEquals("none", info.gridTemplateRows());
        assertEquals(25.0f, info.columns().emptyAxisLine(), 0.01f);
        assertEquals(20.0f, info.rows().emptyAxisLine(), 0.01f);
    }

    @Test
    void nonEmptyAxisHasNoEmptyAxisLine() {
        Node grid = namedLineGrid();
        grid.computeLayout(100, 70);

        DetailedGridInfo info = grid.detailedGridInfo();
        assertNotNull(info);
        assertTrue(Float.isNaN(info.columns().emptyAxisLine()));
        assertTrue(Float.isNaN(info.rows().emptyAxisLine()));
        assertTrue(info.columns().collapsedTracks().isEmpty());
        assertTrue(info.rows().collapsedTracks().isEmpty());
    }

    @Test
    void collapsedAutoFitTracksReportLogicalRanges() {
        // 90px fits exactly three 30px auto-fit columns; only the first is occupied, so the trailing
        // two collapse (upstream: a single merged range, since collapsed tracks are adjacent).
        Node child = Node.leaf().editStyle(b -> b
            .gridRow(GridPlacement.line(1), GridPlacement.line(2))
            .gridColumn(GridPlacement.line(1), GridPlacement.line(2)));
        Node grid = Node.grid(child)
            .editStyle(b -> b
                .columnTemplate(GridTemplate.of(GridTemplate.autoFit(GridTemplate.of(
                    GridTemplate.track(Track.px(30))))))
                .rowTemplate(GridTemplate.of(GridTemplate.track(Track.px(30)))))
            .width(90).height(30);
        grid.computeLayout(90, 30);

        DetailedGridInfo info = grid.detailedGridInfo();
        assertNotNull(info);
        assertEquals("30px 0px 0px", info.gridTemplateColumns());
        assertEquals(List.of(new GridTrackIndexRange(1, 3)), info.columns().collapsedTracks());
        assertTrue(info.rows().collapsedTracks().isEmpty());
    }

    @Test
    void rtlCollapsedAutoFitTracksKeepLogicalRanges() {
        // Same grid under RTL: the logical track list is mirrored, but the collapsed range is
        // reported in logical order, so the trailing logical tracks are still the collapsed ones.
        Node child = Node.leaf().editStyle(b -> b
            .gridRow(GridPlacement.line(1), GridPlacement.line(2))
            .gridColumn(GridPlacement.line(1), GridPlacement.line(2)));
        Node grid = Node.grid(child)
            .editStyle(b -> b
                .direction(Direction.RTL)
                .columnTemplate(GridTemplate.of(GridTemplate.autoFit(GridTemplate.of(
                    GridTemplate.track(Track.px(30))))))
                .rowTemplate(GridTemplate.of(GridTemplate.track(Track.px(30)))))
            .width(90).height(30);
        grid.computeLayout(90, 30);

        DetailedGridInfo info = grid.detailedGridInfo();
        assertNotNull(info);
        assertEquals("30px 0px 0px", info.gridTemplateColumns());
        assertEquals(List.of(new GridTrackIndexRange(1, 3)), info.columns().collapsedTracks());
        // The occupied logical track sits on the physical right edge.
        assertEquals(60.0f, info.columns().positions().get(0).start(), 0.01f);
        assertEquals(90.0f, info.columns().positions().get(0).end(), 0.01f);
        Rect area = info.itemGridArea(0);
        assertNotNull(area);
        assertEquals(60.0f, area.x(), 0.01f);
        assertEquals(30.0f, area.width(), 0.01f);
    }

    @Test
    void rtlColumnsKeepLogicalOrderWhileAreasStayPhysical() {
        Node child = Node.leaf().editStyle(b -> b
            .gridRow(GridPlacement.line(1), GridPlacement.line(2))
            .gridColumn(GridPlacement.line(1), GridPlacement.line(2)));
        Node grid = Node.grid(child)
            .editStyle(b -> b
                .direction(Direction.RTL)
                .columnTracks(Track.px(40), Track.px(60))
                .rowTracks(Track.px(50)))
            .width(100).height(50);
        grid.computeLayout(100, 50);

        DetailedGridInfo info = grid.detailedGridInfo();
        assertNotNull(info);

        // Logical order: the 40px start-edge track comes first even though it sits on the right.
        assertEquals("40px 60px", info.gridTemplateColumns());
        GridTrackExtent startTrack = info.columns().positions().get(0);
        GridTrackExtent secondTrack = info.columns().positions().get(1);
        assertEquals(60.0f, startTrack.start(), 0.01f);
        assertEquals(100.0f, startTrack.end(), 0.01f);
        assertEquals(0.0f, secondTrack.start(), 0.01f);
        assertEquals(60.0f, secondTrack.end(), 0.01f);

        // Item lines are logical (1..2), and the resolved area is the physical rightmost track.
        assertEquals(new DetailedGridItemsInfo(1, 2, 1, 2), info.items().get(0));
        Rect area = info.itemGridArea(0);
        assertNotNull(area);
        assertEquals(60.0f, area.x(), 0.01f);
        assertEquals(40.0f, area.width(), 0.01f);
        assertEquals(50.0f, area.height(), 0.01f);
    }

    @Test
    void snapshotFollowsLastCommittedLayout() {
        Node grid = namedLineGrid();
        grid.computeLayout(100, 70);
        DetailedGridInfo committed = grid.detailedGridInfo();
        long revision = grid.layoutRevision();
        assertNotNull(committed);

        // Cache-hit / clean-input pass: no new snapshot is built, the committed one is reused.
        grid.computeLayout(100, 70);
        assertSame(committed, grid.detailedGridInfo());
        assertEquals(revision, grid.layoutRevision());

        // Style mutation alone does not change the published snapshot, just like layout().
        grid.width(120);
        assertSame(committed, grid.detailedGridInfo());

        // The next successful layout publishes a new snapshot (new instance, new geometry).
        grid.computeLayout(120, 70);
        DetailedGridInfo next = grid.detailedGridInfo();
        assertNotNull(next);
        assertEquals("[a] 40px [b] 60px [c]", next.gridTemplateColumns());
    }

    @Test
    void hiddenLayoutClearsSnapshot() {
        Node grid = namedLineGrid();
        grid.computeLayout(100, 70);
        assertNotNull(grid.detailedGridInfo());

        grid.display(Display.NONE);
        grid.computeLayout(100, 70);
        assertNull(grid.detailedGridInfo());
        assertEquals(0.0f, grid.layout().width(), 0.0f);
    }

    @Test
    void formerGridClearsSnapshotWhenAnotherAlgorithmRuns() {
        Node grid = namedLineGrid();
        grid.computeLayout(100, 70);
        assertNotNull(grid.detailedGridInfo());

        grid.display(Display.FLEX);
        grid.computeLayout(100, 70);
        assertNull(grid.detailedGridInfo());
    }

    @Test
    void childlessGridIsMeasuredAsLeafAndHasNoSnapshot() {
        Node grid = Node.grid().width(100).height(50);
        grid.computeLayout(100, 50);
        assertNull(grid.detailedGridInfo());
    }

    @Test
    void rollbackKeepsPreviousSnapshot() {
        boolean[] fail = {false};
        Node child = Node.leaf(input -> {
            if (fail[0]) {
                throw new IllegalStateException("measure failed");
            }
            return new Size(10, 10);
        });
        Node grid = Node.grid(child)
            .editStyle(b -> b.columnTracks(Track.auto()).rowTracks(Track.auto()));
        grid.computeLayout();
        DetailedGridInfo committed = grid.detailedGridInfo();
        long revision = grid.layoutRevision();
        assertNotNull(committed);
        assertNotNull(grid.layout());

        fail[0] = true;
        child.editStyle(b -> b.marginTop(Length.px(1)));
        assertThrows(IllegalStateException.class, () -> grid.computeLayout(60, 60));

        assertSame(committed, grid.detailedGridInfo());
        assertEquals(revision, grid.layoutRevision());
    }

    @Test
    void rtlImplicitColumnsKeepLogicalOrderAndAreas() {
        // Mirrors upstream grid_placement_auto_negative__border_box_rtl: two explicit 40px columns
        // and two auto implicit columns created by a negative placement.
        Node first = Node.leaf().editStyle(b -> b
            .gridRow(GridPlacement.line(1), GridPlacement.auto())
            .gridColumn(GridPlacement.line(-5), GridPlacement.auto()));
        Node auto = Node.leaf();
        Node second = Node.leaf().editStyle(s -> s.gridRow(GridPlacement.line(2), GridPlacement.auto()));
        Node grid = Node.grid(first, auto, second).editStyle(s -> s
            .direction(Direction.RTL)
            .columnTracks(Track.px(40), Track.px(40))
            .rowTracks(Track.px(40), Track.px(40)))
            .width(120).height(120);
        grid.computeLayout(120, 120);

        DetailedGridInfo info = grid.detailedGridInfo();
        assertNotNull(info);

        // Logical order: the implicit columns that sit before the explicit grid come first.
        assertEquals("20px 20px 40px 40px", info.gridTemplateColumns());
        assertEquals(2, info.columns().negativeImplicitTracks());
        assertEquals(2, info.columns().explicitTracks());
        assertEquals(0, info.columns().positiveImplicitTracks());

        assertEquals(100.0f, info.columns().positions().get(0).start(), 0.01f);
        assertEquals(120.0f, info.columns().positions().get(0).end(), 0.01f);
        assertEquals(80.0f, info.columns().positions().get(1).start(), 0.01f);
        assertEquals(40.0f, info.columns().positions().get(2).start(), 0.01f);
        assertEquals(0.0f, info.columns().positions().get(3).start(), 0.01f);

        assertEquals(new DetailedGridItemsInfo(1, 2, 1, 2), info.items().get(0));
        assertEquals(new DetailedGridItemsInfo(1, 2, 2, 3), info.items().get(1));
        assertEquals(new DetailedGridItemsInfo(2, 3, 1, 2), info.items().get(2));

        Rect area = info.itemGridArea(0);
        assertNotNull(area);
        assertEquals(100.0f, area.x(), 0.01f);
        assertEquals(20.0f, area.width(), 0.01f);
        assertEquals(40.0f, area.height(), 0.01f);
    }
}
