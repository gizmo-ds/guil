package dev.aika.guil.ui;

import java.util.List;
import java.util.Map;
import java.util.Set;

/** Node-local declarations and mount-scoped caches. No allocation for unstyled nodes. */
final class GcssData {
    static final int HOVER = 1, ACTIVE = 2, FOCUS = 4, FOCUS_VISIBLE = 8, FOCUS_WITHIN = 16,
        DISABLED = 32, ENABLED = 64, CHECKED = 128, PLACEHOLDER_SHOWN = 256,
        VALID = 512, INVALID = 1024, READ_ONLY = 2048, READ_WRITE = 4096, INDETERMINATE = 8192;
    // Dependency bits only; structural tests are evaluated against the tree, not interaction state.
    static final int EMPTY = 16384, POSITION = 32768, FROM_END = 65536;

    String id;
    Map<String, String> attributes = Map.of();
    Set<String> parts = Set.of();
    Map<String, UiStyle> partStyles = Map.of();
    Map<String, GcssTimeline> partEffects;
    Set<UiNode> projections;
    float rootSize = 16;
    boolean logical;
    boolean rtl;
    Set<String> classes = Set.of();
    GcssStyleSheet sheet;
    List<GcssDeclaration> inline = List.of();
    boolean inlineViewport;
    UiStyle base;
    ComputedStyle computed;
    Map<String, StylePart> handles = Map.of();
    Map<String, Map<String, GcssDeclaration>> partRules = Map.of();
    Set<UiNode> realParts;
    Set<String> childParts;
    Scope scope;
    Map<String, GcssProperty<?>> extensions = Map.of();
    GcssVariables variables = GcssVariables.EMPTY;
    Map<String, GcssDeclaration> declarations = Map.of();
    Map<String, GcssDeclaration> placeholder = Map.of();
    boolean inheritsExplicitly;
    Map<GcssDeclaration, GcssDeclaration.Decoded> decoded;

    boolean usesViewport() {
        return inlineViewport || sheet != null && sheet.usesViewport();
    }

    /** Shared down the subtree until another sheet is introduced. */
    static final class Scope {
        final Scope outer;
        final UiNode root;
        final GcssStyleSheet sheet;
        final int states;
        final int partStates;
        final int adjacentDepth;
        final boolean combinators;
        final boolean placeholders;
        final boolean parts;

        int impact(UiNode node, int bits) {
            int result = 0;
            for (Scope s = this; s != null; s = s.outer) result |= s.sheet.stateImpact(node, s.root, bits);
            return result;
        }

        Scope(Scope outer, UiNode root, GcssStyleSheet sheet) {
            this.outer = outer;
            this.root = root;
            this.sheet = sheet;
            states = sheet.states() | (outer == null ? 0 : outer.states);
            partStates = sheet.partStates() | (outer == null ? 0 : outer.partStates);
            adjacentDepth = Math.max(sheet.adjacentDepth(), outer == null ? 0 : outer.adjacentDepth);
            combinators = sheet.combinators() || outer != null && outer.combinators;
            placeholders = sheet.placeholders() || outer != null && outer.placeholders;
            parts = sheet.parts() || outer != null && outer.parts;
        }
    }
}
