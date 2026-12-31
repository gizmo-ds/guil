package dev.aika.guil.ui;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

/** Computed token values. Inheritance passes these values, never expressions to rebind in a child. */
final class GcssVariables {
    static final GcssVariables EMPTY = new GcssVariables(Map.of());

    private final Map<String, String> values;

    private GcssVariables(Map<String, String> values) { this.values = values; }

    static GcssVariables derive(GcssVariables parent, Map<String, GcssDeclaration> winners) {
        if (winners.isEmpty()) return parent;
        Map<String, String> values = new HashMap<>(parent.values);
        Map<String, Binding> bindings = null;
        for (GcssDeclaration declaration : winners.values()) {
            String name = declaration.name();
            String keyword = declaration.keyword(parent);
            if (keyword != null) {
                // inherit and unset both retain the parent's computed value.
                if (keyword.equals("initial")) values.remove(name);
            } else if (declaration.dependencies().isEmpty()) {
                values.put(name, declaration.variableValue(values));
            } else {
                if (bindings == null) bindings = new HashMap<>();
                bindings.put(name, new Binding(declaration));
            }
        }
        if (bindings != null) resolveBindings(bindings, values);
        if (values.isEmpty()) return EMPTY;
        return parent.values.equals(values) ? parent : new GcssVariables(values);
    }

    String resolve(GcssDeclaration.Expression expression) { return expression.resolve(values); }
    String value(String name) { return values.get(name); }

    @Override
    public boolean equals(Object obj) {
        return this == obj || obj instanceof GcssVariables other && values.equals(other.values);
    }

    @Override
    public int hashCode() { return values.hashCode(); }

    /**
     * Iterative Tarjan traversal visits dependencies (including unused fallback edges) before consumers.
     * Only members of a cyclic component are invalid; a consumer outside it may still use its fallback.
     */
    private static void resolveBindings(Map<String, Binding> bindings, Map<String, String> values) {
        ArrayDeque<Binding> stack = new ArrayDeque<>();
        int index = 0;
        for (Binding start : bindings.values()) {
            if (start.index != 0) continue;
            Binding node = start;
            while (node != null) {
                if (node.index == 0) {
                    node.index = node.low = ++index;
                    stack.push(node);
                }
                var dependencies = node.declaration.dependencies();
                if (node.next < dependencies.size()) {
                    Binding child = bindings.get(dependencies.get(node.next++));
                    if (child == null || child.index < 0) continue;
                    if (child.index == 0) {
                        child.parent = node;
                        node = child;
                    } else {
                        if (child == node) node.selfReference = true;
                        node.low = Math.min(node.low, child.index);
                    }
                    continue;
                }
                if (node.low == node.index) {
                    boolean cyclic = node.selfReference || stack.peek() != node;
                    Binding member;
                    do {
                        member = stack.pop();
                        member.index = -1;
                        GcssDeclaration declaration = member.declaration;
                        String value = cyclic ? null : declaration.variableValue(values);
                        if (value == null) values.remove(declaration.name());
                        else values.put(declaration.name(), value);
                    } while (member != node);
                }
                if (node.parent != null) node.parent.low = Math.min(node.parent.low, node.low);
                node = node.parent;
            }
        }
    }

    private static final class Binding {
        final GcssDeclaration declaration;
        Binding parent;
        int index, low, next;
        boolean selfReference;

        Binding(GcssDeclaration declaration) { this.declaration = declaration; }
    }
}
