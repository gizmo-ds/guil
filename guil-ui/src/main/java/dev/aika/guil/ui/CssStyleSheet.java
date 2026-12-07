package dev.aika.guil.ui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/** An immutable set of explicitly selected UI style rules. */
public final class CssStyleSheet {
    private static final Comparator<Specificity> SPECIFICITY_ORDER = Comparator
        .comparingInt(Specificity::ids)
        .thenComparingInt(Specificity::classes)
        .thenComparingInt(Specificity::types);

    private final List<Rule> rules;

    private CssStyleSheet(List<Rule> rules) {
        this.rules = List.copyOf(rules);
    }

    static CssStyleSheet parse(CssParser parser, CssSource source) {
        Objects.requireNonNull(parser, "parser must not be null");
        Objects.requireNonNull(source, "source must not be null");

        List<Rule> rules = new ArrayList<>();
        while (true) {
            source.skipTrivia();
            if (source.atEnd()) break;

            String selectorStart = source.location();
            String selectorList = source.readUntil("{");
            if (selectorList.isBlank()) throw selectorError(source, selectorStart, "Expected a selector");
            if (selectorList.indexOf('}') >= 0) {
                throw selectorError(source, selectorStart, "Unexpected '}' before selector block");
            }
            if (!source.take('{')) throw selectorError(source, selectorStart, "Expected '{' after selector");

            List<Selector> selectors = parseSelectorList(selectorList, source, selectorStart);
            List<Consumer<UiStyle.Builder>> declarations = List.copyOf(parser.readDeclarations(source, true));
            rules.add(new Rule(selectors, declarations));
        }
        return new CssStyleSheet(rules);
    }

    /**
     * Returns the style edits for a node descriptor such as {@code button#save.primary}.
     * The descriptor {@code *} represents a node with no type, ID, or classes.
     */
    public Consumer<UiStyle.Builder> styleFor(String target) {
        Objects.requireNonNull(target, "target must not be null");
        Selector descriptor = parseTarget(target);
        List<MatchedRule> matches = new ArrayList<>();
        for (int i = 0; i < rules.size(); i++) {
            Rule rule = rules.get(i);
            Specificity strongest = null;
            for (Selector selector : rule.selectors()) {
                if (selector.matches(descriptor)
                    && (strongest == null || SPECIFICITY_ORDER.compare(selector.specificity(), strongest) > 0)) {
                    strongest = selector.specificity();
                }
            }
            if (strongest != null) matches.add(new MatchedRule(strongest, i, rule.declarations()));
        }

        matches.sort(Comparator.comparing(MatchedRule::specificity, SPECIFICITY_ORDER)
            .thenComparingInt(MatchedRule::sourceOrder));
        List<MatchedRule> selected = List.copyOf(matches);
        return builder -> {
            Objects.requireNonNull(builder, "builder must not be null");
            for (MatchedRule rule : selected) {
                for (Consumer<UiStyle.Builder> declaration : rule.declarations()) declaration.accept(builder);
            }
        };
    }

    private static List<Selector> parseSelectorList(String text, CssSource source, String selectorStart) {
        List<Selector> selectors = new ArrayList<>();
        for (String part : text.split(",", -1)) {
            String selector = part.trim();
            if (selector.isEmpty()) throw selectorError(source, selectorStart, "Empty selector in selector list");
            selectors.add(parseCompound(selector, source, selectorStart));
        }
        return List.copyOf(selectors);
    }

    private static Selector parseTarget(String target) {
        String descriptor = target.trim();
        if (descriptor.isEmpty()) throw new IllegalArgumentException("CSS target must not be empty; use '*' for an empty descriptor");
        try {
            return parseCompound(descriptor, null, null);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Invalid CSS target '" + target + "': " + exception.getMessage(), exception);
        }
    }

    private static Selector parseCompound(String text, CssSource source, String selectorStart) {
        if (containsWhitespace(text)) throw syntaxError(source, selectorStart, "Combinators and whitespace are not supported");

        int index = 0;
        String type = null;
        String id = null;
        List<String> classes = new ArrayList<>();
        if (text.charAt(index) == '*') {
            index++;
        } else if (isIdentifierStart(text.charAt(index))) {
            int end = readIdentifier(text, index, source, selectorStart);
            type = text.substring(index, end);
            index = end;
        }

        while (index < text.length()) {
            char marker = text.charAt(index++);
            if (marker != '.' && marker != '#') {
                throw syntaxError(source, selectorStart, "Invalid compound selector '" + text + "'");
            }
            if (index >= text.length() || !isIdentifierStart(text.charAt(index))) {
                throw syntaxError(source, selectorStart, "Expected an identifier after '" + marker + "'");
            }
            int end = readIdentifier(text, index, source, selectorStart);
            String name = text.substring(index, end);
            if (marker == '#') {
                if (id != null) throw syntaxError(source, selectorStart, "Only one ID is supported per compound selector");
                id = name;
            } else {
                classes.add(name);
            }
            index = end;
        }

        return new Selector(type, id, classes);
    }

    private static int readIdentifier(String text, int start, CssSource source, String selectorStart) {
        if (text.charAt(start) == '-' && (start + 1 == text.length() || !isIdentifierPart(text.charAt(start + 1)))) {
            throw syntaxError(source, selectorStart, "An identifier cannot be a lone hyphen");
        }
        int index = start;
        while (index < text.length() && isIdentifierPart(text.charAt(index))) index++;
        return index;
    }

    private static boolean isIdentifierStart(char value) {
        return value == '-' || value == '_' || value >= 'A' && value <= 'Z' || value >= 'a' && value <= 'z';
    }

    private static boolean isIdentifierPart(char value) {
        return isIdentifierStart(value) || value >= '0' && value <= '9';
    }

    private static boolean containsWhitespace(String text) {
        for (int i = 0; i < text.length(); i++) if (Character.isWhitespace(text.charAt(i))) return true;
        return false;
    }

    private static IllegalArgumentException selectorError(CssSource source, String selectorStart, String message) {
        return source.error(message + " (selector started" + selectorStart + ")");
    }

    private static IllegalArgumentException syntaxError(CssSource source, String selectorStart, String message) {
        return source == null
            ? new IllegalArgumentException(message)
            : selectorError(source, selectorStart, message);
    }

    private record Rule(List<Selector> selectors, List<Consumer<UiStyle.Builder>> declarations) { }
    private record MatchedRule(Specificity specificity, int sourceOrder, List<Consumer<UiStyle.Builder>> declarations) { }
    private record Specificity(int ids, int classes, int types) { }

    private record Selector(String type, String id, List<String> classes) {
        Selector {
            classes = List.copyOf(classes);
        }

        Specificity specificity() {
            return new Specificity(id == null ? 0 : 1, classes.size(), type == null ? 0 : 1);
        }

        boolean matches(Selector target) {
            if (type != null && !type.equals(target.type)) return false;
            if (id != null && !id.equals(target.id)) return false;
            return target.classes.containsAll(classes);
        }
    }
}
