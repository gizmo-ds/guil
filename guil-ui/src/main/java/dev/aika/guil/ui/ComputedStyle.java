package dev.aika.guil.ui;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Immutable cascade snapshot. Query canonical longhand names, not shorthands. */
public final class ComputedStyle {
    public enum Origin { NONE, COMPONENT_DEFAULT, STYLESHEET, INLINE, JAVA }
    public enum Source { INITIAL, INHERITED, SPECIFIED }

    private final UiStyle values, base, defaults, parent;
    private final Map<String, GcssDeclaration> declarations;
    private final List<GcssDeclaration> inline;
    private final Map<String, GcssProperty<?>> extensions;
    private final Map<String, String> keywords;
    private final GcssVariables variables;

    ComputedStyle(UiNode node, StylePart part) {
        GcssData data = node.gcss;
        UiNode ancestor = part != null ? part.host : node.parent != null ? node.parent : node.partOwner;
        parent = ancestor == null ? null : ancestor.style;
        base = part == null ? node.baseStyle() : UiStyle.DEFAULT;
        defaults = part == null ? node.componentDefaults : null;
        inline = data == null || part != null ? List.of() : data.inline;
        declarations = data == null ? Map.of() : part == null ? data.declarations : data.partRules.getOrDefault(part.key, Map.of());
        variables = part != null ? part.variables : data == null ? GcssVariables.EMPTY : data.variables;
        values = part == null ? node.style : part.inheritedValues();
        extensions = data == null ? Map.of() : data.extensions;
        Map<String, String> resolved = null;
        for (var entry : declarations.entrySet()) {
            GcssDeclaration declaration = entry.getValue();
            if (!declaration.dynamic()) continue;
            var decoded = data.decoded == null ? null : data.decoded.get(declaration);
            if (decoded != null && decoded.keyword() != null) {
                if (resolved == null) resolved = new HashMap<>();
                resolved.put(entry.getKey(), decoded.keyword());
            }
        }
        keywords = resolved == null ? Map.of() : resolved;
    }

    public UiStyle values() { return values; }
    public String variable(String name) { return variables.value(name); }

    @SuppressWarnings("unchecked")
    public <T> T get(GcssProperty<T> property) {
        GcssProperty<?> registered = extensions.get(property.name());
        if (registered != null && registered != property) throw new IllegalArgumentException("Different property definition: " + property.name());
        Object value = values.property(property.name(), Object.class);
        return value == null ? property.initial() : (T) value;
    }

    public Origin origin(String name) {
        GcssDeclaration declaration = declarations.get(name);
        if (base.declares(name) && (declaration == null || !declaration.important())) return Origin.JAVA;
        if (declaration != null) return inline.contains(declaration) ? Origin.INLINE : Origin.STYLESHEET;
        if (defaults != null && defaults.declares(name) && !inherited(name)) return Origin.COMPONENT_DEFAULT;
        return Origin.NONE;
    }

    public boolean specified(String name) {
        return declarations.containsKey(name) || base.declares(name);
    }

    private boolean inherited(String name) {
        if (parent == null) return false;
        if (name.startsWith("--")) return variables.value(name) != null;
        if (name.equals("direction") && base.layoutStyle().direction() != dev.aika.guil.Direction.INHERIT) return false;
        return GcssStyleResolver.INHERITED.contains(name) && parent.declares(name)
            || extensions.containsKey(name) && extensions.get(name).inherited() && parent.property(name, Object.class) != null;
    }

    public Source source(String name) {
        Origin origin = origin(name);
        if (origin == Origin.NONE) return inherited(name) ? Source.INHERITED : Source.INITIAL;
        if (origin == Origin.JAVA || origin == Origin.COMPONENT_DEFAULT) return Source.SPECIFIED;
        GcssDeclaration declaration = declarations.get(name);
        String keyword = declaration.dynamic() ? keywords.get(name) : declaration.keyword(variables);
        if (keyword == null) return Source.SPECIFIED;
        boolean inherits = name.startsWith("--") || GcssStyleResolver.INHERITED.contains(name)
            || declaration.property() != null && declaration.property().inherited();
        return parent != null && (keyword.equals("inherit") || keyword.equals("unset") && inherits)
            ? Source.INHERITED : Source.INITIAL;
    }

    public boolean sameValues(ComputedStyle other) { return values.sameValues(other.values); }

    /** Box and registered layout extensions; text engines additionally compare their font metrics. */
    public boolean layoutDiffers(ComputedStyle other) {
        return !values.layoutStyle().equals(other.values.layoutStyle()) || extensionChanged(other)
            || extensions != other.extensions && other.extensionChanged(this);
    }

    private boolean extensionChanged(ComputedStyle other) {
        for (var p : extensions.values()) {
            if (p.affectsLayout() && !Objects.equals(values.property(p.name(), Object.class),
                other.values.property(p.name(), Object.class))) return true;
        }
        return false;
    }
}
