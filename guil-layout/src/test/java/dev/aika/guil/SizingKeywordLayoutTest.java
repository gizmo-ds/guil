package dev.aika.guil;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SizingKeywordLayoutTest {

    @Test
    void rootFitContentLimitControlsMeasurement() {
        Node leaf = Node.leaf(input -> new Size(input.availableWidth().orElse(100), 20))
            .width(Length.fitContent(Length.percent(50))).marginLeft(10);

        leaf.computeLayout(120, 100);

        assertEquals(60f, leaf.layout().width());
    }

    @Test
    void absoluteWidthKeywordTakesPrecedenceOverOpposingInsets() {
        Node child = Node.leaf(input -> new Size(input.availableWidth().orElse(90), 20))
            .absolute().width(Length.fitContent(Length.px(40))).left(10).right(20).marginLeft(5);
        Node parent = Node.block(child).size(100, 100);

        parent.computeLayout(100, 100);

        assertEquals(15f, child.layout().x());
        assertEquals(40f, child.layout().width());
    }
}
