package dev.aika.guil.ui;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Temporary competition. A logical declaration competes with the corresponding physical side. */
final class GcssCascade {
    private static final Map<String, List<String>> SHORTHANDS = Map.of(
        "padding", List.of("padding-top", "padding-right", "padding-bottom", "padding-left"),
        "margin", List.of("margin-top", "margin-right", "margin-bottom", "margin-left"),
        "inset", List.of("top", "right", "bottom", "left"),
        "gap", List.of("row-gap", "column-gap"),
        "overflow", List.of("overflow-x", "overflow-y"));
    int partStates;

    private record Rank(boolean inline, int ids, int classes, int types, int sheet, int rule) {
        boolean wins(Rank other) {
            if (inline != other.inline) return inline;
            if (ids != other.ids) return ids > other.ids;
            if (classes != other.classes) return classes > other.classes;
            if (types != other.types) return types > other.types;
            if (sheet != other.sheet) return sheet > other.sheet;
            return rule >= other.rule;
        }
    }

    private Map<String, Rank> ranks;
    private Map<String, GcssDeclaration> winners;
    private int sheet;
    private boolean inline;
    private boolean logical;
    private final boolean rtl;

    private GcssCascade(boolean rtl) { this.rtl = rtl; }

    static Map<String, GcssDeclaration> match(UiNode node, String pseudo, boolean rtl) {
        return match(node, pseudo, rtl, 0);
    }

    static Map<String, GcssDeclaration> match(UiNode node, String pseudo, boolean rtl, int partStates) {
        GcssCascade cascade = new GcssCascade(rtl);
        cascade.partStates = partStates;
        GcssData.Scope scope = node.gcss.scope;
        UiNode owner = node.partOwner;
        if (pseudo == null && owner != null && owner.gcss != null) {
            cascade.partStates = node.gcssStates();
            for (GcssData.Scope s = owner.gcss.scope; s != null; s = s.outer) {
                if (s.sheet.parts()) s.sheet.match(owner, s.root, cascade, node.partName);
                cascade.sheet--;
            }
        }
        cascade.sheet = 0;
        for (GcssData.Scope s = scope; s != null; s = s.outer) {
            s.sheet.match(node, s.root, cascade, pseudo);
            cascade.sheet--;
        }
        if (pseudo == null && !node.gcss.inline.isEmpty()) {
            cascade.inline = true;
            cascade.offer(node.gcss.inline, 0, 0, 0, 0);
        }
        node.gcss.logical |= cascade.logical;
        return cascade.winners == null ? Map.of() : Map.copyOf(cascade.winners);
    }

    void offer(List<GcssDeclaration> declarations, int ids, int classes, int types, int order) {
        if (declarations.isEmpty()) return;
        if (winners == null) {
            winners = new HashMap<>();
            ranks = new HashMap<>();
        }
        Rank rank = new Rank(inline, ids, classes, types, sheet, order);
        for (GcssDeclaration declaration : declarations) {
            List<String> parts = SHORTHANDS.get(declaration.name());
            if (parts == null) parts = GcssFeatures.longhands(declaration.name());
            if (parts == null) offer(declaration.name(), declaration, rank);
            else for (String part : parts) offer(part, declaration, rank);
        }
    }

    private void offer(String name, GcssDeclaration declaration, Rank rank) {
        if (GcssLayout.logical(name)) {
            logical = true;
            name = GcssLayout.physical(name, rtl);
        }
        GcssDeclaration previous = winners.get(name);
        if (previous != null && (previous.important() != declaration.important()
            ? previous.important() : !rank.wins(ranks.get(name)))) return;
        winners.put(name, declaration);
        ranks.put(name, rank);
    }
}
