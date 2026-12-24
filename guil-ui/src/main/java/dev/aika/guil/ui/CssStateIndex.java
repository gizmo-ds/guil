package dev.aika.guil.ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Reverse index for selectors that depend on interaction state or child lists. */
final class CssStateIndex {
    static final int LOCAL = 1, OWNER = 2, SUBTREE = 4;
    static final int NEXT = 8, FOLLOWING = 16, NEXT_TREE = 32, FOLLOWING_TREE = 64;
    static final int SIBLINGS = NEXT | FOLLOWING | NEXT_TREE | FOLLOWING_TREE;
    private final Map<String, List<Entry>> buckets = new HashMap<>();
    private final List<Structure> structure = new ArrayList<>();

    // Functional selectors share their subject with the enclosing compound, but not its predecessors.
    private record Candidate(CssSelector.Compound part, Candidate enclosing) {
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

    private record Entry(Candidate candidate, int impact, Predicate<UiRect> condition) { }
    private record Structure(Candidate candidate, boolean empty, boolean siblings, Predicate<UiRect> condition) { }

    void add(CssSelector selector, Predicate<UiRect> condition) {
        if (selector.states() == 0 && !selector.siblings()) return;
        index(selector.subject(), selector.part() == null ? LOCAL : LOCAL | OWNER, null, condition);
    }

    private void index(CssSelector.Compound part, int impact, Candidate enclosing, Predicate<UiRect> condition) {
        while (part != null) {
            Candidate candidate = null;
            if (part.required() != 0) {
                candidate = new Candidate(part, enclosing);
                buckets.computeIfAbsent(candidate.key(), key -> new ArrayList<>()).add(new Entry(candidate, impact, condition));
            }
            boolean empty = false, siblings = part.combinator() == '+' || part.combinator() == '~';
            for (var test : part.tests()) {
                if (test == CssSelector.Test.EMPTY) empty = true;
                else if (test instanceof CssSelector.PositionTest) siblings = true;
                else if (test instanceof CssSelector.Alternatives alternatives) {
                    for (var option : alternatives.options()) {
                        if (option.states() == 0 && !option.siblings()) continue;
                        if (candidate == null) candidate = new Candidate(part, enclosing);
                        index(option.subject(), impact, candidate, condition);
                    }
                }
            }
            if (empty || siblings) {
                if (candidate == null) candidate = new Candidate(part, enclosing);
                structure.add(new Structure(candidate, empty, siblings, condition));
            }
            impact = precedingImpact(part.combinator(), impact);
            enclosing = null;
            part = part.previous();
        }
    }

    private static int precedingImpact(char combinator, int impact) {
        if (combinator != '+' && combinator != '~') return SUBTREE;
        // A sibling chain can reach past the immediate neighbor. Only descend when the
        // right-hand side can target a descendant or a part, not just the sibling itself.
        boolean adjacent = combinator == '+' && (impact & SIBLINGS) == 0;
        boolean tree = (impact & (SUBTREE | OWNER | NEXT_TREE | FOLLOWING_TREE)) != 0;
        if (tree) return adjacent ? NEXT_TREE : FOLLOWING_TREE;
        return adjacent ? NEXT : FOLLOWING;
    }

    void addAll(CssStateIndex other) {
        structure.addAll(other.structure);
        other.buckets.forEach((key, entries) -> buckets.computeIfAbsent(key, k -> new ArrayList<>()).addAll(entries));
    }

    boolean structural() { return !structure.isEmpty(); }

    // Only :empty on the parent and sibling/position tests on direct children can
    // observe eviction. The predecessor itself may be missing from this window.
    boolean readsChildren(UiNode parent, UiNode root) {
        for (int i = 0; i < structure.size(); i++) {
            Structure entry = structure.get(i);
            if (!CssStyleSheet.applies(entry.condition, parent)) continue;
            if (entry.empty && entry.candidate.matches(parent, root)) return true;
            if (!entry.siblings) continue;
            for (int j = 0; j < parent.children.size(); j++) {
                if (entry.candidate.matches(parent.children.get(j), root)) return true;
            }
        }
        return false;
    }

    int impact(UiNode node, UiNode root, int bits) {
        int result = lookup(null, node, root, bits) | lookup(node.cssType(), node, root, bits);
        if (node.cssId() != null) result |= lookup(node.cssId(), node, root, bits);
        for (String name : node.cssClasses()) result |= lookup(name, node, root, bits);
        return node == root ? result & ~SIBLINGS : result;
    }

    private int lookup(String key, UiNode node, UiNode root, int bits) {
        List<Entry> entries = buckets.get(key);
        if (entries == null) return 0;
        int result = 0;
        for (int i = 0; i < entries.size(); i++) {
            Entry entry = entries.get(i);
            if ((entry.candidate.part.required() & bits) != 0 && entry.candidate.matches(node, root)
                    && CssStyleSheet.applies(entry.condition, node)) result |= entry.impact;
        }
        return result;
    }
}
