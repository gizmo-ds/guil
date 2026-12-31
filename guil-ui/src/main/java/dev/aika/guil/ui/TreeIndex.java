package dev.aika.guil.ui;

import java.util.Arrays;
import java.util.Objects;

/** Stable preorder indices for item occurrences, independent of mounted rows. */
final class TreeIndex {
    private Tree.Item[] items;
    private int[] parents;
    private int[] depths;
    private int[] ends;
    private int[] lastChildren;
    private final boolean[] expanded;
    private int size;
    private Visibility visibility;

    TreeIndex(Tree.Item[] roots) {
        int capacity = roots.length;
        items = new Tree.Item[capacity];
        parents = new int[capacity];
        depths = new int[capacity];
        ends = new int[capacity];
        lastChildren = new int[capacity];
        for (Tree.Item root : roots) {
            int i = append(root, -1);
            while (i >= 0) {
                // Until the subtree closes, its end slot is the next child offset.
                var children = items[i].children();
                if (ends[i] < children.size()) {
                    i = append(children.get(ends[i]++), i);
                } else {
                    ends[i] = size;
                    i = parents[i];
                }
            }
        }
        expanded = new boolean[size];
    }

    private int append(Tree.Item item, int parent) {
        if (size == items.length) {
            int capacity = size + Math.max(8, size / 2);
            items = Arrays.copyOf(items, capacity);
            parents = Arrays.copyOf(parents, capacity);
            depths = Arrays.copyOf(depths, capacity);
            ends = Arrays.copyOf(ends, capacity);
            lastChildren = Arrays.copyOf(lastChildren, capacity);
        }
        items[size] = item;
        parents[size] = parent;
        lastChildren[size] = -1;
        if (parent >= 0) {
            depths[size] = depths[parent] + 1;
            lastChildren[parent] = size;
        }
        return size++;
    }

    int size() { return size; }
    Tree.Item item(int i) { return items[Objects.checkIndex(i, size)]; }
    int parent(int i) { return parents[Objects.checkIndex(i, size)]; }
    int depth(int i) { return depths[Objects.checkIndex(i, size)]; }
    int end(int i) { return ends[Objects.checkIndex(i, size)]; }
    int lastChild(int i) { return lastChildren[Objects.checkIndex(i, size)]; }
    boolean branch(int i) { return lastChild(i) >= 0; }
    boolean expanded(int i) { return expanded[i]; }

    boolean expanded(int i, boolean value) {
        if (expanded[i] == value || !branch(i)) return false;
        expanded[i] = value;
        if (visibility != null) visibility.add(1, 0, visibility.base, i + 1, ends[i], value ? -1 : 1);
        return true;
    }

    /** From a visible item, skip collapsed descendants without a rank lookup. */
    int next(int i) { return expanded[i] ? i + 1 : ends[i]; }

    private Visibility visibility() {
        if (visibility == null) visibility = new Visibility();
        return visibility;
    }

    int visibleCount() { return visibility().count[1]; }

    int at(int rank) {
        Visibility v = visibility();
        Objects.checkIndex(rank, v.count[1]);
        int node = 1;
        while (node < v.base) {
            int left = node * 2;
            int leftCount = v.minimum[left] <= v.minimum[left + 1] ? v.count[left] : 0;
            if (rank < leftCount) {
                node = left;
            } else {
                rank -= leftCount;
                node = left + 1;
            }
        }
        return node - v.base;
    }

    /** Visible rank at or before i. For a hidden item this is its visible collapsed ancestor. */
    int rank(int i) {
        Objects.checkIndex(i, size);
        Visibility v = visibility();
        // Count minima in the inclusive prefix. Discard the accumulated count if a sibling
        // has lower coverage; only siblings to the left contribute to the prefix.
        int count = 1;
        for (int node = v.base + i; node > 1; node /= 2) {
            int sibling = node ^ 1;
            if (v.minimum[node] > v.minimum[sibling]) count = 0;
            if (sibling < node && v.minimum[sibling] <= v.minimum[node]) count += v.count[sibling];
        }
        return count - 1;
    }

    /**
     * A leaf's coverage is its number of collapsed ancestors. Roots always have zero
     * coverage, so the global minimum occurs exactly at visible items. Each node
     * counts its minima, excluding ancestor offsets shared by both siblings. Thus
     * rank and select can compare siblings without propagating pending offsets.
     */
    private final class Visibility {
        final int base = size <= 1 ? 1 : Integer.highestOneBit(size - 1) << 1;
        final int[] minimum = new int[base * 2];
        final int[] count = new int[base * 2];
        final int[] offset = new int[base];

        Visibility() {
            for (int i = 0; i < size; i++) {
                int parent = parents[i];
                if (parent >= 0) minimum[base + i] = minimum[base + parent] + (expanded[parent] ? 0 : 1);
                count[base + i] = 1;
            }
            Arrays.fill(minimum, base + size, minimum.length, Integer.MAX_VALUE);
            for (int node = base - 1; node > 0; node--) merge(node);
        }

        void add(int node, int start, int end, int from, int to, int delta) {
            if (from <= start && end <= to) {
                minimum[node] += delta;
                if (node < base) offset[node] += delta;
                return;
            }
            int mid = (start + end) >>> 1;
            if (from < mid) add(node * 2, start, mid, from, to, delta);
            if (to > mid) add(node * 2 + 1, mid, end, from, to, delta);
            merge(node);
        }

        private void merge(int node) {
            int left = node * 2, right = left + 1;
            int min = Math.min(minimum[left], minimum[right]);
            minimum[node] = min + offset[node];
            count[node] = (minimum[left] == min ? count[left] : 0)
                + (minimum[right] == min ? count[right] : 0);
        }
    }
}
