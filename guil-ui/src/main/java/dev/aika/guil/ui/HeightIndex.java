package dev.aika.guil.ui;

import java.util.List;
import java.util.function.ToDoubleFunction;

/** Fenwick tree of row heights. Gaps stay separate so width-dependent gaps need no rebuild. */
final class HeightIndex {
    private final double[] tree;
    private double total;

    <T> HeightIndex(List<T> items, ToDoubleFunction<T> height) {
        tree = new double[items.size() + 1];
        for (int i = 1; i < tree.length; i++) {
            double value = height.applyAsDouble(items.get(i - 1));
            total += value;
            tree[i] += value;
            int parent = i + (i & -i);
            if (parent < tree.length) tree[parent] += tree[i];
        }
    }

    void add(int index, double delta) {
        total += delta;
        for (int i = index + 1; i < tree.length; i += i & -i) tree[i] += delta;
    }

    double extent(float gap) {
        return total + Math.max(0, tree.length - 2) * (double) gap;
    }

    double offset(int index, float gap) {
        if (index == tree.length - 1) return extent(gap);
        double sum = index * (double) gap;
        for (int i = index; i > 0; i -= i & -i) sum += tree[i];
        return sum;
    }

    /** Number of rows ending at or before y. */
    int firstVisible(double y, float gap) {
        return search(y + gap, gap, true);
    }

    /** Number of rows starting strictly before y. */
    int endVisible(double y, float gap) {
        return y <= 0 ? 0 : Math.min(tree.length - 1, search(y, gap, false) + 1);
    }

    private int search(double y, float gap, boolean inclusive) {
        int count = 0;
        double sum = 0;
        for (int bit = Integer.highestOneBit(tree.length - 1); bit != 0; bit >>>= 1) {
            int next = count + bit;
            if (next >= tree.length) continue;
            double edge = sum + tree[next] + next * (double) gap;
            if (edge < y || (inclusive && edge == y)) {
                count = next;
                sum += tree[next];
            }
        }
        return count;
    }
}
