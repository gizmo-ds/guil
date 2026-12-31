package dev.aika.guil.ui;

import java.util.Set;

/** Supplies the world layer of a virtual {@link InfiniteCanvas}. Accessed on the UI thread. */
public interface CanvasItemSource<K> {
    /**
     * Emit each intersecting item once in stacking order, plus any dependencies, non-recyclable
     * items and still-existing pinned keys (focus, pointer capture or overlay ownership).
     * Emit all items for {@link CanvasViewport#ALL} when GCSS tests item positions, adjacency or world emptiness.
     * Use conservative bounds including visual overflow. Do not retain the sink, mutate the UI
     * or change the source during a query.
     */
    void query(CanvasViewport area, Set<K> pinned, Sink<K> items);

    /** Called for entering keys that need a new root. Its scope lives until that root is evicted. */
    Element item(K key);

    /** Optional same-window handoff for stateless items. No pool survives the query. */
    interface Recycling<K> extends CanvasItemSource<K> {
        /** Return the same object by identity for interchangeable roots, or null to prohibit reuse. */
        Object reuseGroup(K key);

        /**
         * Transfer an outgoing root and its scope after all new mounts have succeeded. Replace
         * all key-specific state, including event targets and disposal ownership. This commit
         * must not throw, mutate the source or change the world children. Position is automatic.
         */
        void rebind(K previous, K next, UiNode root);
    }

    @FunctionalInterface
    interface Sink<K> {
        /** Place the root at this world position. Keys must be non-null, unique and stable. */
        void add(K key, double x, double y);
    }
}
