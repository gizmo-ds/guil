package dev.aika.guil;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class LeafAndRootLayoutTest {

    @Test
    void basicLeafAndHiddenSubtree() {
        Node leaf = Node.leaf().size(100.4f, 50.6f).padding(5, 10);
        Layout rounded = leaf.computeLayout(200, 200);
        assertEquals(100f, rounded.width());
        assertEquals(51f, rounded.height());
        assertEquals(1L, leaf.layoutRevision());

        Layout unrounded = leaf.unroundedLayout();
        assertEquals(100.4f, unrounded.width(), 0.001f);
        assertEquals(50.6f, unrounded.height(), 0.001f);

        // Hidden root clears to 0x0
        Node hidden = Node.leaf().size(100, 50).editStyle(b -> b.display(Display.NONE));
        Layout hiddenLayout = hidden.computeLayout(200, 200);
        assertEquals(0f, hiddenLayout.width());
        assertEquals(0f, hiddenLayout.height());
    }

    @Test
    void rtlRootOffsetAndEmptyGridZeroSize() {
        Node rtlLeaf = Node.leaf().size(120, 40).editStyle(b -> b.direction(Direction.RTL));
        Layout rtl = rtlLeaf.computeLayout(300, 200);
        assertEquals(180f, rtl.x());
        assertEquals(0f, rtl.y());

        Node emptyGrid = Node.grid().columnTracks(Track.px(240));
        Layout gridLayout = emptyGrid.computeLayout(500, 500);
        assertEquals(0f, gridLayout.width());
        assertEquals(0f, gridLayout.height());
    }

    @Test
    void absoluteShrinkToFitSubtractsSignedInsetsFromAvailableSpace() {
        Node child = Node.leaf(input -> new Size(
            ((AvailableSpace.Definite) input.availableWidth()).value(),
            ((AvailableSpace.Definite) input.availableHeight()).value()
        )).position(Position.ABSOLUTE).left(40).top(-10);
        Node root = Node.row(child).size(100, 100);

        root.computeLayout();

        assertEquals(40f, child.layout().x());
        assertEquals(-10f, child.layout().y());
        assertEquals(60f, child.layout().width());
        assertEquals(110f, child.layout().height());
    }

    @Test
    void unchangedRelayoutAndRoundingToggleSkipMeasure() {
        AtomicInteger calls = new AtomicInteger();
        Node leaf = Node.leaf(input -> {
            calls.incrementAndGet();
            return new Size(33.4f, 19.6f);
        });

        leaf.computeLayout(200, 200);
        assertEquals(1, calls.get());
        assertEquals(1L, leaf.layoutRevision());
        assertEquals(33f, leaf.layout().width());

        // Same constraints & options -> 0 measure calls, same revision
        leaf.computeLayout(200, 200);
        assertEquals(1, calls.get());
        assertEquals(1L, leaf.layoutRevision());

        // Toggle to unrounded -> 0 measure calls, revision increments because float != rounded
        leaf.computeLayout(AvailableSpace.available(200), AvailableSpace.available(200), LayoutOptions.UNROUNDED);
        assertEquals(1, calls.get());
        assertEquals(2L, leaf.layoutRevision());
        assertEquals(33.4f, leaf.layout().width(), 0.001f);
    }
}
