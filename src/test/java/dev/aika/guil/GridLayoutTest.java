package dev.aika.guil;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GridLayoutTest {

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
