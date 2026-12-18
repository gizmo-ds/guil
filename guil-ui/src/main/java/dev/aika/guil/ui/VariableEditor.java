package dev.aika.guil.ui;

import java.util.ArrayList;
import java.util.List;

/** A batch of inline custom property edits. Changes are committed only if the callback returns normally. */
public final class VariableEditor {
    private final List<CssDeclaration> declarations;
    private boolean changed;
    VariableEditor(List<CssDeclaration> initial) { declarations = new ArrayList<>(initial); }
    boolean changed() { return changed; }
    List<CssDeclaration> declarations() { return declarations; }

    public VariableEditor set(String name, String value) {
        if (!CssParser.isVariable(name)) throw new IllegalArgumentException("Invalid variable name: " + name);
        if (value == null) {
            changed |= declarations.removeIf(d -> d.name().equals(name));
        } else {
            var parsed = new CssParser().strict(true).parseDeclarations(name + ":" + value);
            if (parsed.size() != 1) throw new IllegalArgumentException("Expected one variable value");
            CssDeclaration next = parsed.get(0);
            declarations.removeIf(d -> d.name().equals(name) && (next.important() || !d.important()));
            declarations.add(next);
            changed = true;
        }
        return this;
    }
}
