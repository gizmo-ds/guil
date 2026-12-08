package dev.aika.guil;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NodeUserDataTest {
    @Test
    void userDataIsFluentAndDoesNotInvalidatePublishedLayout() {
        Node node = Node.leaf().size(20, 10);
        Layout first = node.computeLayout();
        long revision = node.layoutRevision();
        Object data = new Object();

        assertSame(node, node.userData(data));
        assertSame(data, node.userData());
        assertSame(first, node.computeLayout());
        assertEquals(revision, node.layoutRevision());

        node.userData(null);
        assertNull(node.userData());
        assertEquals(revision, node.layoutRevision());
    }
}
