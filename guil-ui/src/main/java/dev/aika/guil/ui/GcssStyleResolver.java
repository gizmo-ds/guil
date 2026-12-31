package dev.aika.guil.ui;

import dev.aika.guil.Direction;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Resolves on mutation. Inherited changes reuse the descendant's matching declarations. */
final class GcssStyleResolver {
    static final Set<String> INHERITED = Set.of("color", "direction", "cursor", "visibility", "pointer-events",
        "text-shadow", "text-align", "font-size", "font-weight", "font-style", "font-family", "line-height",
        "letter-spacing", "text-transform", "white-space", "overflow-wrap", "text-decoration-line",
        "text-decoration-color", "text-decoration-style", "text-decoration-thickness");

    private GcssStyleResolver() { }

    static void link(UiNode node) {
        if (node.partOwner == null) return;
        GcssData owner = node.partOwner.gcssData();
        if (owner.realParts == null) owner.realParts = new HashSet<>();
        owner.realParts.add(node);
        for (UiNode p = node.parent; p != null; p = p.parent) if (p == node.partOwner) return;
        if (owner.projections == null) owner.projections = new HashSet<>();
        owner.projections.add(node);
    }

    static void unlink(UiNode node) {
        if (node.partOwner == null || node.partOwner.gcss == null) return;
        GcssData owner = node.partOwner.gcss;
        if (owner.realParts != null && owner.realParts.remove(node) && owner.realParts.isEmpty()) owner.realParts = null;
        if (owner.projections != null && owner.projections.remove(node) && owner.projections.isEmpty()) owner.projections = null;
    }

    static void mount(UiNode node) {
        GcssData data = node.gcss;
        GcssData parent = node.parent == null ? null : node.parent.gcss;
        GcssData.Scope scope = parent == null ? null : parent.scope;
        if (node.parent == null && node.runtime.styleSheet != null) {
            scope = new GcssData.Scope(null, node, node.runtime.styleSheet);
        }
        if (data != null && data.sheet != null) scope = new GcssData.Scope(scope, node, data.sheet);
        boolean projected = node.partOwner != null && node.partOwner.gcss != null && node.partOwner.gcss.base != null;
        if (!projected && scope == null && (parent == null || parent.base == null) && (data == null || data.inline.isEmpty())) {
            if (data != null && data.base != null) detach(node);
            return;
        }
        data = node.gcssData();
        if (data.base == null) data.base = node.style;
        data.scope = scope;
        Map<String, GcssProperty<?>> inherited = parent == null ? Map.of() : parent.extensions;
        Map<String, GcssProperty<?>> properties = inherited;
        for (var s = scope; s != null && s.root == node; s = s.outer) {
            for (var property : s.sheet.properties()) {
                if (properties == inherited) properties = new HashMap<>(inherited);
                properties.putIfAbsent(property.name(), property);
            }
        }
        for (var declaration : data.inline) {
            var property = declaration.property();
            if (property == null || properties.get(property.name()) == property) continue;
            if (properties == inherited) properties = new HashMap<>(inherited);
            properties.put(property.name(), property);
        }
        replaceExtensions(node, properties);
        data.partRules = Map.of();
        data.decoded = null;
        match(node);
        compute(node);
    }

    private static void replaceExtensions(UiNode node, Map<String, GcssProperty<?>> next) {
        GcssData data = node.gcss;
        if (data.extensions == next) return;
        for (var previous : data.extensions.values()) {
            if (previous.affectsLayout() && next.get(previous.name()) != previous) {
                node.layout.invalidateMeasure();
                node.markDirty();
                break;
            }
        }
        data.extensions = next;
    }

    static void detach(UiNode node) {
        GcssData data = node.gcss;
        if (data == null || data.base == null) return;
        UiStyle previous = node.style;
        data.scope = null;
        replaceExtensions(node, Map.of());
        data.computed = null;
        data.partRules = Map.of();
        for (StylePart part : data.handles.values()) {
            part.variables = GcssVariables.EMPTY;
            part.computed = null;
            part.host = node;
        }
        data.decoded = null;
        data.variables = GcssVariables.EMPTY;
        data.declarations = Map.of();
        data.placeholder = Map.of();
        data.inheritsExplicitly = false;
        updateParts(node, Map.of());
        node.useStyle(data.base);
        data.base = null;
        node.onComputedStyleChanged();
        GcssEffects.apply(node, previous, node.style);
        if (data.id == null && data.classes.isEmpty() && data.sheet == null && data.inline.isEmpty()
                && data.parts.isEmpty() && data.attributes.isEmpty() && data.realParts == null && data.childParts == null) node.gcss = null;
    }

    static void refresh(UiNode node) { refresh(node, true); }

    static void refresh(UiNode node, boolean projections) {
        mount(node);
        for (UiNode child : node.children) if (child.runtime != null) refresh(child, projections);
        if (projections) refreshProjections(node);
    }

    private static void refreshProjections(UiNode node) {
        if (node.gcss != null && node.gcss.projections != null) {
            for (UiNode projection : node.gcss.projections) if (projection.runtime == node.runtime) refresh(projection);
        }
    }

    static void inlineChanged(UiNode node) {
        node.gcss.decoded = null;
        match(node);
        recompute(node);
    }

    static void structureChanged(UiNode parent, int previousSize, int from) {
        GcssData.Scope scope = parent.gcss == null ? null : parent.gcss.scope;
        if (scope == null) return;
        int empty = (previousSize == 0) != parent.children.isEmpty() ? scope.impact(parent, GcssData.EMPTY) : 0;
        if (empty != 0) {
            refresh(parent);
            if ((empty & GcssStateIndex.NEXT) != 0) refreshAdjacent(parent);
        } else if ((scope.states & GcssData.POSITION) != 0) {
            if (parent instanceof CanvasWindow<?> window && window.selecting) return;
            // Include the old or new last child. Earlier siblings only change their reverse position.
            int start = Math.max(0, from - 1);
            int first = (scope.states & GcssData.FROM_END) != 0 ? 0 : start;
            for (int i = first; i < parent.children.size(); i++) {
                UiNode child = parent.children.get(i);
                // A reverse position may also affect the next sibling via '+'.
                int bits = i < start && scope.adjacentDepth == 0 ? GcssData.FROM_END : GcssData.POSITION;
                if (child.runtime != null && scope.impact(child, bits) != 0) refresh(child);
            }
        }
    }

    static void identityChanged(UiNode node) {
        if (node.gcss == null || node.gcss.scope == null) return;
        GcssData.Scope scope = node.gcss.scope;
        if (node.parent instanceof CanvasWindow<?> && (scope.states & GcssData.POSITION) != 0) node.runtime.markBoundsDirty();
        if (scope.combinators || scope.parts) refresh(node);
        else inlineChanged(node);
        if (scope.adjacentDepth != 0) refreshAdjacent(node);
    }

    private static void refreshAdjacent(UiNode node) {
        UiNode parent = node.parent;
        if (node.childPosition == 0 || parent == null || parent.gcss == null) return;
        var scope = parent.gcss.scope;
        if (scope == null) return;
        int end = Math.min(parent.children.size(), node.childPosition + scope.adjacentDepth);
        for (int i = node.childPosition; i < end; i++) {
            UiNode next = parent.children.get(i);
            if (next.runtime == null || scope.impact(next, GcssData.POSITION) == 0) break;
            refresh(next);
        }
    }

    static void stateChanged(UiNode node, int bit) {
        if (node.gcss == null || node.gcss.base == null) return;
        GcssData.Scope scope = node.gcss.scope;
        GcssData.Scope owner = node.partOwner == null || node.partOwner.gcss == null ? null : node.partOwner.gcss.scope;
        boolean projected = owner != null && (owner.partStates & bit) != 0;
        if (!projected && (scope == null || ((scope.states | scope.partStates & (GcssData.ENABLED | GcssData.DISABLED)) & bit) == 0)) return;
        int impact = scope == null ? 0 : scope.impact(node, bit);
        if ((impact & GcssStateIndex.SUBTREE) != 0) refresh(node);
        else if (projected || (impact & GcssStateIndex.LOCAL) != 0
                || !node.gcss.parts.isEmpty() && (bit & (GcssData.ENABLED | GcssData.DISABLED)) != 0) {
            refreshLocalState(node, bit, (impact & GcssStateIndex.OWNER) != 0);
        }
        if ((impact & GcssStateIndex.NEXT) != 0) refreshAdjacent(node);
    }

    private static void refreshLocalState(UiNode node, int bit, boolean ownerState) {
        var previous = node.gcss.declarations;
        var placeholder = node.gcss.placeholder;
        match(node);
        boolean painted = !node.gcss.parts.isEmpty() && (ownerState || (bit & (GcssData.ENABLED | GcssData.DISABLED)) != 0);
        if (painted) node.gcss.partRules = Map.of();
        if (painted || !previous.equals(node.gcss.declarations) || !placeholder.equals(node.gcss.placeholder)) recompute(node);
        if (ownerState && node.gcss.realParts != null) {
            for (UiNode target : node.gcss.realParts) {
                if (target.runtime != node.runtime || target.gcss == null || target.gcss.base == null) continue;
                var old = target.gcss.declarations;
                match(target);
                if (!old.equals(target.gcss.declarations)) recompute(target);
            }
        }
    }

    private static void match(UiNode node) {
        GcssData data = node.gcss;
        data.logical = false;
        data.rtl = node.isRtl();
        data.declarations = GcssCascade.match(node, null, data.rtl);
        data.placeholder = data.scope != null && data.scope.placeholders && node.supportsPlaceholder()
            ? GcssCascade.match(node, "::placeholder", data.rtl) : Map.of();
    }

    static void recompute(UiNode node) {
        GcssVariables previous = node.gcss.variables;
        boolean inheritedChange = compute(node);
        boolean variablesChanged = !previous.equals(node.gcss.variables);
        for (UiNode child : node.children) {
            if (child.gcss == null || child.gcss.base == null) continue;
            if (inheritedChange || child.gcss.inheritsExplicitly) recompute(child);
            else if (variablesChanged) propagateVariables(child, node.gcss.variables);
        }
        refreshProjections(node);
    }

    // Pass the shared environment through non-consumers without rebuilding their UiStyle.
    private static void propagateVariables(UiNode node, GcssVariables parent) {
        GcssData data = node.gcss;
        if (!data.parts.isEmpty() || node.hasInlineContent() || data.projections != null
                || dependsOnVariables(data.declarations, data.variables, parent)
                || dependsOnVariables(data.placeholder, data.variables, parent)) {
            recompute(node);
            return;
        }
        if (parent.equals(data.variables)) return;
        data.variables = parent;
        data.computed = null;
        for (UiNode child : node.children) {
            if (child.gcss != null && child.gcss.base != null) propagateVariables(child, parent);
        }
    }

    private static boolean dependsOnVariables(Map<String, GcssDeclaration> declarations, GcssVariables old, GcssVariables next) {
        for (GcssDeclaration declaration : declarations.values()) {
            if (declaration.name().startsWith("--")) return true;
            for (String key : declaration.dependencies()) {
                if (!Objects.equals(old.value(key), next.value(key))) return true;
            }
        }
        return false;
    }

    static GcssVariables variables(GcssVariables parent, Map<String, GcssDeclaration> declarations) {
        Map<String, GcssDeclaration> local = null;
        for (var entry : declarations.entrySet()) {
            if (!entry.getKey().startsWith("--")) continue;
            if (local == null) local = new HashMap<>();
            local.put(entry.getKey(), entry.getValue());
        }
        return local == null ? parent : GcssVariables.derive(parent, local);
    }

    /** Selector-only ancestry. Never mount, mutate layout or schedule effects on these identities. */
    static UiNode inline(UiNode block, UiNode parent, String type) {
        return virtual(block, parent, type, Map.of());
    }

    static UiNode virtual(UiNode block, UiNode parent, String type, Map<String, String> attributes) {
        UiNode element = new UiNode(parent, type);
        GcssData data = element.gcssData();
        data.attributes = attributes;
        data.base = UiStyle.DEFAULT;
        data.scope = block.gcss == null ? null : block.gcss.scope;
        if (parent.gcss != null) data.extensions = parent.gcss.extensions;
        data.rootSize = parent.gcss == null ? 16 : parent.gcss.rootSize;
        data.rtl = parent.isRtl();
        if (data.scope != null) data.declarations = GcssCascade.match(element, null, data.rtl);
        data.variables = variables(parent.gcss == null ? GcssVariables.EMPTY : parent.gcss.variables, data.declarations);
        element.style = cascade(element, data.base, parent.style, data.declarations, data.variables, true);
        return element;
    }

    static UiStyle inheritedPart(UiNode owner, UiStyle parent) {
        return cascade(owner, UiStyle.DEFAULT, parent, Map.of(), owner.gcss.variables, true);
    }

    private static boolean compute(UiNode node) {
        GcssData data = node.gcss;
        UiStyle previous = node.style;
        UiNode source = node.parent != null ? node.parent : node.partOwner;
        UiStyle parent = source == null ? UiStyle.DEFAULT : source.style;
        GcssData ancestor = source == null ? null : source.gcss;
        data.variables = variables(ancestor == null ? GcssVariables.EMPTY : ancestor.variables, data.declarations);
        data.inheritsExplicitly = false;
        float oldRootSize = data.rootSize;
        data.rootSize = ancestor == null ? 16 : ancestor.rootSize;
        Direction direction = data.base.layoutStyle().direction();
        GcssDeclaration dir = data.declarations.get("direction");
        if (dir != null && (dir.important() || !data.base.declares("direction"))) {
            direction = resolve("direction", dir, data.variables, parent, data).layoutStyle().direction();
        }
        boolean rtl = direction != Direction.INHERIT ? direction == Direction.RTL
            : source == null ? node.runtime.inheritedDirection(node) == Direction.RTL : source.isRtl();
        if (data.logical && rtl != data.rtl) data.declarations = GcssCascade.match(node, null, rtl);
        data.rtl = rtl;
        UiStyle next = cascade(node, data.base, parent, data.declarations, data.variables, false);
        GcssDeclaration color = data.placeholder.get("color");
        if (color != null && (color.important() || !data.base.declares("placeholder-color"))) {
            GcssVariables vars = variables(data.variables, data.placeholder);
            Integer hint = resolve("color", color, vars, next, data).textColor();
            next = next.toBuilder().placeholderColor(hint).build();
        }
        if (source == null) data.rootSize = fontSize(next);
        data.computed = null;
        node.useStyle(next);
        if (!data.parts.isEmpty()) {
            node.preparePartHosts();
            Map<String, UiStyle> parts = new HashMap<>();
            Map<String, Map<String, GcssDeclaration>> rules = new HashMap<>();
            for (String key : data.parts) {
                StylePart handle = data.handles.get(key);
                UiNode host = handle == null ? node : handle.host;
                var winners = data.partRules.get(key);
                if (winners == null || host != node) winners = partRules(node, key, handle);
                rules.put(key, winners);
                UiStyle style = resolvePart(node, handle, winners);
                if (style != UiStyle.DEFAULT) parts.put(key, style);
            }
            data.partRules = rules;
            updateParts(node, parts);
        }
        node.onComputedStyleChanged();
        GcssEffects.apply(node, previous, next);
        boolean changed = oldRootSize != data.rootSize || inheritedChanged(previous, next);
        for (var property : data.extensions.values()) {
            String name = property.name();
            if (Objects.equals(previous.property(name, Object.class), next.property(name, Object.class))) continue;
            if (property.affectsLayout()) {
                node.layout.invalidateMeasure();
                node.markDirty();
            }
            if (property.inherited()) changed = true;
        }
        return changed;
    }

    private static float fontSize(UiStyle style) {
        Float size = style.property("font-size", Float.class);
        return size == null ? 16 : size;
    }

    private static GcssUnits.Context units(UiNode node, float size) {
        UiRect viewport = node.runtime == null ? UiRect.EMPTY : node.runtime.viewport();
        return new GcssUnits.Context(size, node.gcss.rootSize, size / 2, viewport.width(), viewport.height(), node.gcss.rtl);
    }

    private static UiStyle cascade(UiNode node, UiStyle base, UiStyle parent, Map<String, GcssDeclaration> declarations,
                                   GcssVariables vars, boolean part) {
        GcssData data = node.gcss;
        if (declarations.isEmpty() && parent == UiStyle.DEFAULT && data.extensions.isEmpty()) return base;
        UiStyle.Builder result = base.toBuilder();
        for (String name : INHERITED) {
            if (name.equals("direction") && base.layoutStyle().direction() != Direction.INHERIT) continue;
            if (!base.declares(name) && !declarations.containsKey(name) && parent.declares(name)) parent.copyProperty(name, result);
        }
        for (var property : data.extensions.values()) {
            String name = property.name();
            if (base.declares(name) || declarations.containsKey(name)) continue;
            Object inherited = property.inherited() ? parent.property(name, Object.class) : null;
            result.property(name, inherited != null ? inherited : property.initial());
        }
        float em = base.declares("font-size") ? fontSize(base) : fontSize(parent);
        GcssDeclaration font = declarations.get("font-size");
        if (font != null && (font.important() || !base.declares("font-size"))) {
            try (var ignored = GcssUnits.enter(units(node, fontSize(parent)))) {
                UiStyle value = resolve("font-size", font, vars, parent, data);
                em = fontSize(value);
                value.copyProperty("font-size", result);
            }
        }
        if (!part && node.parent == null && node.partOwner == null) data.rootSize = em;
        try (var ignored = GcssUnits.enter(units(node, em))) {
            for (var entry : declarations.entrySet()) {
                String name = entry.getKey();
                GcssDeclaration declaration = entry.getValue();
                if (name.startsWith("--") || name.equals("font-size") || !declaration.important() && base.declares(name)) continue;
                UiStyle value = resolve(name, declaration, vars, parent, data);
                GcssProperty<?> property = declaration.property();
                if (property != null && value.property(name, Object.class) == null) result.property(name, property.initial());
                else value.copyProperty(name, result);
            }
            return GcssBox.computed(result.build());
        }
    }

    private static Map<String, GcssDeclaration> partRules(UiNode node, String key, StylePart part) {
        UiNode host = part == null ? node : part.host;
        int states = part == null ? node.gcssStates() & (GcssData.ENABLED | GcssData.DISABLED) : part.states();
        return GcssCascade.match(host, part == null ? key : part.name, node.gcss.rtl, states);
    }

    private static UiStyle resolvePart(UiNode node, StylePart part, Map<String, GcssDeclaration> winners) {
        UiNode host = part == null ? node : part.host;
        GcssVariables vars = variables(host.gcss.variables, winners);
        if (part != null) {
            part.computed = null;
            part.variables = vars;
        }
        return winners.isEmpty() ? UiStyle.DEFAULT : cascade(node, UiStyle.DEFAULT, host.style, winners, vars, true);
    }

    static void partChanged(StylePart part) {
        UiNode node = part.owner();
        GcssData data = node.gcss;
        var winners = partRules(node, part.key, part);
        if (winners.equals(data.partRules.get(part.key))) return;
        data.partRules.put(part.key, winners);
        UiStyle before = part.style();
        UiStyle after = resolvePart(node, part, winners);
        if (after == UiStyle.DEFAULT) data.partStyles.remove(part.key);
        else data.partStyles.put(part.key, after);
        invalidatePart(node, before, after);
        GcssEffects.updateParts(node, data);
    }

    private static boolean invalidatePart(UiNode node, UiStyle before, UiStyle after) {
        boolean layout = !before.layoutStyle().equals(after.layoutStyle()) || GcssTypography.changed(before, after);
        if (!layout) for (var p : node.gcss.extensions.values()) {
            if (p.affectsLayout() && !Objects.equals(before.property(p.name(), Object.class), after.property(p.name(), Object.class))) {
                layout = true;
                break;
            }
        }
        if (layout) {
            node.onInvalidateTextMetrics();
            node.layout.invalidateMeasure();
            node.markDirty();
        }
        return layout;
    }

    private static void updateParts(UiNode node, Map<String, UiStyle> parts) {
        GcssData data = node.gcss;
        Map<String, UiStyle> previous = data.partStyles;
        data.partStyles = parts;
        if (previous.isEmpty() && parts.isEmpty()) return;
        for (String name : data.parts) {
            UiStyle before = previous.getOrDefault(name, UiStyle.DEFAULT);
            UiStyle after = parts.getOrDefault(name, UiStyle.DEFAULT);
            if (invalidatePart(node, before, after)) break;
        }
    }

    private static boolean inheritedChanged(UiStyle previous, UiStyle next) {
        if (!Objects.equals(previous.textColor(), next.textColor()) || !Objects.equals(previous.textShadow(), next.textShadow())
            || previous.layoutStyle().direction() != next.layoutStyle().direction()
            || previous.declares("color") != next.declares("color")
            || previous.declares("text-shadow") != next.declares("text-shadow")
            || previous.layoutStyle().textAlign() != next.layoutStyle().textAlign()) return true;
        for (String key : INHERITED) {
            if (!Objects.equals(previous.property(key, Object.class), next.property(key, Object.class))) return true;
        }
        return false;
    }

    private static UiStyle resolve(String name, GcssDeclaration declaration, GcssVariables vars, UiStyle parent, GcssData data) {
        String keyword;
        if (declaration.dynamic()) {
            if (data.decoded == null) data.decoded = new HashMap<>();
            var decoded = declaration.decode(vars, data.decoded.get(declaration));
            data.decoded.put(declaration, decoded);
            if (decoded.value() != null) return decoded.value();
            keyword = decoded.keyword();
        } else {
            keyword = declaration.keyword(vars);
            if (keyword == null) return declaration.value(vars);
        }
        boolean inherited = declaration.property() != null ? declaration.property().inherited() : INHERITED.contains(name);
        if (keyword.equals("inherit")) {
            if (!inherited) data.inheritsExplicitly = true;
            return parent;
        }
        return keyword.equals("unset") && inherited ? parent : UiStyle.DEFAULT;
    }
}
