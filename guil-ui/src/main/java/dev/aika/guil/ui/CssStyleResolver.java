package dev.aika.guil.ui;

import dev.aika.guil.Direction;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Resolves on mutation. Inherited changes reuse the descendant's matching declarations. */
final class CssStyleResolver {
    static final Set<String> INHERITED = Set.of("color", "direction", "cursor", "visibility", "pointer-events",
        "text-shadow", "text-align", "font-size", "font-weight", "font-style", "font-family", "line-height",
        "letter-spacing", "text-transform", "white-space", "overflow-wrap", "text-decoration-line",
        "text-decoration-color", "text-decoration-style", "text-decoration-thickness");

    private CssStyleResolver() { }

    static void link(UiNode node) {
        if (node.partOwner == null) return;
        CssData owner = node.partOwner.cssData();
        if (owner.realParts == null) owner.realParts = new HashSet<>();
        owner.realParts.add(node);
        for (UiNode p = node.parent; p != null; p = p.parent) if (p == node.partOwner) return;
        if (owner.projections == null) owner.projections = new HashSet<>();
        owner.projections.add(node);
    }

    static void unlink(UiNode node) {
        if (node.partOwner == null || node.partOwner.css == null) return;
        CssData owner = node.partOwner.css;
        if (owner.realParts != null && owner.realParts.remove(node) && owner.realParts.isEmpty()) owner.realParts = null;
        if (owner.projections != null && owner.projections.remove(node) && owner.projections.isEmpty()) owner.projections = null;
    }

    static void mount(UiNode node) {
        CssData data = node.css;
        CssData parent = node.parent == null ? null : node.parent.css;
        CssData.Scope scope = parent == null ? null : parent.scope;
        if (node.parent == null && node.runtime.styleSheet != null) {
            scope = new CssData.Scope(null, node, node.runtime.styleSheet);
        }
        if (data != null && data.sheet != null) scope = new CssData.Scope(scope, node, data.sheet);
        boolean projected = node.partOwner != null && node.partOwner.css != null && node.partOwner.css.base != null;
        if (!projected && scope == null && (parent == null || parent.base == null) && (data == null || data.inline.isEmpty())) {
            if (data != null && data.base != null) detach(node);
            return;
        }
        data = node.cssData();
        if (data.base == null) data.base = node.style;
        data.scope = scope;
        Map<String, CssProperty<?>> inherited = parent == null ? Map.of() : parent.extensions;
        Map<String, CssProperty<?>> properties = inherited;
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

    private static void replaceExtensions(UiNode node, Map<String, CssProperty<?>> next) {
        CssData data = node.css;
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
        CssData data = node.css;
        if (data == null || data.base == null) return;
        UiStyle previous = node.style;
        data.scope = null;
        replaceExtensions(node, Map.of());
        data.computed = null;
        data.childIndex = null;
        data.partRules = Map.of();
        for (StylePart part : data.handles.values()) {
            part.variables = CssVariables.EMPTY;
            part.computed = null;
            part.host = node;
        }
        data.decoded = null;
        data.variables = CssVariables.EMPTY;
        data.declarations = Map.of();
        data.placeholder = Map.of();
        data.inheritsExplicitly = false;
        updateParts(node, Map.of());
        node.useStyle(data.base);
        data.base = null;
        node.onComputedStyleChanged();
        CssEffects.apply(node, previous, node.style);
        if (data.id == null && data.classes.isEmpty() && data.sheet == null && data.inline.isEmpty()
                && data.parts.isEmpty() && data.attributes.isEmpty() && data.realParts == null && data.childParts == null) node.css = null;
    }

    static void refresh(UiNode node) { refresh(node, true); }

    static void refresh(UiNode node, boolean projections) {
        mount(node);
        for (UiNode child : node.children) if (child.runtime != null) refresh(child, projections);
        if (projections) refreshProjections(node);
    }

    private static void refreshProjections(UiNode node) {
        if (node.css != null && node.css.projections != null) {
            for (UiNode projection : node.css.projections) if (projection.runtime == node.runtime) refresh(projection);
        }
    }

    static void inlineChanged(UiNode node) {
        node.css.decoded = null;
        match(node);
        recompute(node);
    }

    static void structureChanged(UiNode node) {
        if (node.css != null) node.css.childIndex = null;
        if (readsChildren(node)) identityChanged(node);
    }

    private static boolean readsChildren(UiNode parent) {
        return parent != null && parent.css != null && parent.css.scope != null && parent.css.scope.siblings
            && (!(parent instanceof CanvasWindow<?> window) || window.needsStructuralRefresh());
    }

    static void identityChanged(UiNode node) {
        if (node.css == null || node.css.scope == null) return;
        CssData.Scope scope = node.css.scope;
        if (scope.siblings && readsChildren(node.parent)) refresh(node.parent);
        else if (scope.combinators || scope.siblings || scope.parts) refresh(node);
        else inlineChanged(node);
    }

    static void stateChanged(UiNode node, int bit) {
        if (node.css == null || node.css.base == null) return;
        CssData.Scope scope = node.css.scope;
        CssData.Scope owner = node.partOwner == null || node.partOwner.css == null ? null : node.partOwner.css.scope;
        boolean projected = owner != null && (owner.partStates & bit) != 0;
        if (!projected && (scope == null || ((scope.states | scope.partStates & (CssData.ENABLED | CssData.DISABLED)) & bit) == 0)) return;
        int impact = 0;
        for (var s = scope; s != null; s = s.outer) impact |= s.sheet.stateImpact(node, s.root, bit);
        if ((impact & CssStateIndex.SUBTREE) != 0) refresh(node);
        else if (projected || (impact & CssStateIndex.LOCAL) != 0
                || !node.css.parts.isEmpty() && (bit & (CssData.ENABLED | CssData.DISABLED)) != 0) {
            refreshLocalState(node, bit, (impact & CssStateIndex.OWNER) != 0);
        }
        if ((impact & CssStateIndex.SIBLINGS) != 0 && node.parent != null) refreshFollowing(node, impact);
    }

    private static void refreshFollowing(UiNode node, int impact) {
        var siblings = node.parent.children;
        int first = CssChildIndex.of(node.parent).index(node) + 1;
        boolean all = (impact & (CssStateIndex.FOLLOWING | CssStateIndex.FOLLOWING_TREE)) != 0;
        int end = all ? siblings.size() : Math.min(first + 1, siblings.size());
        for (int i = first; i < end; i++) {
            UiNode sibling = siblings.get(i);
            if (sibling.runtime == null) continue;
            if ((impact & CssStateIndex.FOLLOWING_TREE) != 0 || i == first && (impact & CssStateIndex.NEXT_TREE) != 0) {
                refresh(sibling);
            } else refreshLocalState(sibling, 0, false);
        }
    }

    private static void refreshLocalState(UiNode node, int bit, boolean ownerState) {
        var previous = node.css.declarations;
        var placeholder = node.css.placeholder;
        match(node);
        boolean painted = !node.css.parts.isEmpty() && (ownerState || (bit & (CssData.ENABLED | CssData.DISABLED)) != 0);
        if (painted) node.css.partRules = Map.of();
        if (painted || !previous.equals(node.css.declarations) || !placeholder.equals(node.css.placeholder)) recompute(node);
        if (ownerState && node.css.realParts != null) {
            for (UiNode target : node.css.realParts) {
                if (target.runtime != node.runtime || target.css == null || target.css.base == null) continue;
                var old = target.css.declarations;
                match(target);
                if (!old.equals(target.css.declarations)) recompute(target);
            }
        }
    }

    private static void match(UiNode node) {
        CssData data = node.css;
        data.logical = false;
        data.rtl = node.isRtl();
        data.declarations = CssCascade.match(node, null, data.rtl);
        data.placeholder = node instanceof TextEditor<?> && data.scope != null && data.scope.placeholders
            ? CssCascade.match(node, "::placeholder", data.rtl) : Map.of();
    }

    static void recompute(UiNode node) {
        CssVariables previous = node.css.variables;
        boolean inheritedChange = compute(node);
        boolean variablesChanged = !previous.equals(node.css.variables);
        for (UiNode child : node.children) {
            if (child.css == null || child.css.base == null) continue;
            if (inheritedChange || child.css.inheritsExplicitly) recompute(child);
            else if (variablesChanged) propagateVariables(child, node.css.variables);
        }
        refreshProjections(node);
    }

    // Pass the shared environment through non-consumers without rebuilding their UiStyle.
    private static void propagateVariables(UiNode node, CssVariables parent) {
        CssData data = node.css;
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
            if (child.css != null && child.css.base != null) propagateVariables(child, parent);
        }
    }

    private static boolean dependsOnVariables(Map<String, CssDeclaration> declarations, CssVariables old, CssVariables next) {
        for (CssDeclaration declaration : declarations.values()) {
            if (declaration.name().startsWith("--")) return true;
            for (String key : declaration.dependencies()) {
                if (!Objects.equals(old.value(key), next.value(key))) return true;
            }
        }
        return false;
    }

    static CssVariables variables(CssVariables parent, Map<String, CssDeclaration> declarations) {
        Map<String, CssDeclaration> local = null;
        for (var entry : declarations.entrySet()) {
            if (!entry.getKey().startsWith("--")) continue;
            if (local == null) local = new HashMap<>();
            local.put(entry.getKey(), entry.getValue());
        }
        return local == null ? parent : CssVariables.derive(parent, local);
    }

    /** Selector-only ancestry. Never mount, mutate layout or schedule effects on these identities. */
    static UiNode inline(UiNode block, UiNode parent, String type) {
        return virtual(block, parent, type, Map.of());
    }

    static UiNode virtual(UiNode block, UiNode parent, String type, Map<String, String> attributes) {
        UiNode element = new UiNode(parent, type);
        CssData data = element.cssData();
        data.attributes = attributes;
        data.base = UiStyle.DEFAULT;
        data.scope = block.css == null ? null : block.css.scope;
        if (parent.css != null) data.extensions = parent.css.extensions;
        data.rootSize = parent.css == null ? 16 : parent.css.rootSize;
        data.rtl = parent.isRtl();
        if (data.scope != null) data.declarations = CssCascade.match(element, null, data.rtl);
        data.variables = variables(parent.css == null ? CssVariables.EMPTY : parent.css.variables, data.declarations);
        element.style = cascade(element, data.base, parent.style, data.declarations, data.variables, true);
        return element;
    }

    static UiStyle inheritedPart(UiNode owner, UiStyle parent) {
        return cascade(owner, UiStyle.DEFAULT, parent, Map.of(), owner.css.variables, true);
    }

    private static boolean compute(UiNode node) {
        CssData data = node.css;
        UiStyle previous = node.style;
        UiNode source = node.parent != null ? node.parent : node.partOwner;
        UiStyle parent = source == null ? UiStyle.DEFAULT : source.style;
        CssData ancestor = source == null ? null : source.css;
        data.variables = variables(ancestor == null ? CssVariables.EMPTY : ancestor.variables, data.declarations);
        data.inheritsExplicitly = false;
        float oldRootSize = data.rootSize;
        data.rootSize = ancestor == null ? 16 : ancestor.rootSize;
        Direction direction = data.base.layoutStyle().direction();
        CssDeclaration dir = data.declarations.get("direction");
        if (dir != null && (dir.important() || !data.base.declares("direction"))) {
            direction = resolve("direction", dir, data.variables, parent, data).layoutStyle().direction();
        }
        boolean rtl = direction != Direction.INHERIT ? direction == Direction.RTL
            : source == null ? node.runtime.inheritedDirection(node) == Direction.RTL : source.isRtl();
        if (data.logical && rtl != data.rtl) data.declarations = CssCascade.match(node, null, rtl);
        data.rtl = rtl;
        UiStyle next = cascade(node, data.base, parent, data.declarations, data.variables, false);
        CssDeclaration color = data.placeholder.get("color");
        if (color != null && (color.important() || !data.base.declares("placeholder-color"))) {
            CssVariables vars = variables(data.variables, data.placeholder);
            Integer hint = resolve("color", color, vars, next, data).textColor();
            next = next.toBuilder().placeholderColor(hint).build();
        }
        if (source == null) data.rootSize = fontSize(next);
        data.computed = null;
        node.useStyle(next);
        if (!data.parts.isEmpty()) {
            node.preparePartHosts();
            Map<String, UiStyle> parts = new HashMap<>();
            Map<String, Map<String, CssDeclaration>> rules = new HashMap<>();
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
        CssEffects.apply(node, previous, next);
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

    private static CssUnits.Context units(UiNode node, float size) {
        UiRect viewport = node.runtime == null ? UiRect.EMPTY : node.runtime.viewport();
        return new CssUnits.Context(size, node.css.rootSize, size / 2, viewport.width(), viewport.height(), node.css.rtl);
    }

    private static UiStyle cascade(UiNode node, UiStyle base, UiStyle parent, Map<String, CssDeclaration> declarations,
                                   CssVariables vars, boolean part) {
        CssData data = node.css;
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
        CssDeclaration font = declarations.get("font-size");
        if (font != null && (font.important() || !base.declares("font-size"))) {
            try (var ignored = CssUnits.enter(units(node, fontSize(parent)))) {
                UiStyle value = resolve("font-size", font, vars, parent, data);
                em = fontSize(value);
                value.copyProperty("font-size", result);
            }
        }
        if (!part && node.parent == null && node.partOwner == null) data.rootSize = em;
        try (var ignored = CssUnits.enter(units(node, em))) {
            for (var entry : declarations.entrySet()) {
                String name = entry.getKey();
                CssDeclaration declaration = entry.getValue();
                if (name.startsWith("--") || name.equals("font-size") || !declaration.important() && base.declares(name)) continue;
                UiStyle value = resolve(name, declaration, vars, parent, data);
                CssProperty<?> property = declaration.property();
                if (property != null && value.property(name, Object.class) == null) result.property(name, property.initial());
                else value.copyProperty(name, result);
            }
            return CssBox.computed(result.build());
        }
    }

    private static Map<String, CssDeclaration> partRules(UiNode node, String key, StylePart part) {
        UiNode host = part == null ? node : part.host;
        int states = part == null ? node.cssStates() & (CssData.ENABLED | CssData.DISABLED) : part.states();
        return CssCascade.match(host, part == null ? key : part.name, node.css.rtl, states);
    }

    private static UiStyle resolvePart(UiNode node, StylePart part, Map<String, CssDeclaration> winners) {
        UiNode host = part == null ? node : part.host;
        CssVariables vars = variables(host.css.variables, winners);
        if (part != null) {
            part.computed = null;
            part.variables = vars;
        }
        return winners.isEmpty() ? UiStyle.DEFAULT : cascade(node, UiStyle.DEFAULT, host.style, winners, vars, true);
    }

    static void partChanged(StylePart part) {
        UiNode node = part.owner();
        CssData data = node.css;
        var winners = partRules(node, part.key, part);
        if (winners.equals(data.partRules.get(part.key))) return;
        data.partRules.put(part.key, winners);
        UiStyle before = part.style();
        UiStyle after = resolvePart(node, part, winners);
        if (after == UiStyle.DEFAULT) data.partStyles.remove(part.key);
        else data.partStyles.put(part.key, after);
        invalidatePart(node, before, after);
        CssEffects.updateParts(node, data);
    }

    private static boolean invalidatePart(UiNode node, UiStyle before, UiStyle after) {
        boolean layout = !before.layoutStyle().equals(after.layoutStyle()) || CssTypography.changed(before, after);
        if (!layout) for (var p : node.css.extensions.values()) {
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
        CssData data = node.css;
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

    private static UiStyle resolve(String name, CssDeclaration declaration, CssVariables vars, UiStyle parent, CssData data) {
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
