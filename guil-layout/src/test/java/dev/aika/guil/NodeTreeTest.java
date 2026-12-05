package dev.aika.guil;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NodeTreeTest {

    @Test
    void treeOwnershipValidationAndReparenting() {
        Node a = Node.leaf();
        Node b = Node.leaf();
        Node parent1 = Node.row(a, b);
        Node parent2 = Node.column();

        assertSame(parent1, a.parent());
        assertEquals(2, parent1.children().size());
        assertThrows(UnsupportedOperationException.class, () -> parent1.children().add(Node.leaf()));

        // Duplicate, already parented, self, cycle
        assertThrows(IllegalArgumentException.class, () -> parent2.add(a));
        assertThrows(IllegalArgumentException.class, () -> parent2.add(parent2));
        assertThrows(IllegalArgumentException.class, () -> a.add(parent1));

        Node c = Node.leaf();
        Node d = Node.leaf();
        // Atomic batch failure: d is valid, a has parent1 -> neither added
        assertThrows(IllegalArgumentException.class, () -> parent2.add(d, a));
        assertNull(d.parent());
        assertTrue(parent2.children().isEmpty());

        // moveTo reparents cleanly
        a.moveTo(parent2);
        assertSame(parent2, a.parent());
        assertEquals(1, parent1.children().size());
        assertEquals(1, parent2.children().size());

        // setChildren reorders and detaches omitted
        parent1.setChildren(d, b);
        assertSame(parent1, d.parent());
        assertEquals(2, parent1.children().size());
        parent1.setChildren(d);
        assertNull(b.parent());
    }

    @Test
    void measurableLeafGuards() {
        Node leaf = Node.leaf(input -> new Size(10, 10));
        Node child = Node.leaf();

        assertThrows(IllegalArgumentException.class, () -> leaf.add(child));
        assertThrows(IllegalArgumentException.class, () -> leaf.setChildren(child));
        assertThrows(IllegalArgumentException.class, () -> child.moveTo(leaf));
        assertThrows(IllegalArgumentException.class, () -> leaf.editStyle(b -> b.display(Display.GRID)));
    }

    @Test
    void preLayoutSnapshotGuards() {
        Node n = Node.leaf();
        assertFalse(n.hasLayout());
        assertEquals(0L, n.layoutRevision());
        assertThrows(IllegalStateException.class, n::layout);
        assertThrows(IllegalStateException.class, n::unroundedLayout);

        Node parent = Node.row(n);
        assertThrows(IllegalStateException.class, () -> n.computeLayout(100, 100));
        assertThrows(IllegalArgumentException.class, () -> parent.computeLayout(-1, 100));
        assertThrows(IllegalArgumentException.class, () -> parent.computeLayout(100, -1));
    }
}
