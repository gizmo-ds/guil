package dev.aika.guil.ui;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Built only on demand. A structural edit or a child's type change drops the parent's index. */
final class GcssChildIndex {
    private final Map<UiNode, Integer> positions;
    private int[] forward, reverse;

    private GcssChildIndex(List<UiNode> children) {
        positions = new IdentityHashMap<>(children.size());
        for (int i = 0; i < children.size(); i++) positions.put(children.get(i), i);
    }

    static GcssChildIndex of(UiNode parent) {
        GcssData data = parent.gcssData();
        if (data.childIndex == null || data.childIndex.positions.size() != parent.children.size())
            data.childIndex = new GcssChildIndex(parent.children);
        return data.childIndex;
    }

    int index(UiNode child) { return positions.getOrDefault(child, -1); }

    int ordinal(UiNode child, int index, boolean fromEnd) {
        if (forward == null) {
            var children = child.parent.children;
            forward = new int[children.size()];
            reverse = new int[children.size()];
            Map<String, Integer> counts = new HashMap<>();
            for (int i = 0; i < children.size(); i++) forward[i] = counts.merge(children.get(i).gcssType(), 1, Integer::sum);
            for (int i = 0; i < children.size(); i++) reverse[i] = counts.get(children.get(i).gcssType()) - forward[i] + 1;
        }
        return fromEnd ? reverse[index] : forward[index];
    }
}
