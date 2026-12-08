package dev.aika.guil;

import dev.aika.guil.internal.grid.CellOccupancyMatrix;
import dev.aika.guil.internal.grid.GridTrackCounts;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GridLayoutTest {

    @Test
    void absoluteItemSplitsBothInsetsBetweenAutoMargins() {
        var child = Node.leaf().size(20, 20).absolute().left(0).right(0)
            .marginLeft(Length.auto()).marginRight(Length.auto());
        var grid = Node.grid(child).width(100).height(40);
        grid.computeLayout(100, 40);

        assertEquals(40f, child.layout().x());
        assertEquals(20f, child.layout().width());
        assertEquals(40f, child.layout().margin().left());
        assertEquals(40f, child.layout().margin().right());

        var rtlChild = Node.leaf().size(20, 20).absolute().left(0).right(0)
            .marginLeft(Length.auto()).marginRight(Length.auto());
        var rtlGrid = Node.grid(rtlChild).width(100).height(40)
            .editStyle(b -> b.direction(Direction.RTL));
        rtlGrid.computeLayout(100, 40);

        assertEquals(40f, rtlChild.layout().x());
    }

    @Test
    void absoluteItemHandlesAsymmetricInsetsAndNegativeSpace() {
        // left 10 + right 30 leaves 40px for two auto margins -> 20px each.
        var child = Node.leaf().size(20, 20).absolute().left(10).right(30)
            .marginLeft(Length.auto()).marginRight(Length.auto());
        var grid = Node.grid(child).width(100).height(40);
        grid.computeLayout(100, 40);
        assertEquals(30f, child.layout().x());

        // One auto margin absorbs the space left after the definite margin.
        var oneAuto = Node.leaf().size(20, 20).absolute().left(0).right(0)
            .marginLeft(Length.auto()).marginRight(10);
        var oneAutoGrid = Node.grid(oneAuto).width(100).height(40);
        oneAutoGrid.computeLayout(100, 40);
        assertEquals(70f, oneAuto.layout().x());

        // Width exceeds the area: LTR zeroes the leading margin, RTL the trailing one.
        var wide = Node.leaf().size(120, 20).absolute().left(0).right(0)
            .marginLeft(Length.auto()).marginRight(Length.auto());
        var ltrGrid = Node.grid(wide).width(100).height(40);
        ltrGrid.computeLayout(100, 40);
        assertEquals(0f, wide.layout().x());

        var wideRtl = Node.leaf().size(120, 20).absolute().left(0).right(0)
            .marginLeft(Length.auto()).marginRight(Length.auto());
        var rtlGrid = Node.grid(wideRtl).width(100).height(40)
            .editStyle(b -> b.direction(Direction.RTL));
        rtlGrid.computeLayout(100, 40);
        assertEquals(-20f, wideRtl.layout().x());
    }

    @Test
    void absoluteItemSplitsVerticalNegativeSpaceEquallyBetweenAutoMargins() {
        // Chromium: a 120px item inside a 100px area with both insets zero and both
        // vertical margins auto gets -10px on each margin, so it starts 10px above
        // the area top instead of zeroing the leading margin.
        var tall = Node.leaf().size(20, 120).absolute().top(0).bottom(0)
            .marginTop(Length.auto()).marginBottom(Length.auto());
        var grid = Node.grid(tall).width(100).height(100);
        grid.computeLayout(100, 100);

        assertEquals(-10f, tall.layout().y());
        assertEquals(-10f, tall.layout().margin().top());
        assertEquals(-10f, tall.layout().margin().bottom());

        // Positive vertical space still splits evenly.
        var shortChild = Node.leaf().size(20, 20).absolute().top(0).bottom(0)
            .marginTop(Length.auto()).marginBottom(Length.auto());
        var shortGrid = Node.grid(shortChild).width(100).height(100);
        shortGrid.computeLayout(100, 100);
        assertEquals(40f, shortChild.layout().y());
        assertEquals(40f, shortChild.layout().margin().top());
        assertEquals(40f, shortChild.layout().margin().bottom());
    }

    @Test
    void autoWidthGridResolvesPercentageColumnGapAgainstUsedSize() {
        var first = Node.leaf().size(50, 40);
        var second = Node.leaf().size(50, 40);
        var grid = Node.grid(first, second).columns(2).gapX(Length.percent(10));

        grid.computeLayout(200, 100);

        // Percentage gaps contribute nothing to intrinsic width: container stays 100.
        assertEquals(100f, grid.layout().width());
        assertEquals(0f, first.layout().x());
        assertEquals(60f, second.layout().x());
    }

    @Test
    void autoHeightGridResolvesPercentageRowGapAgainstUsedSize() {
        var first = Node.leaf().size(50, 50);
        var second = Node.leaf().size(50, 50);
        var grid = Node.grid(first, second).columns(1).gapY(Length.percent(10));

        grid.computeLayout(100, 200);

        // Percentage gaps contribute nothing to intrinsic height: container stays 100.
        assertEquals(100f, grid.layout().height());
        assertEquals(0f, first.layout().y());
        assertEquals(60f, second.layout().y());
    }

    @Test
    void specExample2SidebarAndContent() {
        var sidebar = Node.leaf().height(40);
        var content = Node.leaf().height(40);
        var grid = Node.grid(sidebar, content)
            .columnTracks(Track.px(240), Track.fr(1))
            .gapX(12)
            .width(600);

        grid.computeLayout(600, 400);
        assertEquals(252f, content.layout().x());
        assertEquals(348f, content.layout().width());
    }

    @Test
    void constructorRejectsOverflowingTrackCounts() {
        assertThrows(IllegalArgumentException.class, () -> new CellOccupancyMatrix(
            new GridTrackCounts(0, Integer.MAX_VALUE, 1), new GridTrackCounts(0, 1, 0)));
        assertThrows(IllegalArgumentException.class, () -> new CellOccupancyMatrix(
            new GridTrackCounts(0, 1, 0), new GridTrackCounts(0, Integer.MAX_VALUE, 1)));
        assertThrows(IllegalArgumentException.class, () -> new CellOccupancyMatrix(
            new GridTrackCounts(-1, 2, 0), new GridTrackCounts(0, 1, 0)));
    }

    @Test
    void specGridOverflowAndColumns2() {
        // Overflow: fr(1) -> minmax(auto, 1fr) vs minmax(0, 1fr)
        var wideChild1 = Node.leaf(in -> new Size(140, 20));
        var second1 = Node.leaf().height(20);
        var g1 = Node.grid(wideChild1, second1)
            .columnTracks(Track.fr(1), Track.px(50))
            .width(100);
        g1.computeLayout(100, 100);
        assertEquals(140f, second1.layout().x());

        var wideChild2 = Node.leaf(in -> new Size(140, 20));
        var second2 = Node.leaf().height(20);
        var g2 = Node.grid(wideChild2, second2)
            .columnTracks(Track.minmax(Track.px(0), Track.fr(1)), Track.px(50))
            .width(100);
        g2.computeLayout(100, 100);
        assertEquals(50f, second2.layout().x());

        // columns(2) with width 110, gap 10, first cell intrinsic width 140 -> 50 / 50, second x == 60
        var c1 = Node.leaf(in -> new Size(140, 20));
        var c2 = Node.leaf().height(20);
        var g3 = Node.grid(c1, c2).columns(2).gapX(10).width(110);
        g3.computeLayout(110, 100);
        assertEquals(50f, c1.layout().width());
        assertEquals(50f, c2.layout().width());
        assertEquals(60f, c2.layout().x());
    }

    @Test
    void sparseGridAtLargeLineIndexesLaysOut() {
        var far = Node.leaf().width(10).height(10)
            .editStyle(b -> b
                .gridRow(GridPlacement.line(46_341), GridPlacement.line(46_342))
                .gridColumn(GridPlacement.line(46_341), GridPlacement.line(46_342)));
        var near = Node.leaf().width(5).height(5);
        var grid = Node.grid(far, near)
            .editStyle(b -> b.autoColumns(Track.px(1)).autoRows(Track.px(1)))
            .width(100)
            .height(100);

        grid.computeLayout(100, 100);

        assertEquals(46_340f, far.layout().x());
        assertEquals(46_340f, far.layout().y());
        assertEquals(0f, near.layout().x());
        assertEquals(0f, near.layout().y());
    }

    @Test
    void sparseOccupancyQueriesAndGrowth() {
        GridTrackCounts columns = new GridTrackCounts(0, 1, 46_340);
        GridTrackCounts rows = new GridTrackCounts(0, 1, 46_340);
        CellOccupancyMatrix matrix = new CellOccupancyMatrix(columns, rows);

        matrix.markAreaAs(true, 46_340, 46_341, 46_340, 46_341, CellOccupancyMatrix.DEFINITELY_PLACED);
        assertFalse(matrix.lineAreaIsUnoccupied(true, 46_340, 46_341, 46_340, 46_341));
        assertTrue(matrix.lineAreaIsUnoccupied(true, 0, 1, 0, 1));

        matrix.markAreaAs(true, 46_340, 46_341, 46_341, 46_342, CellOccupancyMatrix.AUTO_PLACED);
        assertFalse(matrix.lineAreaIsUnoccupied(true, 46_340, 46_341, 46_341, 46_342));
        assertEquals(46_341, matrix.lastOfType(false, 46_340, CellOccupancyMatrix.AUTO_PLACED));
        assertEquals(46_341, matrix.firstOfType(false, 46_340, CellOccupancyMatrix.AUTO_PLACED));
        assertEquals(46_340, matrix.lastOfType(false, 46_340, CellOccupancyMatrix.DEFINITELY_PLACED));
        assertTrue(matrix.rowIsOccupied(46_340));
        assertTrue(matrix.columnIsOccupied(46_341));
        assertFalse(matrix.rowIsOccupied(0));

        matrix.markAreaAs(true, 100, 101, 0, 20, CellOccupancyMatrix.AUTO_PLACED);
        matrix.markAreaAs(true, 100, 101, 30, 32, CellOccupancyMatrix.AUTO_PLACED);
        assertEquals(31, matrix.lastOfType(false, 100, CellOccupancyMatrix.AUTO_PLACED));
        assertEquals(0, matrix.firstOfType(false, 100, CellOccupancyMatrix.AUTO_PLACED));

        // Origin-zero rectangles survive negative implicit growth without shifting.
        matrix.markAreaAs(true, -2, -1, 0, 1, CellOccupancyMatrix.AUTO_PLACED);
        assertTrue(matrix.rowIsOccupied(0));
        assertTrue(matrix.rowIsOccupied(46_342));
        assertFalse(matrix.lineAreaIsUnoccupied(true, -2, -1, 0, 1));
        assertFalse(matrix.lineAreaIsUnoccupied(true, 46_340, 46_341, 46_340, 46_342));
        assertEquals(46_339, matrix.lastOfType(false, 46_340, CellOccupancyMatrix.AUTO_PLACED));

        // Negative column lines yield negative origin-zero matches before the legacy
        // row-axis offset is applied.
        matrix.markAreaAs(true, 0, 1, -3, -2, CellOccupancyMatrix.AUTO_PLACED);
        assertEquals(-2, matrix.lastOfType(false, 0, CellOccupancyMatrix.AUTO_PLACED));
        assertEquals(-2, matrix.firstOfType(false, 0, CellOccupancyMatrix.AUTO_PLACED));
        assertTrue(matrix.columnIsOccupied(0));
    }

    @Test
    void denseOccupancyMigratesToSparseOnExpansion() {
        CellOccupancyMatrix matrix = new CellOccupancyMatrix(
            new GridTrackCounts(0, 1_024, 0),
            new GridTrackCounts(0, 1_024, 0)
        );
        matrix.markAreaAs(true, 1_023, 1_024, 1_023, 1_024, CellOccupancyMatrix.AUTO_PLACED);
        assertTrue(matrix.rowIsOccupied(1_023));

        matrix.markAreaAs(true, 1_024, 1_025, 1_024, 1_025, CellOccupancyMatrix.AUTO_PLACED);
        assertTrue(matrix.rowIsOccupied(1_024));
        assertTrue(matrix.columnIsOccupied(1_024));
        assertFalse(matrix.lineAreaIsUnoccupied(true, 1_024, 1_025, 1_024, 1_025));
        assertTrue(matrix.lineAreaIsUnoccupied(true, 0, 1, 0, 1));
        assertEquals(1_023, matrix.lastOfType(false, 1_023, CellOccupancyMatrix.AUTO_PLACED));
        assertEquals(1_023, matrix.firstOfType(false, 1_023, CellOccupancyMatrix.AUTO_PLACED));
    }

    @Test
    void namedAreasAndLines() {
        var header = Node.leaf().editStyle(b -> b.gridArea("header"));
        var main = Node.leaf().editStyle(b -> b.gridArea("main"));
        var grid = Node.grid(header, main)
            .columnTracks(Track.px(100), Track.px(200))
            .rowTracks(Track.px(50), Track.px(150))
            .editStyle(b -> b.gridAreas(
                new GridArea("header", 1, 2, 1, 3),
                new GridArea("main", 2, 3, 2, 3)
            ));
        grid.computeLayout(400, 400);
        assertEquals(300f, header.layout().width());
        assertEquals(50f, header.layout().height());
        assertEquals(100f, main.layout().x());
        assertEquals(50f, main.layout().y());
        assertEquals(200f, main.layout().width());
        assertEquals(150f, main.layout().height());
    }
}
