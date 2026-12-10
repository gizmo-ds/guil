package dev.aika.guil;

import java.util.ArrayList;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Grid sizing keywords: an item whose size is a sizing keyword contributes its content size to an
 * {@code auto} track minimum, and the fixed max track sizing function only clamps content-based minimums.
 */
class GridSizingKeywordTest {

    private static final float TOLERANCE = 0.1f;

    private static void assertSize(float expected, float actual) {
        assertEquals(expected, actual, TOLERANCE);
    }

    @Test
    void absoluteItemUsesItsExplicitSizingKeywordWithOpposingInsets() {
        Node item = Node.leaf(input -> new Size(40, 20)).absolute()
            .left(10).right(20).width(Length.fitContent(Length.px(40)));
        Node grid = Node.grid(item).size(100, 100);
        grid.computeLayout(100, 100);

        assertSize(40, item.layout().width());
        item.width(Length.stretch());
        grid.computeLayout(100, 100);

        assertSize(70, item.layout().width());
    }

    @Test
    void minmaxAutoFixedItemWidthMaxContent() {
        var child = Node.leaf().size(100, 25);
        var item = Node.leaf().width(Length.maxContent()).add(child);
        var second = Node.leaf();
        var grid = Node.grid(item, second).columnTracks(Track.minmax(Track.auto(), Track.px(50))).width(200);

        grid.computeLayout(200, 200);

        assertSize(100, item.layout().width());
        assertSize(100, second.layout().width());
        assertSize(25, second.layout().y());
    }

    @Test
    void minmaxAutoFixedItemWidthMinContent() {
        var child = Node.leaf().size(100, 25);
        var item = Node.leaf().width(Length.minContent()).add(child);
        var second = Node.leaf();
        var grid = Node.grid(item, second).columnTracks(Track.minmax(Track.auto(), Track.px(50))).width(200);

        grid.computeLayout(200, 200);

        assertSize(100, item.layout().width());
        assertSize(100, second.layout().width());
    }

    @Test
    void minmaxAutoFixedItemHeightMaxContent() {
        var child = Node.leaf().size(100, 100);
        var item = Node.leaf().height(Length.maxContent()).add(child);
        var second = Node.leaf();
        var grid = Node.grid(item, second).rowTracks(Track.minmax(Track.auto(), Track.px(50))).size(200, 200);

        grid.computeLayout(200, 200);

        assertSize(100, item.layout().height());
        assertSize(100, second.layout().y());
        assertSize(100, second.layout().height());
    }

    @Test
    void minmaxAutoFixedItemWidthMaxContentUnderMaxContentViewport() {
        var child = Node.leaf().size(100, 25);
        var item = Node.leaf().width(Length.maxContent()).add(child);
        var second = Node.leaf();
        var grid = Node.grid(item, second).columnTracks(Track.minmax(Track.auto(), Track.px(50))).width(200).absolute();

        grid.computeLayout(AvailableSpace.maxContent(), AvailableSpace.maxContent());

        assertSize(200, grid.layout().width());
        assertSize(100, item.layout().width());
        assertSize(100, second.layout().width());
    }

    @Test
    void minmaxAutoFixedItemWidthMinContentUnderMaxContentViewport() {
        var child = Node.leaf().size(100, 25);
        var item = Node.leaf().width(Length.minContent()).add(child);
        var second = Node.leaf();
        var grid = Node.grid(item, second).columnTracks(Track.minmax(Track.auto(), Track.px(50))).width(200).absolute();

        grid.computeLayout(AvailableSpace.maxContent(), AvailableSpace.maxContent());

        assertSize(100, item.layout().width());
        assertSize(100, second.layout().width());
    }

    @Test
    void minmaxAutoFixedItemHeightMaxContentUnderMaxContentViewport() {
        var child = Node.leaf().size(100, 100);
        var item = Node.leaf().height(Length.maxContent()).add(child);
        var second = Node.leaf();
        var grid = Node.grid(item, second).rowTracks(Track.minmax(Track.auto(), Track.px(50))).size(200, 200).absolute();

        grid.computeLayout(AvailableSpace.maxContent(), AvailableSpace.maxContent());

        assertSize(100, item.layout().height());
        assertSize(100, second.layout().y());
        assertSize(100, second.layout().height());
    }

    @Test
    void heightKeywordKeepsDefiniteWidthSpace() {
        var widthSpaces = new ArrayList<AvailableSpace>();
        var item = Node.leaf(input -> {
            widthSpaces.add(input.availableWidth());
            return new Size(20, 50);
        }).height(Length.maxContent());
        var grid = Node.grid(item).columnTracks(Track.px(200)).rowTracks(Track.auto()).width(200).absolute();

        grid.computeLayout(AvailableSpace.maxContent(), AvailableSpace.maxContent());

        assertSize(50, grid.layout().height());
        for (AvailableSpace space : widthSpaces) {
            assertEquals(AvailableSpace.available(200), space);
        }
    }

    @Test
    void widthKeywordKeepsDefiniteHeightSpace() {
        var heightSpaces = new ArrayList<AvailableSpace>();
        var item = Node.leaf(input -> {
            heightSpaces.add(input.availableHeight());
            return new Size(50, 20);
        }).width(Length.maxContent());
        var grid = Node.grid(item).rowTracks(Track.px(200)).columnTracks(Track.auto()).height(200).absolute();

        grid.computeLayout(AvailableSpace.maxContent(), AvailableSpace.maxContent());

        assertSize(50, grid.layout().width());
        for (AvailableSpace space : heightSpaces) {
            assertEquals(AvailableSpace.available(200), space);
        }
    }

    @Test
    void eachKeywordAppliesToItsOwnAxis() {
        var spaces = new ArrayList<AvailableSpace[]>();
        var item = Node.leaf(input -> {
            spaces.add(new AvailableSpace[] {input.availableWidth(), input.availableHeight()});
            return new Size(10, 50);
        }).width(Length.minContent()).height(Length.maxContent());
        var grid = Node.grid(item).columnTracks(Track.px(200)).rowTracks(Track.auto()).size(200, 200);

        grid.computeLayout(200, 200);

        assertSize(50, item.layout().height());
        for (int i = 0; i < 2; i++) {
            assertEquals(AvailableSpace.minContent(), spaces.get(i)[0]);
            assertEquals(AvailableSpace.maxContent(), spaces.get(i)[1]);
        }
    }

    @Test
    void stretchResolvesToGridArea() {
        var item = Node.leaf().size(Length.stretch(), Length.stretch());
        var grid = Node.grid(item).columnTracks(Track.px(120)).rowTracks(Track.px(60));

        grid.computeLayout(200, 200);

        assertSize(120, item.layout().width());
        assertSize(60, item.layout().height());
    }

    @Test
    void fitContentKeywordResolvesToGridArea() {
        var item = Node.leaf(input -> new Size(input.availableWidth().orElse(10), 20))
            .width(Length.fitContent());
        var grid = Node.grid(item).columnTracks(Track.px(120));

        grid.computeLayout(200, 200);

        assertSize(120, item.layout().width());
    }

    @Test
    void fitContentLimitCapsItemWidth() {
        var item = Node.leaf(input -> new Size(Math.min(100, input.availableWidth().orElse(100)), 20))
            .width(Length.fitContent(Length.px(60)));
        var grid = Node.grid(item).columnTracks(Track.px(120));

        grid.computeLayout(200, 200);

        assertSize(60, item.layout().width());
    }

    @Test
    void absoluteItemKeywordRespectsInsets() {
        var item = Node.leaf(input -> new Size(Math.min(100, input.availableWidth().orElse(100)), 20))
            .absolute()
            .width(Length.fitContent(Length.px(40)))
            .left(10);
        var grid = Node.grid(item).size(100, 100);

        grid.computeLayout(100, 100);

        assertSize(10, item.layout().x());
        assertSize(40, item.layout().width());
    }

    @Test
    void absoluteStretchItemFillsGridArea() {
        var item = Node.leaf().absolute().width(Length.stretch()).height(Length.stretch());
        var grid = Node.grid(item).size(100, 100);

        grid.computeLayout(100, 100);

        assertSize(100, item.layout().width());
        assertSize(100, item.layout().height());
    }
}
