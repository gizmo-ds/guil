package dev.aika.guil;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BorderPaddingAndMinMaxTest {

    @Test
    void contentBoxVsBorderBoxWithPaddingAndBorder() {
        Node contentBox = Node.leaf()
            .size(100, 50)
            .padding(10)
            .editStyle(b -> b.boxSizing(BoxSizing.CONTENT_BOX).border(2));
        Layout cb = contentBox.computeLayout(400, 400);
        assertEquals(124f, cb.width());
        assertEquals(74f, cb.height());

        Node borderBox = Node.leaf()
            .size(100, 50)
            .padding(10)
            .editStyle(b -> b.boxSizing(BoxSizing.BORDER_BOX).border(2));
        Layout bb = borderBox.computeLayout(400, 400);
        assertEquals(100f, bb.width());
        assertEquals(50f, bb.height());
    }

    @Test
    void minOverridesMaxAndPaddingBorderFloorsSize() {
        Node minWins = Node.leaf()
            .size(50, 50)
            .minWidth(120)
            .maxWidth(80);
        assertEquals(120f, minWins.computeLayout(400, 400).width());

        Node pbFloor = Node.leaf()
            .size(10, 10)
            .padding(20);
        assertEquals(40f, pbFloor.computeLayout(400, 400).width());
        assertEquals(40f, pbFloor.layout().height());
    }

    @Test
    void scrollbarGutterReducesContentSpace() {
        Node child = Node.leaf().fill();
        Node root = Node.row(child)
            .size(200, 100)
            .editStyle(b -> b.overflow(Overflow.SCROLL).scrollbarWidth(15));
        Layout r = root.computeLayout(200, 100);
        assertEquals(15f, r.scrollbarWidth());
        assertEquals(15f, r.scrollbarHeight());
        assertEquals(185f, child.layout().width());
        assertEquals(85f, child.layout().height());
    }
}
