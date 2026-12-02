package dev.aika.guil;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class CachingAndLifecycleTest {

    @Test
    void unchangedRelayoutAndRoundingToggleReuseAndRevision() {
        AtomicInteger calls = new AtomicInteger();
        Node leaf = Node.leaf(in -> {
            calls.incrementAndGet();
            return new Size(33.4f, 19.6f);
        });
        Node root = Node.row(leaf);

        Layout first = root.computeLayout(200, 200);
        int afterFirst = calls.get();
        assertTrue(afterFirst >= 1);
        assertEquals(1L, root.layoutRevision());
        assertEquals(1L, leaf.layoutRevision());

        // Repeated identical layout: 0 new measure calls, same snapshot reference, unchanged revision
        Layout second = root.computeLayout(200, 200);
        assertEquals(afterFirst, calls.get());
        assertSame(first, second);
        assertEquals(1L, root.layoutRevision());
        assertEquals(1L, leaf.layoutRevision());

        // Toggle rounding: 0 new measure calls, revision increments when values differ
        root.computeLayout(AvailableSpace.available(200), AvailableSpace.available(200), LayoutOptions.UNROUNDED);
        assertEquals(afterFirst, calls.get());
        assertEquals(2L, root.layoutRevision());
        assertEquals(33.4f, leaf.layout().width(), 0.001f);

        // Toggle back to rounded: 0 new measure calls
        root.computeLayout(AvailableSpace.available(200), AvailableSpace.available(200), LayoutOptions.DEFAULT);
        assertEquals(afterFirst, calls.get());
        assertEquals(3L, root.layoutRevision());
    }

    @Test
    void directionPercentageAndReparentingMatchFreshTree() {
        Node child = Node.leaf().widthPercent(50).height(20);
        Node p1 = Node.row(child).width(200);
        p1.computeLayout(200, 100);
        assertEquals(100f, child.layout().width());

        // Reparent to wider container with RTL
        Node p2 = Node.row().width(400).editStyle(b -> b.direction(Direction.RTL));
        child.moveTo(p2);
        p2.computeLayout(400, 100);

        Node freshChild = Node.leaf().widthPercent(50).height(20);
        Node freshP2 = Node.row(freshChild).width(400).editStyle(b -> b.direction(Direction.RTL));
        freshP2.computeLayout(400, 100);

        assertEquals(freshChild.layout(), child.layout());
        assertEquals(freshP2.layout(), p2.layout());
    }

    @Test
    void detachedNodeRecomputesItsRootLayoutWithTheSameConstraints() {
        Node child = Node.leaf().size(20, 10);
        Layout standalone = child.computeLayout(100, 100);
        Node parent = Node.row(Node.leaf().size(30, 10), child);

        parent.computeLayout(100, 100);
        assertEquals(30f, child.layout().x());

        child.detach();
        assertEquals(standalone, child.computeLayout(100, 100));
    }

    @Test
    void stackOverflowDuringLayoutAllowsTreeEditsAndRetry() {
        Node branch = Node.column();
        for (int depth = 0; depth < 30_000; depth++) {
            branch = Node.column(branch);
        }
        Node root = Node.column();
        Layout published = root.computeLayout();
        root.add(branch);

        assertThrows(StackOverflowError.class, root::computeLayout);
        assertSame(published, root.layout());

        branch.detach();
        branch.setChildren(Node.leaf().size(20, 10));
        assertEquals(20f, branch.computeLayout().width());
        assertEquals(0f, root.computeLayout().width());
    }

    @Test
    void exceptionRollbackPreservesPublishedSnapshotsAndAllowsRetry() {
        AtomicBoolean shouldFail = new AtomicBoolean(false);
        AtomicInteger width = new AtomicInteger(40);
        Node leaf = Node.leaf(in -> {
            if (shouldFail.get()) {
                throw new IllegalStateException("transient measure failure");
            }
            return new Size(width.get(), 20);
        });
        Node root = Node.row(leaf);

        root.computeLayout(200, 100);
        Layout prevRoot = root.layout();
        Layout prevLeaf = leaf.layout();
        long prevRev = leaf.layoutRevision();

        shouldFail.set(true);
        width.set(90);
        leaf.invalidateMeasure();

        assertThrows(IllegalStateException.class, () -> root.computeLayout(200, 100));
        assertSame(prevRoot, root.layout());
        assertSame(prevLeaf, leaf.layout());
        assertEquals(prevRev, leaf.layoutRevision());

        // Fix and retry
        shouldFail.set(false);
        root.computeLayout(200, 100);
        assertEquals(90f, leaf.layout().width());
        assertEquals(prevRev + 1, leaf.layoutRevision());
    }

    @Test
    void reentrantComputeLayoutAndMutationInMeasureAreRejected() {
        AtomicReference<Node> rootRef = new AtomicReference<>();
        Node sibling = Node.leaf();
        Node otherRoot = Node.row();
        Node leaf = Node.leaf(in -> {
            assertThrows(IllegalStateException.class, () -> rootRef.get().computeLayout(100, 100));
            assertThrows(IllegalStateException.class, () -> rootRef.get().width(300));
            assertThrows(IllegalStateException.class, sibling::detach);
            assertThrows(IllegalStateException.class, () -> otherRoot.add(rootRef.get()));
            return new Size(20, 20);
        });
        Node root = Node.row(leaf, sibling);
        rootRef.set(root);
        root.computeLayout(100, 100);
        assertEquals(20f, leaf.layout().width());
    }

    @Test
    void computeSizeVsPerformLayoutKnownWidthAndContentBoxInset() {
        // ComputeSize-only: outer knownWidth=100, padding L/R=10, border L/R=2 ->
        // callback receives knownWidth=100 and availableWidth=Definite(76).
        // PerformLayout: callback receives empty knownWidth and availableWidth=Definite(76).
        AtomicReference<MeasureInput> computeSizeInput = new AtomicReference<>();
        AtomicReference<MeasureInput> performLayoutInput = new AtomicReference<>();

        Node leaf = Node.leaf(in -> {
            if (in.knownWidth().isPresent()) {
                computeSizeInput.set(in);
            } else {
                performLayoutInput.set(in);
            }
            return new Size(30, 20);
        }).padding(0, 10).editStyle(b -> b.border(0, 2));

        // in Flex column with alignItems=STRETCH, Flex calls ComputeSize(knownWidth=100) during base/hypo sizing
        // and PerformLayout(knownWidth=100) during final pass.
        Node flexCol = Node.column(leaf).width(100);
        flexCol.computeLayout(100, 200);

        assertNotNull(computeSizeInput.get(), "Expected ComputeSize measure call");
        assertEquals(100.0, computeSizeInput.get().knownWidth().orElseThrow(), 0.001);
        assertEquals(AvailableSpace.available(76f), computeSizeInput.get().availableWidth());

        assertNotNull(performLayoutInput.get(), "Expected PerformLayout measure call");
        assertTrue(performLayoutInput.get().knownWidth().isEmpty());
        assertEquals(AvailableSpace.available(76f), performLayoutInput.get().availableWidth());
    }
}
