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

/** Immutable, reusable rules for a UI tree or a subtree mounted with {@link UiNode#styleSheet(GcssStyleSheet)}. */
public final class GcssStyleSheet {
    private final Map<String, List<Rule>> byId = new HashMap<>();
    private final Map<String, List<Rule>> byClass = new HashMap<>();
    private final Map<String, List<Rule>> byType = new HashMap<>();
    private final List<Rule> universal = new ArrayList<>();
    private final Collection<GcssProperty<?>> properties;
    private final Map<String, List<Keyframes>> animations = new HashMap<>();
    private int states;
    private final GcssStateIndex stateIndex = new GcssStateIndex();
    private boolean combinators;
    private boolean placeholders;
    private boolean parts;
    private boolean viewport;
    private int ruleCount;
    private int partStates;

    /** Concatenates compiled sheets in author source order, without reparsing declarations. */
    public static GcssStyleSheet combine(GcssStyleSheet... sheets) {
        return combine(List.of(sheets));
    }

    public static GcssStyleSheet combine(List<GcssStyleSheet> sheets) {
        return sheets.size() == 1 ? Objects.requireNonNull(sheets.get(0)) : new GcssStyleSheet(sheets);
    }

    private GcssStyleSheet(List<GcssStyleSheet> sheets) {
        Map<String, GcssProperty<?>> registered = new HashMap<>();
        for (GcssStyleSheet sheet : sheets) {
            for (GcssProperty<?> property : sheet.properties) {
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
            viewport |= sheet.viewport;
        }
        properties = List.copyOf(registered.values());
    }

    private void append(List<Rule> rules) {
        for (Rule rule : rules) bucket(rule.selector.subject()).add(ruleCount == 0 ? rule :
            new Rule(rule.selector, rule.declarations, ruleCount + rule.order, rule.condition));
    }

    /** Parses GCSS using the built-in properties. Use {@link GcssParser} to register additional properties. */
    public static GcssStyleSheet parse(String gcss) {
        return new GcssParser().parse(gcss);
    }

    static GcssStyleSheet parse(GcssParser parser, GcssSource source) {
        return new GcssStyleSheet(parser, source);
    }

    private GcssStyleSheet(GcssParser parser, GcssSource source) {
        properties = List.copyOf(parser.properties());
        ruleCount = readRules(parser, source, null, 0, 0);
    }

    private int readRules(GcssParser parser, GcssSource source, Predicate<UiRuntime> condition, int depth, int order) {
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
                            Predicate<UiRuntime> query = mediaQuery(argument);
                            order = readRules(parser, source, condition == null ? query : condition.and(query), depth + 1, order);
                        }
                        case "@keyframes" -> {
                            if (!GcssSelector.isIdentifier(argument)) throw source.error("Invalid keyframe name");
                            String body = source.readUntil("}");
                            if (!source.take('}')) throw source.error("Unclosed @keyframes");
                            GcssEffects.Frames frames = GcssEffects.parseFrames(parser, body);
                            for (var stop : frames.stops()) {
                                if (viewport) break;
                                viewport = GcssDeclaration.usesViewport(stop.declarations());
                            }
                            animations.computeIfAbsent(argument, key -> new ArrayList<>()).add(new Keyframes(condition, frames));
                        }
                        default -> throw source.error("Unsupported at-rule: " + header);
                    }
                } else {
                    List<GcssSelector> selectors = GcssSelector.readList(header, source, start);
                    List<GcssDeclaration> declarations = parser.readDeclarations(source, true);
                    if (!viewport) viewport = GcssDeclaration.usesViewport(declarations);
                    for (GcssSelector selector : selectors) {
                        bucket(selector.subject()).add(new Rule(selector, declarations, order, condition));
                        states |= selector.states();
                        stateIndex.add(selector, condition);
                        combinators |= selector.combinators();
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

    private static final Pattern MOTION = Pattern.compile(
        "\\(\\s*prefers-reduced-motion\\s*:\\s*(reduce|no-preference)\\s*\\)");

    private Predicate<UiRuntime> mediaQuery(String argument) {
        Predicate<UiRuntime> alternatives = null;
        for (String branch : argument.toLowerCase(Locale.ROOT).split(",", -1)) {
            Predicate<UiRuntime> query = null;
            String[] terms = branch.strip().split("\\band\\b", -1);
            for (int i = 0; i < terms.length; i++) {
                String term = terms[i].strip();
                if (i == 0 && (term.equals("screen") || term.equals("all"))) {
                    query = runtime -> true;
                    continue;
                }
                Predicate<UiRuntime> test = mediaFeature(term);
                query = query == null ? test : query.and(test);
            }
            alternatives = alternatives == null ? query : alternatives.or(query);
        }
        return alternatives;
    }

    private Predicate<UiRuntime> mediaFeature(String term) {
        var motion = MOTION.matcher(term);
        if (motion.matches()) {
            boolean reduce = motion.group(1).equals("reduce");
            return runtime -> (runtime.motionPreference() != MotionPreference.FULL) == reduce;
        }
        var feature = FEATURE.matcher(term);
        if (!feature.matches()) throw new IllegalArgumentException("Invalid media feature: " + term);
        double value = Double.parseDouble(feature.group(3));
        if (!Double.isFinite(value) || value != 0 && feature.group(4) == null) {
            throw new IllegalArgumentException("Expected a pixel length in " + term);
        }
        viewport = true;
        boolean width = feature.group(2).equals("width");
        boolean min = "min".equals(feature.group(1)), max = "max".equals(feature.group(1));
        return runtime -> {
            UiRect rect = runtime.viewport();
            int size = width ? rect.width() : rect.height();
            return min ? size >= value : max ? size <= value : size == value;
        };
    }

    GcssEffects.Frames keyframes(String name, UiNode node) {
        List<Keyframes> definitions = animations.get(name);
        if (definitions == null) return null;
        for (int i = definitions.size() - 1; i >= 0; i--) {
            Keyframes entry = definitions.get(i);
            if (applies(entry.condition, node)) return entry.frames;
        }
        return null;
    }

    static boolean applies(Predicate<UiRuntime> condition, UiNode node) {
        return condition == null || node.runtime != null && condition.test(node.runtime);
    }

    boolean siblings() { return stateIndex.structural(); }
    boolean readsChildren(UiNode parent, UiNode scope) { return stateIndex.readsChildren(parent, scope); }
    boolean usesViewport() { return viewport; }
    boolean parts() { return parts; }

    // Each selector has exactly one index entry, even when several of its classes match.
    private List<Rule> bucket(GcssSelector.Compound subject) {
        if (subject.id() != null) return byId.computeIfAbsent(subject.id(), key -> new ArrayList<>());
        if (!subject.classes().isEmpty()) return byClass.computeIfAbsent(subject.classes().get(0), key -> new ArrayList<>());
        if (subject.type() != null) return byType.computeIfAbsent(subject.type(), key -> new ArrayList<>());
        return universal;
    }

    Collection<GcssProperty<?>> properties() { return properties; }
    int states() { return states; }
    int partStates() { return partStates; }
    int stateImpact(UiNode node, UiNode root, int bits) {
        return (states & bits) == 0 ? 0 : stateIndex.impact(node, root, bits);
    }
    boolean combinators() { return combinators; }
    boolean placeholders() { return placeholders; }

    void match(UiNode node, UiNode scope, GcssCascade cascade, String pseudo) {
        if (!byId.isEmpty() && node.gcssId() != null) match(byId.get(node.gcssId()), node, scope, cascade, pseudo);
        if (!byClass.isEmpty() && !node.gcssClasses().isEmpty()) {
            for (String name : node.gcssClasses()) match(byClass.get(name), node, scope, cascade, pseudo);
        }
        if (!byType.isEmpty()) match(byType.get(node.gcssType()), node, scope, cascade, pseudo);
        match(universal, node, scope, cascade, pseudo);
    }

    private static void match(List<Rule> rules, UiNode node, UiNode scope, GcssCascade cascade, String pseudo) {
        if (rules == null) return;
        for (int i = 0; i < rules.size(); i++) {
            Rule rule = rules.get(i);
            GcssSelector selector = rule.selector();
            if (Objects.equals(selector.part(), pseudo) && selector.matchesPart(cascade.partStates) && applies(rule.condition, scope)
                    && selector.matches(node, scope)) {
                cascade.offer(rule.declarations(), selector.ids(), selector.classes(), selector.types(), rule.order());
            }
        }
    }

    private record Keyframes(Predicate<UiRuntime> condition, GcssEffects.Frames frames) { }
    private record Rule(GcssSelector selector, List<GcssDeclaration> declarations, int order, Predicate<UiRuntime> condition) { }
}
