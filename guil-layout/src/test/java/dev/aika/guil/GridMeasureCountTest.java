package dev.aika.guil;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GridMeasureCountTest {
    @Test
    void itemInFixedMinimumFlexibleTrackIsOnlyMeasuredForFinalLayout() {
        AtomicInteger calls = new AtomicInteger();
        Node leaf = Node.leaf(input -> {
            calls.incrementAndGet();
            return new Size(80, 10);
        }).editStyle(style -> style.gridColumn(GridPlacement.line(2), GridPlacement.line(3)));
        Node grid = Node.grid(leaf).size(400, 50)
            .columnTracks(Track.px(100), Track.minmax(Track.px(0), Track.fr(1)))
            .rowTracks(Track.px(50));

        grid.computeLayout();
        assertEquals(300f, leaf.layout().width());
        assertEquals(1, calls.get());
    }
}
