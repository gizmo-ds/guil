package dev.aika.guil;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FlexboxLayoutTest {

    @Test
    void specExample1RowGap() {
        var first = Node.leaf().size(100, 50);
        var second = Node.leaf().size(100, 50);
        var root = Node.row(first, second).gap(10);

        root.computeLayout(800, 600);
        assertEquals(110f, second.layout().x());
        assertEquals(210f, root.layout().width());
        assertEquals(50f, root.layout().height());
    }

    @Test
    void rowStretchesAutoHeightChildrenAndAllowsExplicitCentering() {
        Node auto = Node.leaf().width(10);
        Node fixed = Node.leaf().size(10, 10);
        Node row = Node.row(auto, fixed).size(40, 40);

        row.computeLayout(40, 40);
        assertEquals(40f, auto.layout().height());
        assertEquals(10f, fixed.layout().height());
        assertEquals(0f, fixed.layout().y());

        row.alignItems(Align.CENTER).computeLayout(40, 40);
        assertEquals(15f, fixed.layout().y());
    }

    @Test
    void specGrowVsFlexGrow() {
        var a1 = Node.leaf().width(50).grow(1);
        var b1 = Node.leaf().width(100).grow(1);
        var r1 = Node.row(a1, b1).width(300);
        r1.computeLayout(300, 100);
        assertEquals(150f, a1.layout().width());
        assertEquals(150f, b1.layout().width());

        var a2 = Node.leaf().width(50).flexGrow(1);
        var b2 = Node.leaf().width(100).flexGrow(1);
        var r2 = Node.row(a2, b2).width(300);
        r2.computeLayout(300, 100);
        assertEquals(125f, a2.layout().width());
        assertEquals(175f, b2.layout().width());
    }

    @Test
    void specExample3TextWrapAndInvalidateMeasure() {
        var text = new StringBuilder("Hi");
        var label = Node.leaf(input -> {
            var width = input.availableWidth();
            int perLine = Math.max(1, text.length());
            if (width instanceof AvailableSpace.Definite finite) {
                perLine = Math.max(1, (int) (finite.value() / 10));
            } else if (width == AvailableSpace.Intrinsic.MIN_CONTENT) {
                perLine = 1;
            }
            int lines = Math.max(1, (int) Math.ceil((double) text.length() / perLine));
            return new Size(Math.min(text.length(), perLine) * 10, lines * 20);
        }).padding(0, 8);
        var root = Node.column(label).width(60);
        var availableWidth = AvailableSpace.available(60);
        var availableHeight = AvailableSpace.maxContent();

        root.computeLayout(availableWidth, availableHeight);
        assertEquals(20f, label.layout().height());
        assertEquals(60f, label.layout().width());

        text.replace(0, text.length(), "Hello GUIL");
        label.invalidateMeasure();
        root.computeLayout(availableWidth, availableHeight);
        assertEquals(60f, label.layout().height());
        assertEquals(60f, label.layout().width());
    }
}
