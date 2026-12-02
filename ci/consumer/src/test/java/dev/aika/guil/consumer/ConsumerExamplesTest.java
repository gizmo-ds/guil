package dev.aika.guil.consumer;

import dev.aika.guil.AvailableSpace;
import dev.aika.guil.Node;
import dev.aika.guil.Size;
import dev.aika.guil.Track;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ConsumerExamplesTest {
    @Test
    void example1RowLayout() {
        var first = Node.leaf().size(100, 50);
        var second = Node.leaf().size(100, 50);
        var root = Node.row(first, second).gap(10);

        root.computeLayout(800, 600);

        assertEquals(110f, second.layout().x());
        assertEquals(210f, root.layout().width());
        assertEquals(50f, root.layout().height());
    }

    @Test
    void example2GridLayout() {
        var sidebar = Node.leaf().height(40);
        var content = Node.leaf().height(40);
        var grid = Node.grid(sidebar, content)
                .columnTracks(Track.px(240), Track.fr(1))
                .gapX(12)
                .width(600);

        grid.computeLayout(600, 400);

        assertEquals(252f, content.layout().x());
        assertEquals(348f, content.layout().width());
    }

    @Test
    void example3MeasuredLeafAndInvalidation() {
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

        root.computeLayout(AvailableSpace.available(60), AvailableSpace.maxContent());
        assertEquals(20f, label.layout().height());
        assertEquals(60f, label.layout().width());

        text.replace(0, text.length(), "Hello GUIL");
        label.invalidateMeasure();
        root.computeLayout(AvailableSpace.available(60), AvailableSpace.maxContent());
        assertEquals(60f, label.layout().height());
        assertEquals(60f, label.layout().width());
    }
}
