package dev.aika.guil;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScrollableOverflowTest {

    @Test
    void reversedFlexAxesExposeOverflowBeforeTheClientOrigin() {
        Node row = Node.row(Node.leaf().size(140, 20).flexShrink(0)).size(100, 50)
            .flexDirection(FlexDirection.ROW_REVERSE).overflow(Overflow.SCROLL);
        row.computeLayout(100, 50);

        assertTrue(row.layout().scrollableOverflow().reversedX());
        assertEquals(-40f, row.layout().scrollableOverflow().left());
        assertEquals(40f, row.layout().scrollWidth());

        Node column = Node.column(Node.leaf().size(20, 140).flexShrink(0)).size(50, 100)
            .flexDirection(FlexDirection.COLUMN_REVERSE).overflow(Overflow.SCROLL);
        column.computeLayout(50, 100);

        assertTrue(column.layout().scrollableOverflow().reversedY());
        assertEquals(-40f, column.layout().scrollableOverflow().top());
        assertEquals(40f, column.layout().scrollHeight());
    }

    @Test
    void reversedWrappingExposesCrossAxisOverflow() {
        Node root = Node.row(Node.leaf().size(80, 40), Node.leaf().size(80, 40)).size(100, 50)
            .flexWrap(FlexWrap.WRAP_REVERSE).alignContent(Justify.FLEX_START).overflow(Overflow.SCROLL);
        root.computeLayout(100, 50);

        assertFalse(root.layout().scrollableOverflow().reversedX());
        assertTrue(root.layout().scrollableOverflow().reversedY());
        assertEquals(30f, root.layout().scrollHeight());
    }

    @Test
    void aScrollContainerClipsOverflowPropagationOnBothAxes() {
        Node child = Node.row(Node.leaf().size(20, 100)).size(50, 30).overflow(Overflow.HIDDEN, Overflow.VISIBLE);
        Node root = Node.row(child).size(100, 50).overflow(Overflow.SCROLL);
        root.computeLayout(100, 50);

        assertEquals(70f, child.layout().scrollHeight());
        assertEquals(0f, root.layout().scrollHeight());

        child.overflow(Overflow.CLIP, Overflow.VISIBLE);
        root.computeLayout(100, 50);
        assertEquals(50f, root.layout().scrollHeight());
    }

    @Test
    void scrollRangeIncludesEndPaddingAndIgnoresUnreachableChildren() {
        Node oversized = Node.leaf().size(120, 40).flexShrink(0);
        Node unreachable = Node.leaf().size(20, 300).absolute().left(-21).top(0);
        Node root = Node.row(oversized, unreachable).size(100, 80).padding(10).overflow(Overflow.SCROLL);
        root.computeLayout(100, 80);

        assertEquals(40f, root.layout().scrollWidth());
        assertEquals(0f, root.layout().scrollHeight());
    }
}
