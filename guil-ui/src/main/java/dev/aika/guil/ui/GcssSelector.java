package dev.aika.guil.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Compounds link from the subject back to earlier siblings and ancestors. */
record GcssSelector(Compound subject, int ids, int classes, int types, int states,
                   boolean combinators, boolean siblings, String part, int partStates, int excludedPartStates) {
    boolean matchesPart(int states) {
        return (states & partStates) == partStates && (states & excludedPartStates) == 0;
    }
    interface Test {
        Test ROOT = (node, scope) -> node == scope;
        Test EMPTY = (node, scope) -> node.children.isEmpty();

        boolean matches(UiNode node, UiNode scope);
    }

    record Compound(String type, String id, List<String> classes, int required, List<Test> tests,
                    Compound previous, char combinator) {
        private boolean matchesIdentity(UiNode node) {
            if (type != null && !type.equals(node.gcssType())) return false;
            if (id != null && !id.equals(node.gcssId())) return false;
            for (int i = 0; i < classes.size(); i++) {
                if (!node.gcssClasses().contains(classes.get(i))) return false;
            }
            return true;
        }

        // State changes include exits. Only reject on local facts independent of the changed state.
        boolean matchesCandidate(UiNode node, UiNode scope) {
            if (!matchesIdentity(node)) return false;
            for (int i = 0; i < tests.size(); i++) {
                Test test = tests.get(i);
                if ((test == Test.ROOT || test instanceof Attribute) && !test.matches(node, scope)) return false;
            }
            return true;
        }

        boolean matches(UiNode node, UiNode scope) {
            if (!matchesIdentity(node) || required != 0 && (node.gcssStates() & required) != required) return false;
            for (int i = 0; i < tests.size(); i++) {
                if (!tests.get(i).matches(node, scope)) return false;
            }
            return true;
        }
    }

    boolean matches(UiNode node, UiNode scope) {
        // The nearest matching chain leaves every earlier sibling and higher ancestor available.
        // Keep one retry point per axis, rather than recursively trying every combination.
        Compound part = subject, ancestorPart = null, siblingPart = null;
        UiNode ancestor = null;
        List<UiNode> children = null;
        int sibling = -1;
        while (true) {
            if (node != null && part.matches(node, scope)) {
                if (part.previous == null) return true;
                if (node != scope && node.parent() != null) {
                    if (part.combinator == '+' || part.combinator == '~') {
                        children = node.parent().children;
                        GcssChildIndex indices = GcssChildIndex.of(node.parent());
                        int index = indices.index(node) - 1;
                        if (part.combinator == '~') {
                            int required = part.previous.required;
                            if ((required & (GcssData.HOVER | GcssData.FOCUS_WITHIN)) != 0 && node.runtime != null) {
                                // Jump to the only possible predecessor instead of rescanning every prefix.
                                UiNode target = node.runtime.interactionChild(node.parent(), required);
                                int at = target == null ? -1 : indices.index(target);
                                index = at <= index ? at : -1;
                                sibling = -1;
                            } else {
                                sibling = index - 1;
                                siblingPart = part.previous;
                            }
                        }
                        node = index < 0 ? null : children.get(index);
                    } else {
                        sibling = -1;
                        node = node.parent();
                        if (part.combinator == ' ') {
                            ancestor = node;
                            ancestorPart = part.previous;
                        }
                    }
                    part = part.previous;
                    continue;
                }
            }
            if (sibling >= 0) {
                node = children.get(sibling--);
                part = siblingPart;
            } else if (ancestor != null && ancestor != scope) {
                node = ancestor = ancestor.parent();
                part = ancestorPart;
            } else return false;
        }
    }

    record Alternatives(List<GcssSelector> options, boolean negate) implements Test {
        public boolean matches(UiNode node, UiNode scope) {
            for (int i = 0; i < options.size(); i++) {
                if (options.get(i).matches(node, scope)) return !negate;
            }
            return negate;
        }
    }

    interface PositionTest extends Test { }

    private record Position(int step, int offset, boolean ofType, boolean reverse) implements PositionTest {
        public boolean matches(UiNode node, UiNode scope) {
            int position = 1;
            if (node != scope && node.parent() != null) {
                List<UiNode> children = node.parent().children;
                GcssChildIndex indices = GcssChildIndex.of(node.parent());
                int index = indices.index(node);
                if (index < 0) return false;
                position = ofType ? indices.ordinal(node, index, reverse) : reverse ? children.size() - index : index + 1;
            }
            long delta = (long) position - offset;
            return step == 0 ? delta == 0 : delta % step == 0 && delta / step >= 0;
        }
    }

    private record Attribute(String name, char operator, String value, boolean insensitive) implements Test {
        public boolean matches(UiNode node, UiNode scope) {
            String actual = node.attribute(name);
            if (actual == null) return false;
            if (operator == 0) return true;
            int size = value.length(), length = actual.length();
            if (size > length || size == 0 && operator != '=' && operator != '|') return false;
            return switch (operator) {
                case '=' -> insensitive ? length == size && at(actual, 0) : actual.equals(value);
                case '^' -> at(actual, 0);
                case '$' -> insensitive ? at(actual, length - size) : actual.endsWith(value);
                case '|' -> (length == size || actual.charAt(size) == '-') && at(actual, 0);
                case '*' -> {
                    if (!insensitive) yield actual.contains(value);
                    for (int i = 0; i <= length - size; i++) if (at(actual, i)) yield true;
                    yield false;
                }
                case '~' -> {
                    int start = 0;
                    for (int i = 0; i <= length; i++) {
                        if (i == length || Character.isWhitespace(actual.charAt(i))) {
                            if (i - start == size && at(actual, start)) yield true;
                            start = i + 1;
                        }
                    }
                    yield false;
                }
                default -> throw new AssertionError(operator);
            };
        }

        private boolean at(String actual, int index) {
            if (!insensitive) return actual.startsWith(value, index);
            // The CSS 'i' flag folds ASCII letters only, unlike regionMatches(true, ...).
            for (int i = 0; i < value.length(); i++) {
                if (fold(actual.charAt(index + i)) != fold(value.charAt(i))) return false;
            }
            return true;
        }

        private static int fold(char c) {
            return c >= 'A' && c <= 'Z' ? c + ('a' - 'A') : c;
        }
    }

    static List<GcssSelector> readList(String text, GcssSource source, String start) {
        return new Parser(text, source, start).list(0);
    }

    static boolean isIdentifier(String text) {
        return !text.isEmpty() && identifierEnd(text, 0) == text.length();
    }

    private static int identifierEnd(String text, int begin) {
        if (begin == text.length() || !identifierStart(text.charAt(begin))) return begin;
        int end = begin + 1;
        while (end < text.length() && identifierPart(text.charAt(end))) end++;
        return end == begin + 1 && text.charAt(begin) == '-' ? begin : end;
    }

    private static boolean identifierStart(char c) {
        return c == '-' || c == '_' || c >= 'A' && c <= 'Z' || c >= 'a' && c <= 'z';
    }

    private static boolean identifierPart(char c) {
        return identifierStart(c) || c >= '0' && c <= '9';
    }

    private static final class Parser {
        private final String text;
        private final GcssSource source;
        private final String start;
        private int offset;

        Parser(String text, GcssSource source, String start) {
            this.text = text;
            this.source = source;
            this.start = start;
        }

        List<GcssSelector> list(int depth) {
            if (depth > 64) throw error("Too many nested selector functions");
            List<GcssSelector> options = new ArrayList<>();
            do {
                skipWhitespace();
                options.add(selector(depth));
            } while (take(','));
            if (depth != 0) expect(')');
            return options;
        }

        GcssSelector selector(int depth) {
            int ids = 0, classes = 0, types = 0;
            int dependencies = 0;
            boolean siblings = false, combinators = false;
            String part = null;
            int partStates = 0, excludedPartStates = 0;
            Compound previous = null;
            char combinator = 0;
            while (true) {
                int begin = offset;
                String type = null, id = null;
                List<String> names = null;
                List<Test> tests = null;
                int required = 0;
                if (!take('*') && offset < text.length() && identifierStart(text.charAt(offset))) {
                    type = identifier();
                    types++;
                }
                while (true) {
                    if (take('#')) {
                        if (id != null) throw error("Only one ID is supported per compound selector");
                        id = identifier();
                        ids++;
                    } else if (take('.')) {
                        if (names == null) names = new ArrayList<>();
                        names.add(identifier());
                        classes++;
                    } else if (take('[')) {
                        if (tests == null) tests = new ArrayList<>();
                        tests.add(attribute());
                        classes++;
                    } else if (take(':')) {
                        if (take(':')) {
                            if (depth != 0) throw error("Unexpected pseudo-element in selector function");
                            String name = identifier();
                            if (name.equalsIgnoreCase("placeholder")) part = "::placeholder";
                            else if (name.equalsIgnoreCase("part")) {
                                expect('(');
                                skipWhitespace();
                                part = identifier();
                                skipWhitespace();
                                expect(')');
                                while (take(':')) {
                                    String suffix = identifier().toLowerCase(Locale.ROOT);
                                    if (suffix.equals("not")) {
                                        expect('(');
                                        skipWhitespace();
                                        expect(':');
                                        excludedPartStates |= state(identifier().toLowerCase(Locale.ROOT));
                                        skipWhitespace();
                                        expect(')');
                                    } else partStates |= state(suffix);
                                    classes++;
                                }
                            } else throw error("Unsupported pseudo-element '::" + name + "'");
                            types++;
                            break;
                        }
                        String name = identifier().toLowerCase(Locale.ROOT);
                        if (name.equals("is") || name.equals("not") || name.equals("where")) {
                            expect('(');
                            List<GcssSelector> options = list(depth + 1);
                            if (tests == null) tests = new ArrayList<>();
                            tests.add(new Alternatives(options, name.equals("not")));
                            GcssSelector max = options.get(0);
                            for (GcssSelector option : options) {
                                if (option.strongerThan(max)) max = option;
                                dependencies |= option.states;
                                siblings |= option.siblings;
                                combinators |= option.combinators;
                            }
                            if (!name.equals("where")) {
                                ids += max.ids;
                                classes += max.classes;
                                types += max.types;
                            }
                        } else {
                            Test test = switch (name) {
                                case "root" -> Test.ROOT;
                                case "empty" -> Test.EMPTY;
                                case "only-child" -> (PositionTest) (node, scope) -> node == scope || node.parent() == null
                                    || node.parent().children.size() == 1;
                                case "only-of-type" -> (PositionTest) (node, scope) -> {
                                    if (node == scope || node.parent() == null) return true;
                                    GcssChildIndex indices = GcssChildIndex.of(node.parent());
                                    int index = indices.index(node);
                                    return index >= 0 && indices.ordinal(node, index, false) == 1 && indices.ordinal(node, index, true) == 1;
                                };
                                case "first-child", "last-child", "first-of-type", "last-of-type" ->
                                    new Position(0, 1, name.endsWith("type"), name.startsWith("last"));
                                case "nth-child", "nth-of-type", "nth-last-child", "nth-last-of-type" -> nth(name);
                                default -> null;
                            };
                            if (test == null) required |= state(name);
                            else {
                                if (tests == null) tests = new ArrayList<>();
                                tests.add(test);
                                siblings |= test != Test.ROOT;
                            }
                            classes++;
                        }
                    } else break;
                }
                if (offset == begin) throw error("Expected a compound selector");
                Compound compound = new Compound(type, id, names == null ? List.of() : names,
                    required, tests == null ? List.of() : tests, previous, combinator);
                boolean space = skipWhitespace();
                dependencies |= required;
                if (offset == text.length() || text.charAt(offset) == ',' || depth != 0 && text.charAt(offset) == ')') {
                    return new GcssSelector(compound, ids, classes, types, dependencies,
                        combinators, siblings, part, partStates, excludedPartStates);
                }
                if (part != null) throw error("Pseudo-element must end the selector");
                if (take('>') || take('+') || take('~')) {
                    combinator = text.charAt(offset - 1);
                    siblings |= combinator != '>';
                    skipWhitespace();
                } else if (space) combinator = ' ';
                else throw error("Expected a combinator or ','");
                combinators = true;
                previous = compound;
            }
        }

        private static final Pattern NTH = Pattern.compile("([+-]?\\d*)n(?:\\s*([+-])\\s*(\\d+))?");

        private Position nth(String name) {
            expect('(');
            int end = text.indexOf(')', offset);
            if (end < 0) throw error("Unclosed :" + name);
            String formula = text.substring(offset, end).strip().toLowerCase(Locale.ROOT);
            offset = end + 1;
            boolean ofType = name.endsWith("type"), reverse = name.contains("last");
            if (formula.equals("even")) return new Position(2, 0, ofType, reverse);
            if (formula.equals("odd")) return new Position(2, 1, ofType, reverse);
            var matcher = NTH.matcher(formula);
            try {
                if (!matcher.matches()) return new Position(0, Integer.parseInt(formula), ofType, reverse);
                int a = switch (matcher.group(1)) {
                    case "", "+" -> 1;
                    case "-" -> -1;
                    default -> Integer.parseInt(matcher.group(1));
                };
                int b = matcher.group(2) == null ? 0 : Integer.parseInt(matcher.group(2) + matcher.group(3));
                return new Position(a, b, ofType, reverse);
            } catch (NumberFormatException e) {
                throw error("Invalid :" + name + " formula");
            }
        }

        private Attribute attribute() {
            skipWhitespace();
            String name = identifier();
            skipWhitespace();
            if (take(']')) return new Attribute(name, (char) 0, null, false);
            char operator = '=';
            if (offset < text.length() && "~|^$*".indexOf(text.charAt(offset)) >= 0) operator = text.charAt(offset++);
            expect('=');
            skipWhitespace();
            String value;
            if (take('\'') || take('"')) {
                char quote = text.charAt(offset - 1);
                StringBuilder literal = new StringBuilder();
                while (!take(quote)) {
                    take('\\');
                    if (offset == text.length()) throw error("Unclosed attribute string");
                    literal.append(text.charAt(offset++));
                }
                value = literal.toString();
            } else value = identifier();
            skipWhitespace();
            boolean insensitive = take('i') || take('I');
            if (!insensitive && !take('s')) take('S');
            skipWhitespace();
            expect(']');
            return new Attribute(name, operator, value, insensitive);
        }

        private void expect(char c) {
            if (!take(c)) throw error("Expected '" + c + "'");
        }

        private int state(String name) {
            return switch (name) {
                case "hover" -> GcssData.HOVER;
                case "active" -> GcssData.ACTIVE;
                case "focus" -> GcssData.FOCUS;
                case "focus-visible" -> GcssData.FOCUS_VISIBLE;
                case "focus-within" -> GcssData.FOCUS_WITHIN;
                case "disabled" -> GcssData.DISABLED;
                case "enabled" -> GcssData.ENABLED;
                case "placeholder-shown" -> GcssData.PLACEHOLDER_SHOWN;
                case "checked" -> GcssData.CHECKED;
                case "valid" -> GcssData.VALID;
                case "invalid" -> GcssData.INVALID;
                case "read-only" -> GcssData.READ_ONLY;
                case "read-write" -> GcssData.READ_WRITE;
                case "indeterminate" -> GcssData.INDETERMINATE;
                default -> throw error("Unsupported pseudo-class ':" + name + "'");
            };
        }

        private String identifier() {
            int begin = offset;
            offset = identifierEnd(text, begin);
            if (offset == begin) throw error("Expected an identifier");
            return text.substring(begin, offset);
        }

        private boolean take(char c) {
            if (offset == text.length() || text.charAt(offset) != c) return false;
            offset++;
            return true;
        }

        private boolean skipWhitespace() {
            int begin = offset;
            while (offset < text.length() && Character.isWhitespace(text.charAt(offset))) offset++;
            return offset != begin;
        }

        private IllegalArgumentException error(String message) {
            return source.error(message + " (selector started" + start + ")");
        }
    }

    private boolean strongerThan(GcssSelector other) {
        if (ids != other.ids) return ids > other.ids;
        if (classes != other.classes) return classes > other.classes;
        return types > other.types;
    }
}
