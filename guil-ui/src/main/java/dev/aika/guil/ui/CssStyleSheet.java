package dev.aika.guil.ui;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/** Immutable, reusable rules for a UI tree or a subtree mounted with {@link UiNode#styleSheet(CssStyleSheet)}. */
public final class CssStyleSheet {
    private final Map<String, List<Rule>> byId = new HashMap<>();
    private final Map<String, List<Rule>> byClass = new HashMap<>();
    private final Map<String, List<Rule>> byType = new HashMap<>();
    private final List<Rule> universal = new ArrayList<>();
    private final Collection<CssProperty<?>> properties;
    private final Map<String, List<Keyframes>> animations = new HashMap<>();
    private int states;
    private final CssStateIndex stateIndex = new CssStateIndex();
    private boolean combinators;
    private boolean placeholders;
    private boolean parts;
    private boolean siblings;
    private boolean transitions;
    private boolean viewport;
    private int ruleCount;
    private int partStates;

    /** Concatenates compiled sheets in author source order, without reparsing declarations. */
    public static CssStyleSheet combine(CssStyleSheet... sheets) {
        return combine(List.of(sheets));
    }

    public static CssStyleSheet combine(List<CssStyleSheet> sheets) {
        return sheets.size() == 1 ? Objects.requireNonNull(sheets.get(0)) : new CssStyleSheet(sheets);
    }

    private CssStyleSheet(List<CssStyleSheet> sheets) {
        Map<String, CssProperty<?>> registered = new HashMap<>();
        for (CssStyleSheet sheet : sheets) {
            for (CssProperty<?> property : sheet.properties) {
                var previous = registered.putIfAbsent(property.name(), property);
                if (previous != null && previous != property) throw new IllegalArgumentException("Conflicting property: " + property.name());
            }
            append(sheet.universal);
            sheet.byId.values().forEach(this::append);
            sheet.byClass.values().forEach(this::append);
            sheet.byType.values().forEach(this::append);
            sheet.animations.forEach((name, frames) -> animations.computeIfAbsent(name, key -> new ArrayList<>()).addAll(frames));
            ruleCount += sheet.ruleCount;
            states |= sheet.states;
            stateIndex.addAll(sheet.stateIndex);
            partStates |= sheet.partStates;
            combinators |= sheet.combinators;
            placeholders |= sheet.placeholders;
            parts |= sheet.parts;
            siblings |= sheet.siblings;
            transitions |= sheet.transitions;
            viewport |= sheet.viewport;
        }
        properties = List.copyOf(registered.values());
    }

    private void append(List<Rule> rules) {
        for (Rule rule : rules) bucket(rule.selector.subject()).add(ruleCount == 0 ? rule :
            new Rule(rule.selector, rule.declarations, ruleCount + rule.order, rule.condition));
    }

    /** Parses CSS using the built-in properties. Use {@link CssParser} to register additional properties. */
    public static CssStyleSheet parse(String css) {
        return new CssParser().parse(css);
    }

    static CssStyleSheet parse(CssParser parser, CssSource source) {
        return new CssStyleSheet(parser, source);
    }

    private CssStyleSheet(CssParser parser, CssSource source) {
        properties = List.copyOf(parser.properties());
        ruleCount = readRules(parser, source, null, 0, 0);
    }

    private int readRules(CssParser parser, CssSource source, Predicate<UiRect> condition, int depth, int order) {
        while (true) {
            var mark = source.mark();
            try {
                source.skipTrivia();
                if (source.atEnd()) {
                    if (depth != 0) parser.report(mark, source.error("Unclosed @media block"));
                    return order;
                }
                if (depth != 0 && source.take('}')) return order;
                mark = source.mark();
                String start = source.location();
                String header = source.readUntil("{};");
                if (source.take('}')) throw source.error("Unexpected '}' before selector block" + start);
                if (!source.take('{')) throw source.error("Expected '{' after rule" + start);
                if (header.startsWith("@")) {
                    int end = 1;
                    while (end < header.length() && !Character.isWhitespace(header.charAt(end))
                            && header.charAt(end) != '(') end++;
                    String argument = header.substring(end).strip();
                    switch (header.substring(0, end).toLowerCase(Locale.ROOT)) {
                        case "@media" -> {
                            if (depth >= 64) throw source.error("Too many nested media queries");
                            Predicate<UiRect> query = mediaQuery(argument);
                            viewport = true;
                            order = readRules(parser, source, condition == null ? query : condition.and(query), depth + 1, order);
                        }
                        case "@keyframes" -> {
                            if (!CssSelector.isIdentifier(argument)) throw source.error("Invalid keyframe name");
                            String body = source.readUntil("}");
                            if (!source.take('}')) throw source.error("Unclosed @keyframes");
                            CssEffects.Frames frames = CssEffects.parseFrames(parser, body);
                            for (var stop : frames.stops()) {
                                if (viewport) break;
                                viewport = CssDeclaration.usesViewport(stop.declarations());
                            }
                            animations.computeIfAbsent(argument, key -> new ArrayList<>()).add(new Keyframes(condition, frames));
                        }
                        default -> throw source.error("Unsupported at-rule: " + header);
                    }
                } else {
                    List<CssSelector> selectors = CssSelector.readList(header, source, start);
                    List<CssDeclaration> declarations = parser.readDeclarations(source, true);
                    if (!viewport) viewport = CssDeclaration.usesViewport(declarations);
                    if (!transitions) {
                        for (var declaration : declarations) {
                            if (declaration.name().startsWith("transition")) { transitions = true; break; }
                        }
                    }
                    for (CssSelector selector : selectors) {
                        bucket(selector.subject()).add(new Rule(selector, declarations, order, condition));
                        states |= selector.states();
                        stateIndex.add(selector, condition);
                        combinators |= selector.combinators();
                        siblings |= selector.siblings();
                        if ("::placeholder".equals(selector.part())) placeholders = true;
                        else if (selector.part() != null) {
                            parts = true;
                            partStates |= selector.partStates() | selector.excludedPartStates();
                        }
                    }
                    order++;
                }
            } catch (IllegalArgumentException ex) {
                parser.recoverRule(source, mark, ex, depth != 0);
            }
        }
    }

    private static final Pattern FEATURE = Pattern.compile(
        "\\(\\s*(?:(min|max)-)?(width|height)\\s*:\\s*(\\d+(?:\\.\\d+)?|\\.\\d+)(px)?\\s*\\)");

    private static Predicate<UiRect> mediaQuery(String argument) {
        Predicate<UiRect> alternatives = null;
        for (String branch : argument.toLowerCase(Locale.ROOT).split(",", -1)) {
            Predicate<UiRect> query = null;
            String[] terms = branch.strip().split("\\band\\b", -1);
            for (int i = 0; i < terms.length; i++) {
                String term = terms[i].strip();
                if (i == 0 && (term.equals("screen") || term.equals("all"))) {
                    query = rect -> true;
                    continue;
                }
                var feature = FEATURE.matcher(term);
                if (!feature.matches()) throw new IllegalArgumentException("Invalid media feature: " + term);
                double value = Double.parseDouble(feature.group(3));
                if (!Double.isFinite(value) || value != 0 && feature.group(4) == null) {
                    throw new IllegalArgumentException("Expected a pixel length in " + term);
                }
                boolean width = feature.group(2).equals("width");
                boolean min = "min".equals(feature.group(1)), max = "max".equals(feature.group(1));
                Predicate<UiRect> test = rect -> {
                    int size = width ? rect.width() : rect.height();
                    return min ? size >= value : max ? size <= value : size == value;
                };
                query = query == null ? test : query.and(test);
            }
            alternatives = alternatives == null ? query : alternatives.or(query);
        }
        return alternatives;
    }

    CssEffects.Frames keyframes(String name, UiNode node) {
        List<Keyframes> definitions = animations.get(name);
        if (definitions == null) return null;
        for (int i = definitions.size() - 1; i >= 0; i--) {
            Keyframes entry = definitions.get(i);
            if (applies(entry.condition, node)) return entry.frames;
        }
        return null;
    }

    static boolean applies(Predicate<UiRect> condition, UiNode node) {
        return condition == null || node.runtime != null && condition.test(node.runtime.viewport());
    }

    boolean siblings() { return siblings; }
    boolean transitions() { return transitions; }
    boolean usesViewport() { return viewport; }
    boolean parts() { return parts; }

    // Each selector has exactly one index entry, even when several of its classes match.
    private List<Rule> bucket(CssSelector.Compound subject) {
        if (subject.id() != null) return byId.computeIfAbsent(subject.id(), key -> new ArrayList<>());
        if (!subject.classes().isEmpty()) return byClass.computeIfAbsent(subject.classes().get(0), key -> new ArrayList<>());
        if (subject.type() != null) return byType.computeIfAbsent(subject.type(), key -> new ArrayList<>());
        return universal;
    }

    Collection<CssProperty<?>> properties() { return properties; }
    int states() { return states; }
    int partStates() { return partStates; }
    int stateImpact(UiNode node, UiNode root, int bits) {
        return (states & bits) == 0 ? 0 : stateIndex.impact(node, root, bits);
    }
    boolean combinators() { return combinators; }
    boolean placeholders() { return placeholders; }

    void match(UiNode node, UiNode scope, CssCascade cascade, String pseudo) {
        if (!byId.isEmpty() && node.cssId() != null) match(byId.get(node.cssId()), node, scope, cascade, pseudo);
        if (!byClass.isEmpty() && !node.cssClasses().isEmpty()) {
            for (String name : node.cssClasses()) match(byClass.get(name), node, scope, cascade, pseudo);
        }
        if (!byType.isEmpty()) match(byType.get(node.cssType()), node, scope, cascade, pseudo);
        match(universal, node, scope, cascade, pseudo);
    }

    private static void match(List<Rule> rules, UiNode node, UiNode scope, CssCascade cascade, String pseudo) {
        if (rules == null) return;
        for (int i = 0; i < rules.size(); i++) {
            Rule rule = rules.get(i);
            CssSelector selector = rule.selector();
            if (Objects.equals(selector.part(), pseudo) && selector.matchesPart(cascade.partStates) && applies(rule.condition, scope)
                    && selector.matches(node, scope)) {
                cascade.offer(rule.declarations(), selector.ids(), selector.classes(), selector.types(), rule.order());
            }
        }
    }

    private record Keyframes(Predicate<UiRect> condition, CssEffects.Frames frames) { }
    private record Rule(CssSelector selector, List<CssDeclaration> declarations, int order, Predicate<UiRect> condition) { }
}
