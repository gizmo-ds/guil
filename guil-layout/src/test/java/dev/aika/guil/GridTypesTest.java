package dev.aika.guil;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GridTypesTest {

    @Test
    void trackFactoriesAndMinmaxValidation() {
        Track px = Track.px(120);
        Track pct = Track.percent(25);
        Track fr = Track.fr(1);
        Track fc = Track.fitContent(Length.px(200));
        Track mm = Track.minmax(Track.px(0), Track.fr(1));

        assertEquals(Track.MinKind.PX, px.minKind());
        assertEquals(Track.MaxKind.PERCENT, pct.maxKind());
        assertEquals(Track.MinKind.AUTO, fr.minKind());
        assertEquals(Track.MaxKind.FR, fr.maxKind());
        assertEquals(Track.MaxKind.FIT_CONTENT, fc.maxKind());
        assertEquals(Track.MinKind.PX, mm.minKind());
        assertEquals(Track.MaxKind.FR, mm.maxKind());

        assertThrows(IllegalArgumentException.class, () -> Track.px(-1));
        assertThrows(IllegalArgumentException.class, () -> Track.percent(-1));
        assertThrows(IllegalArgumentException.class, () -> Track.fr(-0.5f));
        assertThrows(IllegalArgumentException.class, () -> Track.fitContent(Length.auto()));
        assertThrows(IllegalArgumentException.class, () -> Track.minmax(fr, Track.px(100)));
        assertThrows(IllegalArgumentException.class, () -> Track.minmax(fc, Track.px(100)));
        assertThrows(IllegalArgumentException.class, () -> Track.minmax(mm, Track.px(100)));
        assertThrows(IllegalArgumentException.class, () -> Track.minmax(Track.px(0), fc));
        assertThrows(IllegalArgumentException.class, () -> Track.minmax(Track.px(0), mm));
    }

    @Test
    void gridTemplateAndPlacementValidation() {
        GridTemplate sub = GridTemplate.of(
            GridTemplate.line("col-start"),
            GridTemplate.track(Track.px(100)),
            GridTemplate.line("col-end")
        );
        GridTemplate full = GridTemplate.of(
            GridTemplate.repeat(2, sub),
            GridTemplate.autoFill(GridTemplate.of(GridTemplate.track(Track.px(50))))
        );
        assertEquals(2, full.entries().size());

        assertThrows(IllegalArgumentException.class,
            () -> GridTemplate.repeat(0, sub));
        assertThrows(IllegalArgumentException.class,
            () -> GridTemplate.repeat(2, GridTemplate.of(GridTemplate.line("only-line"))));
        assertThrows(IllegalArgumentException.class,
            () -> GridTemplate.repeat(2, GridTemplate.of(GridTemplate.repeat(2, sub))));
        assertThrows(IllegalArgumentException.class,
            () -> GridTemplate.of(GridTemplate.autoFill(sub), GridTemplate.autoFit(sub)));

        assertThrows(IllegalArgumentException.class, () -> GridPlacement.line(0));
        assertThrows(IllegalArgumentException.class, () -> GridPlacement.namedLine("a", 0));
        assertThrows(IllegalArgumentException.class, () -> GridPlacement.span(0));
        assertThrows(IllegalArgumentException.class, () -> GridPlacement.namedSpan("a", 0));
        assertThrows(IllegalArgumentException.class, () -> new GridArea("main", 1, 1, 1, 2));
    }

    @Test
    void missingNamedLineOccurrencesExtendTheImplicitGrid() {
        GridPlacement implicitLine = GridPlacement.namedLine("anchor", -5);
        Node linePlaced = Node.leaf().size(5, 5).editStyle(b -> b
            .gridColumn(implicitLine, GridPlacement.auto())
            .gridRow(GridPlacement.line(1), GridPlacement.auto()));
        Node spanPlaced = Node.leaf().size(5, 5).editStyle(b -> b
            .gridColumn(GridPlacement.namedSpan("anchor", 1), implicitLine)
            .gridRow(GridPlacement.line(2), GridPlacement.auto()));
        Node endSpanPlaced = Node.leaf().size(5, 5).editStyle(b -> b
            .gridColumn(implicitLine, GridPlacement.namedSpan("anchor", 1))
            .gridRow(GridPlacement.line(3), GridPlacement.auto()));
        Node grid = Node.grid(linePlaced, spanPlaced, endSpanPlaced).editStyle(b -> b.columnTemplate(GridTemplate.of(
            GridTemplate.track(Track.px(20)), GridTemplate.line("anchor"),
            GridTemplate.track(Track.px(30)), GridTemplate.track(Track.px(40))
        )));

        grid.computeLayout();

        assertEquals(5f, linePlaced.layout().x());
        assertEquals(0f, spanPlaced.layout().x());
        assertEquals(5f, endSpanPlaced.layout().x());
    }
}
