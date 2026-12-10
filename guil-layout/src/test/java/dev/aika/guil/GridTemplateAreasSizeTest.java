package dev.aika.guil;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The explicit {@code grid-template-areas} size can be larger than the extent of the named areas
 * because trailing cells may be anonymous ({@code .}).
 */
class GridTemplateAreasSizeTest {

    @Test
    void trailingAnonymousCellsExtendTheExplicitGrid() {
        var child = Node.leaf().editStyle(b -> b.gridColumn(GridPlacement.line(-2), GridPlacement.line(-1)));
        var grid = Node.grid(child).editStyle(b -> b
            .columnTracks(Track.px(30))
            .autoColumns(Track.px(40))
            .gridAreas(new GridArea("a", 1, 2, 1, 2))
            .gridTemplateAreaSize(1, 3));
        grid.computeLayout(200, 200);

        // Three explicit columns: -2/-1 resolve to the third column, not the second
        assertEquals(70f, child.layout().x());
        assertEquals(40f, child.layout().width());
    }

    @Test
    void namedAreaExtentIsUsedWhenNoTemplateSizeIsGiven() {
        var child = Node.leaf().editStyle(b -> b.gridColumn(GridPlacement.line(-2), GridPlacement.line(-1)));
        var grid = Node.grid(child).editStyle(b -> b
            .columnTracks(Track.px(30))
            .autoColumns(Track.px(40))
            .gridAreas(new GridArea("a", 1, 2, 1, 2)));
        grid.computeLayout(200, 200);

        assertEquals(0f, child.layout().x());
        assertEquals(30f, child.layout().width());
    }

    @Test
    void templateSizeIsReadableAndValidated() {
        LayoutStyle style = LayoutStyle.builder()
            .gridAreas(new GridArea("a", 1, 2, 1, 2))
            .gridTemplateAreaSize(2, 3)
            .build();

        assertEquals(2, style.gridTemplateAreaRowCount());
        assertEquals(3, style.gridTemplateAreaColumnCount());
        assertEquals(2, style.toBuilder().build().gridTemplateAreaRowCount());
        assertEquals(3, style.toBuilder().build().gridTemplateAreaColumnCount());

        assertThrows(IllegalArgumentException.class, () -> LayoutStyle.builder().gridTemplateAreaSize(-1, 0));
        assertThrows(IllegalArgumentException.class, () -> LayoutStyle.builder().gridTemplateAreaSize(0, -1));
    }
}
