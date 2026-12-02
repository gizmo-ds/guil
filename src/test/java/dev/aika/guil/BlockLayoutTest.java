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
    void blockAlignContentCentersStack() {
        var c1 = Node.block().height(50);
        var root = Node.block(c1).height(200).editStyle(b -> b.alignContent(Justify.CENTER));
        root.computeLayout(300, 200);
        assertEquals(75f, c1.layout().y());
    }
}
