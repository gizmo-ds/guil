package dev.aika.guil.internal;

import dev.aika.guil.DetailedGridInfo;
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
        root.inLayout = true;
    }

    public void stageUnrounded(NodeState node, Layout unrounded) {
        node.stagedUnrounded = unrounded;
        markTouched(node);
    }

    public void stageFinal(NodeState node, Layout finalLayout) {
        node.stagedFinal = finalLayout;
        markTouched(node);
    }

    /**
     * Stages the detailed Grid snapshot for {@code node}; {@code null} explicitly clears it.
     *
     * <p>Only perform-layout passes should stage, so compute-size passes and cache hits leave the
     * previously published snapshot untouched. Rollback discards the staged value. The staged value
     * travels with the node's layout: it is published by {@link #commit} only when that node is in
     * the touched-layout list, which every node that stages grid info joins here.
     */
    public void stageDetailedGridInfo(NodeState node, DetailedGridInfo info) {
        if (info == null && node.publishedDetailedGridInfo == null && node.stagedDetailedGridInfo == null) {
            return;
        }
        node.stagedDetailedGridInfo = info;
        node.stagedDetailedGridInfoSet = true;
        markTouched(node);
    }

    private void markTouched(NodeState node) {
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
        for (NodeState node : touchedLayouts) {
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
            if (node.stagedDetailedGridInfoSet) {
                node.publishedDetailedGridInfo = node.stagedDetailedGridInfo;
                node.stagedDetailedGridInfo = null;
                node.stagedDetailedGridInfoSet = false;
            }
            node.inTouchedLayoutList = false;
        }
        for (NodeState cache : touchedCaches) {
            cache.inTouchedCacheList = false;
        }
        touchedLayouts.clear();
        touchedCaches.clear();
        root.inLayout = false;
    }

    public void rollback() {
        for (NodeState node : touchedLayouts) {
            node.stagedUnrounded = null;
            node.stagedFinal = null;
            node.stagedDetailedGridInfo = null;
            node.stagedDetailedGridInfoSet = false;
            node.inTouchedLayoutList = false;
        }
        for (NodeState cache : touchedCaches) {
            cache.inTouchedCacheList = false;
            cache.invalidateAncestors();
        }
        root.rootClean = false;
        touchedLayouts.clear();
        touchedCaches.clear();
        root.inLayout = false;
    }
}
