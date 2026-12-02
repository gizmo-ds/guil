package dev.aika.guil.internal;

import dev.aika.guil.AvailableSpace;
import dev.aika.guil.Direction;
import dev.aika.guil.Layout;
import dev.aika.guil.Measure;

import java.util.ArrayList;
import java.util.List;

/**
 * Internal per-node state shared between {@link dev.aika.guil.Node} and the layout engine.
 */
public final class NodeState {

    public final Object owner;
    public NodeState parent;
    public final ArrayList<NodeState> children = new ArrayList<>();
    public final MutableStyle style = new MutableStyle();
    public Measure measure;
    public final LayoutCache cache = new LayoutCache();

    public long measureEpoch = 0L;
    public boolean inLayout = false;

    // Published snapshots
    public Layout publishedUnrounded;
    public Layout publishedFinal;
    public long layoutRevision = 0L;

    // Root clean tracking for fast unchanged relayout / rounding toggle
    public boolean rootClean = false;
    public AvailableSpace lastRootAvailableWidth;
    public AvailableSpace lastRootAvailableHeight;
    public boolean lastRootRound = true;

    // Transaction staging fields
    public Layout stagedUnrounded;
    public Layout stagedFinal;
    public boolean inTouchedLayoutList = false;
    public boolean inTouchedCacheList = false;

    public NodeState(Object owner) {
        this.owner = owner;
    }

    public Direction resolveDirection() {
        NodeState cur = this;
        while (cur != null) {
            Direction d = cur.style.direction;
            if (d != Direction.INHERIT) {
                return d;
            }
            cur = cur.parent;
        }
        return Direction.LTR;
    }

    public void invalidateSubtreeRootFlag() {
        NodeState root = this;
        while (root.parent != null) {
            root = root.parent;
        }
        root.rootClean = false;
    }

    public void invalidateAncestors() {
        NodeState cur = this;
        while (cur != null) {
            cur.cache.clear();
            cur.rootClean = false;
            cur = cur.parent;
        }
    }

    public void invalidateMeasureAndAncestors() {
        measureEpoch++;
        invalidateAncestors();
    }

    public boolean isAnyAncestorInLayout() {
        NodeState cur = this;
        while (cur != null) {
            if (cur.inLayout) {
                return true;
            }
            cur = cur.parent;
        }
        return false;
    }

    public List<NodeState> childrenInternal() {
        return children;
    }
}
