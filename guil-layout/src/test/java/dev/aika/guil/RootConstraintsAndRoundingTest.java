package dev.aika.guil;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RootConstraintsAndRoundingTest {

    @Test
    void rootConstraintsMaxMinDefinite() {
        Node a = Node.leaf().size(60, 20);
        Node b = Node.leaf().size(80, 20);
        Node root = Node.row(a, b);

        assertEquals(140f, root.computeLayout().width());
        assertEquals(140f, root.computeLayout(AvailableSpace.minContent(), AvailableSpace.maxContent()).width());
        assertEquals(200f, root.width(200).computeLayout(500, 500).width());
    }

    @Test
    void roundingUsesTaffyFloorPlusHalfAndCumulativeCoordinates() {
        Node c1 = Node.leaf().size(10.4f, 10.5f);
        Node c2 = Node.leaf().size(10.4f, 10.5f);
        Node root = Node.row(c1, c2);

        Layout r = root.computeLayout(100, 100);
        assertEquals(21f, r.width()); // floor(20.8 + 0.5) = 21
        assertEquals(0f, c1.layout().x());
        assertEquals(10f, c1.layout().width());
        assertEquals(10f, c2.layout().x()); // floor(10.4 + 0.5) = 10
        assertEquals(11f, c2.layout().width()); // floor(20.8 + 0.5) - floor(10.4 + 0.5) = 21 - 10 = 11

        Layout unrounded = root.computeLayout(
            AvailableSpace.available(100), AvailableSpace.available(100), LayoutOptions.UNROUNDED);
        assertSame(unrounded, root.unroundedLayout());
        assertEquals(20.8f, unrounded.width(), 0.001f);
        assertEquals(10.4f, c2.layout().x(), 0.001f);
    }

    @Test
    void rtlRootOffsetInDefiniteViewport() {
        Node root = Node.leaf().size(100, 40).editStyle(b -> b.direction(Direction.RTL));
        Layout l = root.computeLayout(300, 200);
        assertEquals(200f, l.x());
        assertEquals(0f, l.y());

        // Indefinite viewport -> x == 0
        Layout lMax = root.computeLayout(AvailableSpace.maxContent(), AvailableSpace.maxContent());
        assertEquals(0f, lMax.x());
    }
}
