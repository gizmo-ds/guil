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

        leaf.width(Length.fitContent(Length.calc(10, 25)));
        leaf.computeLayout(120, 100);
        assertEquals(40f, leaf.layout().width());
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

    @Test
    void calculatedFitContentLimitsGridTrackSize() {
        Node child = Node.leaf(input -> new Size(10, 400)).editStyle(style -> style.minHeight(Length.ZERO));
        Node grid = Node.grid(child).size(100, 300).rowTracks(Track.fitContent(Length.calc(5, 10)));

        grid.computeLayout(100, 300);

        assertEquals(35f, child.layout().height());
    }
}
