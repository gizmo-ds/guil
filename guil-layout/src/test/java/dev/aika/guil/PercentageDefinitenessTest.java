package dev.aika.guil;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PercentageDefinitenessTest {

    @Test
    void rowFlexItemUsesItsContentHeightUntilStretched() {
        Node child = percentHeightBlock();
        Node item = Node.row(child).width(100).alignSelf(Align.START);
        Node root = Node.row(item, Node.leaf().size(50, 300)).width(200);

        root.computeLayout();
        assertEquals(100f, item.layout().height());
        assertEquals(100f, child.layout().height());

        item.alignSelf(Align.STRETCH);
        root.computeLayout();
        assertEquals(300f, item.layout().height());
        assertEquals(150f, child.layout().height());
    }

    @Test
    void grownFlexItemsResolvePercentagesAgainstTheirFinalWidth() {
        Node child = Node.block(Node.leaf().size(100, 10)).widthPercent(50);
        Node item = Node.row(child).flexGrow(1);
        Node root = Node.row(item, Node.leaf().size(60, 10)).minWidth(400);

        root.computeLayout();
        assertEquals(340f, item.layout().width());
        assertEquals(170f, child.layout().width());
    }

    @Test
    void absoluteBlockUsesDefiniteHeightOnlyWhenResolvedBeforeMeasurement() {
        Node child = percentHeightBlock();
        Node absolute = Node.block(child).width(100).position(Position.ABSOLUTE).top(0);
        Node root = Node.block(absolute).size(200, 400);

        root.computeLayout();
        assertEquals(100f, absolute.layout().height());
        assertEquals(100f, child.layout().height());

        absolute.bottom(0);
        root.computeLayout();
        assertEquals(400f, absolute.layout().height());
        assertEquals(200f, child.layout().height());
    }

    @Test
    void absoluteGridItemUsesDefiniteHeightOnlyWhenResolvedBeforeMeasurement() {
        Node child = percentHeightBlock();
        Node absolute = Node.block(child).width(100).position(Position.ABSOLUTE).top(0);
        Node root = Node.grid(absolute).size(200, 400);

        root.computeLayout();
        assertEquals(100f, absolute.layout().height());
        assertEquals(100f, child.layout().height());

        absolute.bottom(0);
        root.computeLayout();
        assertEquals(400f, absolute.layout().height());
        assertEquals(200f, child.layout().height());
    }

    @Test
    void gridItemUsesItsContentHeightUntilStretched() {
        Node child = percentHeightBlock();
        Node item = Node.block(child).alignSelf(Align.START);
        Node root = Node.grid(item).size(200, 400).rowTracks(Track.px(400));

        root.computeLayout();
        assertEquals(100f, item.layout().height());
        assertEquals(100f, child.layout().height());

        item.alignSelf(Align.STRETCH);
        root.computeLayout();
        assertEquals(400f, item.layout().height());
        assertEquals(200f, child.layout().height());
    }

    private static Node percentHeightBlock() {
        return Node.block(Node.leaf().height(100)).heightPercent(50);
    }
}
