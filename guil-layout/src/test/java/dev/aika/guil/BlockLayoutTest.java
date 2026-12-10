package dev.aika.guil;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BlockLayoutTest {

    @Test
    void blockRootStretchesToAvailableWidthAndCollapsesMargins() {
        var c1 = Node.block().height(30).margin(10, 0, 20, 0);
        var c2 = Node.block().height(40).margin(15, 0, 5, 0);
        var root = Node.block(c1, c2);

        Layout r = root.computeLayout(400, 600);
        assertEquals(400f, r.width());
        assertEquals(400f, c1.layout().width());
        assertEquals(400f, c2.layout().width());
        assertEquals(10f, c1.layout().y());
        // Margin between c1 (bottom 20) and c2 (top 15) collapses to max(20, 15) = 20 -> 10 + 30 + 20 = 60
        assertEquals(60f, c2.layout().y());
        // Total height: 10 + 30 + 20 + 40 + 5 = 105
        assertEquals(105f, r.height());
    }

    @Test
    void relativeVerticalInsetsUseTheContainingBlocksContentHeight() {
        Node down = Node.leaf().relative().size(20, 20).top(Length.percent(50));
        Node up = Node.leaf().relative().size(20, 20).bottom(Length.percent(25));
        Node sibling = Node.leaf().size(20, 20);
        Node root = Node.block(down, up, sibling).size(200, 200).padding(20).border(5);

        root.computeLayout(
            AvailableSpace.available(200), AvailableSpace.available(200), LayoutOptions.UNROUNDED);

        assertEquals(100f, down.layout().y());
        assertEquals(7.5f, up.layout().y());
        assertEquals(65f, sibling.layout().y());
    }

    @Test
    void relativeVerticalPercentageInsetDoesNotResolveAgainstMinHeightAlone() {
        Node child = Node.leaf().relative().size(20, 20).top(Length.percent(50));
        Node root = Node.block(child).width(200).minHeight(200);

        root.computeLayout(200, 200);

        assertEquals(200f, root.layout().height());
        assertEquals(0f, child.layout().y());
    }

    @Test
    void blockAlignContentCentersStack() {
        var c1 = Node.block().height(50);
        var root = Node.block(c1).height(200).editStyle(b -> b.alignContent(Justify.CENTER));
        root.computeLayout(300, 200);
        assertEquals(75f, c1.layout().y());
    }
}
