package dev.aika.guil;

import dev.aika.guil.generated.AhemTextMeasure;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Port of Taffy's {@code tests/hand_written/caching.rs} measure-count tests.
 *
 * <p>Covers measurement reuse and isolation between axis-specific size queries.
 */
class MeasureCachingTest {

    private static Measure ahemText(String textContent, AtomicInteger calls) {
        AhemTextMeasure measure = new AhemTextMeasure(textContent, false);
        return input -> {
            // Upstream answers fully known queries before incrementing the counter.
            if (input.knownWidth().isEmpty() || input.knownHeight().isEmpty()) {
                calls.incrementAndGet();
            }
            return measure.measure(input);
        };
    }

    @Test
    void measureCountFlexbox() {
        AtomicInteger calls = new AtomicInteger();
        // Port of TestNodeContext::fixed(50, 50): known dimensions win, otherwise 50x50. As in
        // test_measure_function, a fully-known query is answered without counting a measure call.
        Node leaf = Node.leaf(input -> {
            if (input.knownWidth().isPresent() && input.knownHeight().isPresent()) {
                return new Size((float) input.knownWidth().getAsDouble(), (float) input.knownHeight().getAsDouble());
            }
            calls.incrementAndGet();
            return new Size(input.knownWidthOr(50), input.knownHeightOr(50));
        });

        Node node = Node.row(leaf);
        for (int i = 0; i < 100; i++) {
            node = Node.row(node);
        }

        node.computeLayout(AvailableSpace.maxContent(), AvailableSpace.maxContent());

        assertEquals(6, calls.get());
    }

    /**
     * A grid container that is only asked for its width (e.g. because it is an item of another grid
     * whose columns are being sized) must not size its rows, as that measures the height of all of
     * its items and, recursively, of everything below them.
     */
    @Test
    void measureCountNestedGrid() {
        AtomicInteger calls = new AtomicInteger();
        // The leaf's min-content width (20), max-content width (80) and final width (50) all differ,
        // so measuring its height at each of the first two widths can never be served from the cache.
        Node leaf = Node.leaf(ahemText("HH\u200BHH\u200BHH\u200BHH", calls));
        Node inner = Node.grid(leaf);
        Node middle = Node.grid(inner);
        Node outer = Node.grid(middle).width(50);

        outer.computeLayout(AvailableSpace.maxContent(), AvailableSpace.maxContent());

        assertEquals(50f, leaf.layout().width(), 0.001f);
        assertEquals(20f, leaf.layout().height(), 0.001f);
        assertEquals(6, calls.get());
    }

    @Test
    void measureCountFlexInGrid() {
        for (FlexDirection direction : new FlexDirection[]{FlexDirection.ROW, FlexDirection.COLUMN}) {
            AtomicInteger calls = new AtomicInteger();
            Node leaf = Node.leaf(ahemText("HH\u200BHH\u200BHH\u200BHH", calls));
            Node flex = Node.flex(leaf).editStyle(style -> style.flexDirection(direction));
            Node grid = Node.grid(flex).width(50);

            grid.computeLayout(AvailableSpace.maxContent(), AvailableSpace.maxContent());

            assertEquals(50f, leaf.layout().width(), direction.name());
            assertEquals(20f, leaf.layout().height(), direction.name());
            assertEquals(direction == FlexDirection.ROW ? 9 : 10, calls.get(), direction.name());
        }
    }

    /**
     * A grid item whose size in the axis being measured is already known (here: a definite width)
     * does not need to be measured to determine its contribution to the size of the tracks in that
     * axis. (Without that short-circuit the leaf is measured 5 times.)
     */
    @Test
    void measureCountGridItemWithKnownWidth() {
        AtomicInteger calls = new AtomicInteger();
        Node leaf = Node.leaf(ahemText("HH\u200BHH\u200BHH\u200BHH", calls)).width(40);
        Node grid = Node.grid(leaf);

        grid.computeLayout(AvailableSpace.maxContent(), AvailableSpace.maxContent());

        assertEquals(40f, grid.layout().width(), 0.001f);
        assertEquals(20f, grid.layout().height(), 0.001f);
        assertEquals(40f, leaf.layout().width(), 0.001f);
        assertEquals(20f, leaf.layout().height(), 0.001f);
        assertEquals(3, calls.get());
    }

    /**
     * A grid item in a track that is not intrinsically sized does not contribute to the size of that
     * track, so it does not need to be measured when sizing the tracks (even if another track in
     * the axis is intrinsic). (Without that short-circuit the leaf is measured 5 times.)
     */
    @Test
    void measureCountGridItemInFixedTrack() {
        AtomicInteger calls = new AtomicInteger();
        Node leaf = Node.leaf(ahemText("HH\u200BHH\u200BHH\u200BHH", calls))
            .justifySelf(Align.START)
            .editStyle(style -> style.gridColumn(GridPlacement.line(1), GridPlacement.line(2)));
        Node sibling = Node.leaf().size(50, 50)
            .editStyle(style -> style.gridColumn(GridPlacement.line(2), GridPlacement.line(3)));
        Node grid = Node.grid(leaf, sibling)
            .columnTracks(Track.px(100), Track.auto());

        grid.computeLayout(AvailableSpace.maxContent(), AvailableSpace.maxContent());

        assertEquals(150f, grid.layout().width(), 0.001f);
        assertEquals(50f, grid.layout().height(), 0.001f);
        assertEquals(80f, leaf.layout().width(), 0.001f);
        assertEquals(50f, leaf.layout().height(), 0.001f);
        assertEquals(3, calls.get());
    }

    /**
     * A node's size measured for one axis must not be returned from the cache when the other axis is
     * queried, as the size in the non-requested axis is not guaranteed to be valid.
     */
    @Test
    void gridBlockItemHeightNotPollutedByWidthMeasure() {
        // Each grid item is a block container wrapping a measured leaf. The block layout algorithm
        // short-circuits width-only measures without computing a height, so a subsequent height
        // query must not reuse that cached result.
        Node a = blockGridItem(1);
        Node b = blockGridItem(2);
        Node c = blockGridItem(3);

        Node container = Node.grid(a, b, c)
            // The `auto` column is required to trigger intrinsic (width) sizing of the items before
            // the row-sizing (height) pass.
            .columnTracks(Track.percent(60), Track.auto())
            .width(1000);

        container.computeLayout(
            AvailableSpace.available(1000),
            AvailableSpace.available(1000),
            LayoutOptions.DEFAULT);

        Node[] items = {a, b, c};
        for (int index = 0; index < items.length; index++) {
            Layout layout = items[index].layout();
            assertEquals(19f, layout.height(), 0.001f);
            assertEquals(19f * index, layout.y(), 0.001f);
        }
    }

    private static Node blockGridItem(int row) {
        Node leaf = Node.leaf(input -> new Size(100, 19));
        return Node.block(leaf).editStyle(style -> {
            style.gridRow(GridPlacement.line(row), GridPlacement.line(row + 1));
            style.gridColumn(GridPlacement.line(1), GridPlacement.line(2));
        });
    }
}
