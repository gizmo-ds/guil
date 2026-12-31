package dev.aika.guil.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** An immutable declaration in source order. Variable and context-dependent values resolve during cascade. */
public final class GcssDeclaration {
    private final String name;
    private final boolean important;
    private final boolean viewport;
    private final GcssProperty<?> property;
    private final String keyword;
    private final UiStyle literal;
    private final Expression expression;
    private final List<String> dependencies;

    GcssDeclaration(String name, boolean important, GcssProperty<?> property, Expression value) {
        this.name = name;
        this.important = important;
        this.property = property;
        boolean variable = name.startsWith("--");
        boolean references = !value.references.isEmpty();
        keyword = references ? null : wideKeyword(value.tail);
        // Validate literal syntax now, even when the used units or writing direction vary by node.
        UiStyle parsed = variable || references || keyword != null ? null : GcssParser.decode(name, property, value.tail);
        boolean contextual = parsed != null && property == null && GcssUnits.contextual(name, value.tail);
        literal = contextual ? null : parsed;
        expression = variable || references || contextual ? value : null;
        viewport = expression != null && expression.usesViewport();
        if (references) {
            List<String> names = new ArrayList<>();
            value.collectNames(names);
            dependencies = List.copyOf(names);
        } else {
            dependencies = List.of();
        }
    }

    /** Property names are lower-case except for case-sensitive GCSS variables. */
    public String name() { return name; }
    public boolean important() { return important; }
    /** The registered extension, or null for a built-in property or GCSS variable. */
    public GcssProperty<?> property() { return property; }

    static boolean usesViewport(List<GcssDeclaration> declarations) {
        for (var declaration : declarations) if (declaration.viewport) return true;
        return false;
    }

    boolean dynamic() { return expression != null && !name.startsWith("--"); }
    List<String> dependencies() { return dependencies; }
    String variableValue(Map<String, String> values) { return expression.resolve(values); }

    String keyword(GcssVariables vars) {
        if (!dynamic()) return keyword;
        return wideKeyword(vars.resolve(expression));
    }

    UiStyle value(GcssVariables vars) {
        if (!dynamic()) return literal;
        return decode(vars, null).value();
    }

    // A shorthand may win several longhands. Decode it once, and reuse that result across
    // state changes while the substituted tokens are unchanged. Never cache on the shared sheet.
    record Decoded(String tokens, String keyword, UiStyle value) { }

    Decoded decode(GcssVariables vars, Decoded previous) {
        String tokens = vars.resolve(expression);
        if (previous != null && java.util.Objects.equals(previous.tokens(), tokens)
            && (tokens == null || property != null || !GcssUnits.contextual(name, tokens))) return previous;
        String wide = wideKeyword(tokens);
        if (wide != null) return new Decoded(tokens, wide, null);
        if (tokens != null && !tokens.isEmpty()) {
            try {
                return new Decoded(tokens, null, GcssParser.decode(name, property, tokens));
            } catch (IllegalArgumentException invalid) {
                // An invalid substitution unsets the winning declaration.
            }
        }
        return new Decoded(tokens, "unset", null);
    }

    private String wideKeyword(String value) {
        if (name.equals("color") && "currentcolor".equalsIgnoreCase(value)) return "inherit";
        if ("inherit".equalsIgnoreCase(value)) return "inherit";
        if ("initial".equalsIgnoreCase(value)) return "initial";
        if ("unset".equalsIgnoreCase(value)) return "unset";
        return null;
    }

    record Reference(String prefix, String name, Expression fallback) {
        String resolve(Map<String, String> values) {
            String value = values.get(name);
            return value != null || fallback == null ? value : fallback.resolve(values);
        }
    }

    /** Alternating literal spans and references. A null result is invalid; an empty fallback is valid. */
    record Expression(List<Reference> references, String tail) {
        // Bound output, not dependency-chain length: repeated substitutions can grow exponentially.
        private static final int MAX_EXPANSION = 1 << 20;

        boolean usesViewport() {
            if (GcssUnits.usesViewport(tail)) return true;
            for (Reference ref : references) {
                if (GcssUnits.usesViewport(ref.prefix) || ref.fallback != null && ref.fallback.usesViewport()) return true;
            }
            return false;
        }

        void collectNames(List<String> names) {
            for (Reference ref : references) {
                names.add(ref.name);
                if (ref.fallback != null) ref.fallback.collectNames(names);
            }
        }

        String resolve(Map<String, String> values) {
            if (references.isEmpty()) return tail;
            if (references.size() == 1 && tail.isBlank() && references.get(0).prefix.isBlank()) {
                return references.get(0).resolve(values);
            }
            StringBuilder result = new StringBuilder();
            for (Reference ref : references) {
                String value = ref.resolve(values);
                if (value == null || !append(result, ref.prefix) || !append(result, value)) return null;
            }
            return append(result, tail) ? result.toString().strip() : null;
        }

        private static boolean append(StringBuilder out, String part) {
            if (part.isEmpty()) return true;
            // Substitution splices tokens, not characters: var(--n)px must not manufacture a dimension.
            if (!out.isEmpty()) {
                char left = out.charAt(out.length() - 1);
                char right = part.charAt(0);
                if ((nameChar(left) || ".+#@".indexOf(left) >= 0)
                    && (nameChar(right) || ".%(".indexOf(right) >= 0)) out.append(' ');
            }
            if (part.length() > MAX_EXPANSION - out.length()) return false;
            out.append(part);
            return true;
        }

        private static boolean nameChar(char c) {
            return c >= 128 || Character.isLetterOrDigit(c) || c == '-' || c == '_';
        }
    }
}
