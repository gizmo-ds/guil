package dev.aika.guil;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ContainmentTest {
    @Test
    void containedOverflowStopsAtTheChildBorderBox() {
        for (Display display : new Display[] {Display.BLOCK, Display.FLEX, Display.GRID}) {
            Node wide = Node.leaf().size(150, 20).flexShrink(0);
            Node child = Node.block(wide).size(50, 30).flexShrink(0);
            Node parent = Node.block(child).editStyle(style -> style.display(display)).overflow(Overflow.SCROLL).size(100, 50);

            parent.computeLayout(100, 50);
            assertEquals(50f, parent.layout().scrollWidth(), display.name());

            for (Contain contain : new Contain[] {Contain.LAYOUT, Contain.PAINT, Contain.CONTENT}) {
                child.editStyle(style -> style.contain(contain));
                parent.computeLayout(100, 50);
                assertEquals(0f, parent.layout().scrollWidth(), display.name());
                assertEquals(50f, parent.layout().contentWidth(), display.name());
                assertEquals(150f, child.layout().scrollableOverflow().right(), display.name());
            }
        }
    }
}
