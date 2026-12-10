package dev.aika.guil;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GridFlexibleTrackTest {

    @Test
    void intrinsicFlexibleRowMeasuresContentAtTheColumnWidth() {
        Node wrapping = Node.leaf(input -> {
            boolean narrow = input.availableWidth() instanceof AvailableSpace.Definite width && width.value() < 100;
            return narrow ? new Size(50, 20) : new Size(100, 10);
        });
        Node grid = Node.grid(wrapping)
            .columnTracks(Track.px(50))
            .rowTracks(Track.minmax(Track.px(0), Track.fr(1)));

        grid.computeLayout(AvailableSpace.maxContent(), AvailableSpace.maxContent());

        assertEquals(20f, grid.layout().height());
        assertEquals(20f, wrapping.layout().height());
    }
}
