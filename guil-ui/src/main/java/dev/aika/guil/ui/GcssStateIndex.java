package dev.aika.guil.ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Reverse index for selectors that depend on interaction state or child lists. */
final class GcssStateIndex {
    static final int LOCAL = 1, OWNER = 2, SUBTREE = 4, NEXT = 8;
    int adjacentDepth;
    private final Map<String, List<Entry>> buckets = new HashMap<>();

    // Functional selectors share their subject with the enclosing compound, but not its predecessors.
    private record Candidate(GcssSelector.Compound part, Candidate enclosing) {
        boolean matches(UiNode node, UiNode root) {
            return part.matchesCandidate(node, root) && (enclosing == null || enclosing.matches(node, root));
        }

        String key() {
            if (part.id() != null) return part.id();
            if (!part.classes().isEmpty()) return part.classes().get(0);
            if (part.type() != null) return part.type();
            return enclosing == null ? null : enclosing.key();
        }
    }

    private record Entry(Candidate candidate, int impact, Predicate<UiRuntime> condition) { }

    private List<Entry> bucket(String key) {
        return buckets.computeIfAbsent(key, ignored -> new ArrayList<>(1));
    }

    void add(GcssSelector selector, Predicate<UiRuntime> condition) {
        if (selector.states() == 0) return;
        index(selector.subject(), selector.part() == null ? LOCAL : LOCAL | OWNER, null, condition, 0);
    }

    private void index(GcssSelector.Compound part, int impact, Candidate enclosing, Predicate<UiRuntime> condition, int distance) {
        while (part != null) {
            Candidate candidate = null;
            if (part.dependencies() != 0) {
                candidate = new Candidate(part, enclosing);
                bucket(candidate.key()).add(new Entry(candidate, impact, condition));
            }
            for (var test : part.tests()) {
                if (!(test instanceof GcssSelector.Alternatives alternatives)) continue;
                for (var option : alternatives.options()) {
                    if (option.states() == 0) continue;
                    if (candidate == null) candidate = new Candidate(part, enclosing);
                    index(option.subject(), impact, candidate, condition, distance);
                }
            }
            // Only consecutive '+' links can propagate a change outside this subtree.
            distance = part.combinator() == '+' ? distance + 1 : 0;
            adjacentDepth = Math.max(adjacentDepth, distance);
            impact = distance == 0 ? SUBTREE : NEXT;
            enclosing = null;
            part = part.previous();
        }
    }

    void addAll(GcssStateIndex other) {
        adjacentDepth = Math.max(adjacentDepth, other.adjacentDepth);
        other.buckets.forEach((key, entries) -> bucket(key).addAll(entries));
    }

    int impact(UiNode node, UiNode root, int bits) {
        int result = lookup(null, node, root, bits) | lookup(node.gcssType(), node, root, bits);
        if (node.gcssId() != null) result |= lookup(node.gcssId(), node, root, bits);
        for (String name : node.gcssClasses()) result |= lookup(name, node, root, bits);
        return result;
    }

    private int lookup(String key, UiNode node, UiNode root, int bits) {
        List<Entry> entries = buckets.get(key);
        if (entries == null) return 0;
        int result = 0;
        for (int i = 0; i < entries.size(); i++) {
            Entry entry = entries.get(i);
            if ((entry.candidate.part.dependencies() & bits) != 0 && entry.candidate.matches(node, root)
                    && GcssStyleSheet.applies(entry.condition, node)) result |= entry.impact;
        }
        return result;
    }
}
