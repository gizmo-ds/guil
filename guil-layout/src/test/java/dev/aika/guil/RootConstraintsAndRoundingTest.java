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
    void roundingKeepsNestedSiblingEdgesAdjacent() {
        Node first = Node.leaf().size(10.4f, 10.4f);
        Node second = Node.leaf().size(10.4f, 10.4f);
        Node row = Node.row(first, second);
        Node root = Node.row(Node.leaf().size(0.4f, 0), row);

        root.computeLayout();

        assertEquals(11f, first.layout().width());
        assertEquals(first.layout().x() + first.layout().width(), second.layout().x());
    }

    @Test
    void snappedContentIgnoresFractionalAncestorOffsets() {
        Node label = Node.leaf().size(9.5f, 9);
        Node button = Node.row(label).center().size(40, 20);
        Node first = Node.leaf().size(10, 10.4f);
        Node second = Node.leaf().size(10, 10.4f);
        Node fractional = Node.column(first, second);
        Node root = Node.column(button, fractional);
        for (float offset : new float[]{0, 0.4f, 0.5f, 0.9f}) {
            root.editStyle(b -> b.padding(offset));
            root.computeLayout(AvailableSpace.maxContent(), AvailableSpace.maxContent(), LayoutOptions.SNAPPED);
            assertEquals(20f, button.layout().height());
            assertEquals(6f, label.layout().y(), "offset " + offset);
            assertEquals(15f, label.layout().x(), "offset " + offset);
            // Boxes with a fractional height still round cumulatively, leaving no gap between siblings.
            assertEquals(first.layout().y() + first.layout().height(), second.layout().y());
            assertEquals(fractional.layout().height(), second.layout().y() + second.layout().height());
        }
        // Switching options must republish a clean tree.
        root.editStyle(b -> b.padding(0.5f));
        root.computeLayout(AvailableSpace.maxContent(), AvailableSpace.maxContent(), LayoutOptions.SNAPPED);
        root.computeLayout();
        assertEquals(5f, label.layout().y());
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
