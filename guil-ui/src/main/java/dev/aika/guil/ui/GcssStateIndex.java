package dev.aika.guil.ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Reverse index for selectors that depend on interaction state or child lists. */
final class GcssStateIndex {
    static final int LOCAL = 1, OWNER = 2, SUBTREE = 4;
    static final int NEXT = 8, FOLLOWING = 16, NEXT_TREE = 32, FOLLOWING_TREE = 64;
    static final int SIBLINGS = NEXT | FOLLOWING | NEXT_TREE | FOLLOWING_TREE;
    private final Map<String, List<Entry>> buckets = new HashMap<>();
    private final StructureIndex empty = new StructureIndex();
    private final StructureIndex positions = new StructureIndex();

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
    private record Structure(Candidate candidate, Predicate<UiRuntime> condition) {
        boolean matches(UiNode node, UiNode root) {
            return candidate.matches(node, root) && GcssStyleSheet.applies(condition, node);
        }
    }

    private static <T> List<T> bucket(Map<String, List<T>> index, String key) {
        return index.computeIfAbsent(key, ignored -> new ArrayList<>(1));
    }

    void add(GcssSelector selector, Predicate<UiRuntime> condition) {
        if (selector.states() == 0 && !selector.siblings()) return;
        index(selector.subject(), selector.part() == null ? LOCAL : LOCAL | OWNER, null, condition);
    }

    private void index(GcssSelector.Compound part, int impact, Candidate enclosing, Predicate<UiRuntime> condition) {
        while (part != null) {
            Candidate candidate = null;
            if (part.required() != 0) {
                candidate = new Candidate(part, enclosing);
                bucket(buckets, candidate.key()).add(new Entry(candidate, impact, condition));
            }
            boolean testsEmpty = false, siblings = part.combinator() == '+' || part.combinator() == '~';
            for (var test : part.tests()) {
                if (test == GcssSelector.Test.EMPTY) testsEmpty = true;
                else if (test instanceof GcssSelector.PositionTest) siblings = true;
                else if (test instanceof GcssSelector.Alternatives alternatives) {
                    for (var option : alternatives.options()) {
                        if (option.states() == 0 && !option.siblings()) continue;
                        if (candidate == null) candidate = new Candidate(part, enclosing);
                        index(option.subject(), impact, candidate, condition);
                    }
                }
            }
            if (testsEmpty || siblings) {
                if (candidate == null) candidate = new Candidate(part, enclosing);
                Structure rule = new Structure(candidate, condition);
                if (testsEmpty) empty.add(rule);
                if (siblings) positions.add(rule);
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

    void addAll(GcssStateIndex other) {
        other.buckets.forEach((key, entries) -> bucket(buckets, key).addAll(entries));
        empty.addAll(other.empty);
        positions.addAll(other.positions);
    }

    boolean structural() { return !empty.isEmpty() || !positions.isEmpty(); }

    // Only :empty on the parent and sibling/position tests on direct children can
    // observe eviction. The predecessor itself may be missing from this window.
    boolean readsChildren(UiNode parent, UiNode root) {
        if (empty.matches(parent, root)) return true;
        if (positions.buckets == null) {
            Structure rule = positions.single;
            if (rule == null || !GcssStyleSheet.applies(rule.condition, parent)) return false;
            for (int i = 0; i < parent.children.size(); i++) {
                if (rule.candidate.matches(parent.children.get(i), root)) return true;
            }
        } else {
            for (int i = 0; i < parent.children.size(); i++) {
                if (positions.matches(parent.children.get(i), root)) return true;
            }
        }
        return false;
    }

    // A lone selector costs less to match directly than to look up for every child.
    private static final class StructureIndex {
        private Structure single;
        private Map<String, List<Structure>> buckets;

        boolean isEmpty() { return single == null && buckets == null; }

        void add(Structure rule) {
            if (isEmpty()) {
                single = rule;
                return;
            }
            if (buckets == null) {
                buckets = new HashMap<>();
                bucket(buckets, single.candidate.key()).add(single);
                single = null;
            }
            bucket(buckets, rule.candidate.key()).add(rule);
        }

        void addAll(StructureIndex other) {
            if (other.single != null) add(other.single);
            if (other.buckets != null) {
                for (var entries : other.buckets.values()) {
                    for (int i = 0; i < entries.size(); i++) add(entries.get(i));
                }
            }
        }

        boolean matches(UiNode node, UiNode root) {
            if (buckets == null) return single != null && single.matches(node, root);
            if (matches(null, node, root) || matches(node.gcssType(), node, root)) return true;
            if (node.gcssId() != null && matches(node.gcssId(), node, root)) return true;
            if (!node.gcssClasses().isEmpty()) {
                for (String name : node.gcssClasses()) if (matches(name, node, root)) return true;
            }
            return false;
        }

        private boolean matches(String key, UiNode node, UiNode root) {
            List<Structure> entries = buckets.get(key);
            if (entries == null) return false;
            for (int i = 0; i < entries.size(); i++) {
                if (entries.get(i).matches(node, root)) return true;
            }
            return false;
        }
    }

    int impact(UiNode node, UiNode root, int bits) {
        int result = lookup(null, node, root, bits) | lookup(node.gcssType(), node, root, bits);
        if (node.gcssId() != null) result |= lookup(node.gcssId(), node, root, bits);
        for (String name : node.gcssClasses()) result |= lookup(name, node, root, bits);
        return node == root ? result & ~SIBLINGS : result;
    }

    private int lookup(String key, UiNode node, UiNode root, int bits) {
        List<Entry> entries = buckets.get(key);
        if (entries == null) return 0;
        int result = 0;
        for (int i = 0; i < entries.size(); i++) {
            Entry entry = entries.get(i);
            if ((entry.candidate.part.required() & bits) != 0 && entry.candidate.matches(node, root)
                    && GcssStyleSheet.applies(entry.condition, node)) result |= entry.impact;
        }
        return result;
    }
}
