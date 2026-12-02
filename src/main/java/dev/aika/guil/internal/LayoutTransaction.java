package dev.aika.guil.internal;

import dev.aika.guil.Layout;

import java.util.ArrayList;

/**
 * Transactional staging context for a single {@code computeLayout} invocation.
 * Ensures that exceptions during layout (e.g. from {@link dev.aika.guil.Measure})
 * leave all published snapshots and revisions intact and clear poisoned cache entries.
 */
public final class LayoutTransaction {

    private final NodeState root;
    private final ArrayList<NodeState> touchedLayouts = new ArrayList<>();
    private final ArrayList<NodeState> touchedCaches = new ArrayList<>();

    public LayoutTransaction(NodeState root) {
        this.root = root;
    }

    public void begin() {
        setInLayoutSubtree(root, true);
    }

    public void stageUnrounded(NodeState node, Layout unrounded) {
        node.stagedUnrounded = unrounded;
        if (!node.inTouchedLayoutList) {
            node.inTouchedLayoutList = true;
            touchedLayouts.add(node);
        }
    }

    public void stageFinal(NodeState node, Layout finalLayout) {
        node.stagedFinal = finalLayout;
        if (!node.inTouchedLayoutList) {
            node.inTouchedLayoutList = true;
            touchedLayouts.add(node);
        }
    }

    public Layout getUnroundedForRounding(NodeState node) {
        return node.stagedUnrounded != null ? node.stagedUnrounded : node.publishedUnrounded;
    }

    public void markCacheWritten(NodeState node) {
        if (!node.inTouchedCacheList) {
            node.inTouchedCacheList = true;
            touchedCaches.add(node);
        }
    }

    public void commit() {
        for (int i = 0; i < touchedLayouts.size(); i++) {
            NodeState node = touchedLayouts.get(i);
            if (node != root) {
                node.rootClean = false;
            }
            if (node.stagedUnrounded != null) {
                node.publishedUnrounded = node.stagedUnrounded;
                node.stagedUnrounded = null;
            }
            if (node.stagedFinal != null) {
                Layout nextFinal = node.stagedFinal;
                node.stagedFinal = null;
                if (node.publishedFinal == null) {
                    node.publishedFinal = nextFinal;
                    node.layoutRevision = 1L;
                } else if (!node.publishedFinal.equals(nextFinal)) {
                    node.publishedFinal = nextFinal;
                    node.layoutRevision++;
                }
            }
            node.inTouchedLayoutList = false;
        }
        for (int i = 0; i < touchedCaches.size(); i++) {
            touchedCaches.get(i).inTouchedCacheList = false;
        }
        touchedLayouts.clear();
        touchedCaches.clear();
        setInLayoutSubtree(root, false);
    }

    public void rollback() {
        for (int i = 0; i < touchedLayouts.size(); i++) {
            NodeState node = touchedLayouts.get(i);
            node.stagedUnrounded = null;
            node.stagedFinal = null;
            node.inTouchedLayoutList = false;
        }
        for (int i = 0; i < touchedCaches.size(); i++) {
            NodeState node = touchedCaches.get(i);
            node.inTouchedCacheList = false;
            node.invalidateAncestors();
        }
        root.rootClean = false;
        touchedLayouts.clear();
        touchedCaches.clear();
        setInLayoutSubtree(root, false);
    }

    private static void setInLayoutSubtree(NodeState node, boolean value) {
        node.inLayout = value;
        for (int i = 0; i < node.children.size(); i++) {
            setInLayoutSubtree(node.children.get(i), value);
        }
    }
}
