package dev.aika.guil;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PositioningTest {
    @Test
    void absoluteInsetsUseTheClosestPositionedAncestor() {
        for (Display display : new Display[] { Display.BLOCK, Display.FLEX, Display.GRID }) {
            Node absolute = Node.leaf().absolute().size(10, 10).left(10).top(20);
            Node parent = Node.block(absolute).editStyle(style -> style.display(display)).size(50, 50);
            Node root = Node.block(parent).relative().size(100, 100).padding(30);
            root.computeLayout(100, 100);
            assertEquals(new Rect(-20, -10, 10, 10), absolute.layout().bounds(), display.toString());
            assertEquals(new Rect(10, 20, 10, 10), absolute.absoluteBounds(), display.toString());

            parent.position(Position.STICKY);
            root.computeLayout(100, 100);
            assertEquals(new Rect(40, 50, 10, 10), absolute.absoluteBounds(), display.toString());
        }
    }

    @Test
    void fixedDescendantUsesTheViewportThroughAnAbsoluteAncestor() {
        Node fixed = Node.leaf().position(Position.FIXED).size(10, 10).right(15).bottom(5);
        Node absolute = Node.row(fixed).absolute().left(40).top(30).size(50, 50);
        Node root = Node.row(absolute).relative().size(100, 100).margin(10);
        root.computeLayout(200, 150);
        assertEquals(new Rect(175, 135, 10, 10), fixed.absoluteBounds());
        assertEquals(new Rect(50, 40, 50, 50), absolute.absoluteBounds());
    }

    @Test
    void cachedStaticSubtreeReusesItsAnchorsWhenAnEarlierSiblingMovesIt() {
        Node absolute = Node.leaf().absolute().left(10).top(20).size(10, 10);
        Node spacer = Node.leaf().height(30);
        Node parent = Node.block(absolute).size(50, 50);
        Node root = Node.block(spacer, parent).relative().size(100, 100);
        root.computeLayout(100, 100);
        assertEquals(-10f, absolute.layout().y());
        spacer.height(40);
        root.computeLayout(100, 100);
        assertEquals(-20f, absolute.layout().y());
        assertEquals(20f, absolute.absoluteY());

        root.computeLayout(AvailableSpace.available(100), AvailableSpace.available(100), LayoutOptions.UNROUNDED);
        assertEquals(20f, absolute.unroundedAbsoluteBounds().y());
        parent.editStyle(s -> s.display(Display.NONE));
        root.computeLayout(100, 100);
        assertEquals(Rect.ZERO, absolute.layout().bounds());
        parent.editStyle(s -> s.display(Display.BLOCK));
        root.computeLayout(100, 100);
        assertEquals(20f, absolute.absoluteY());
    }

    @Test
    void failedPositioningKeepsTheLastCommittedLayout() {
        AtomicBoolean fail = new AtomicBoolean();
        Node first = Node.leaf().absolute().size(10, 10).left(10).top(20);
        Node second = Node.leaf(input -> {
            if (fail.get()) throw new IllegalStateException("measurement failed");
            return new Size(10, 10);
        }).absolute();
        Node root = Node.block(Node.block(first, second).size(50, 50)).relative().size(100, 100);
        root.computeLayout(100, 100);
        Layout before = first.layout();
        long revision = first.layoutRevision();
        first.left(25);
        fail.set(true);
        second.invalidateMeasure();
        assertThrows(IllegalStateException.class, () -> root.computeLayout(100, 100));
        assertEquals(before, first.layout());
        assertEquals(revision, first.layoutRevision());
        fail.set(false);
        root.computeLayout(100, 100);
        assertEquals(25f, first.absoluteX());
    }

    @Test
    void rootInsetsResolveAgainstTheViewport() {
        Node root = Node.block(Node.leaf()).absolute().left(10).right(20).top(15).bottom(25);
        root.computeLayout(200, 150);
        assertEquals(new Rect(10, 15, 170, 110), root.layout().bounds());

        root.relative().size(50, 40).margin(5);
        root.computeLayout(200, 150);
        assertEquals(new Rect(15, 20, 50, 40), root.layout().bounds());
    }

    @Test
    void initialContainingBlockUsesRootGridLinesWhenSpecified() {
        Node fixed = Node.leaf().position(Position.FIXED).size(10, 10).left(3).top(0)
            .editStyle(style -> style.gridColumn(GridPlacement.line(2), GridPlacement.line(3)));
        Node root = Node.grid(fixed).columnTracks(Track.px(20), Track.px(40)).size(60, 50);
        root.computeLayout(100, 100);
        assertEquals(new Rect(23, 0, 10, 10), fixed.absoluteBounds());
    }

    @Test
    void onlyTheContainingBlockIncludesHoistedOverflow() {
        Node absolute = Node.leaf().absolute().size(10, 10).left(120).top(0);
        Node inner = Node.block(absolute).size(40, 40).overflow(Overflow.SCROLL);
        Node root = Node.block(inner).relative().size(100, 100).overflow(Overflow.SCROLL);
        root.computeLayout(100, 100);
        assertEquals(30f, root.layout().scrollWidth());
        assertEquals(0f, inner.layout().scrollWidth());

        inner.relative();
        root.computeLayout(100, 100);
        assertEquals(0f, root.layout().scrollWidth());
        assertEquals(90f, inner.layout().scrollWidth());
    }

    @Test
    void onlyRelativeInFlowItemsApplyInsets() {
        for (Display display : new Display[] { Display.BLOCK, Display.FLEX, Display.GRID }) {
            Node child = Node.leaf().size(20, 20).left(10).top(15);
            Node root = Node.block(child).editStyle(style -> style.display(display)).size(100, 100);

            root.computeLayout(100, 100);
            assertEquals(0f, child.layout().x(), display.toString());
            assertEquals(0f, child.layout().y(), display.toString());

            child.relative();
            root.computeLayout(100, 100);
            assertEquals(10f, child.layout().x(), display.toString());
            assertEquals(15f, child.layout().y(), display.toString());

            child.position(Position.STICKY);
            root.computeLayout(100, 100);
            assertEquals(0f, child.layout().x(), display.toString());
            assertEquals(0f, child.layout().y(), display.toString());
        }
    }
}
