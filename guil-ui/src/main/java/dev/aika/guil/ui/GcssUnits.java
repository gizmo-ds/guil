package dev.aika.guil.ui;

import dev.aika.guil.Length;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Resolves viewport and font units during cascade, retaining percentages for actual layout. */
final class GcssUnits {
    private GcssUnits() { }

    record Context(float em, float rem, float ch, float width, float height, boolean rtl) { }
    private static final Context INITIAL = new Context(16, 16, 8, 0, 0, false);
    private static final ThreadLocal<Context> CURRENT = ThreadLocal.withInitial(() -> INITIAL);

    interface Scope extends AutoCloseable {
        @Override void close();
    }

    // Decoders (including registered GCSS extensions) may themselves resolve another stylesheet.
    static Scope enter(Context context) {
        Context previous = CURRENT.get();
        CURRENT.set(context);
        return () -> CURRENT.set(previous);
    }

    static float em() { return CURRENT.get().em; }
    static float rem() { return CURRENT.get().rem; }
    static float ch() { return CURRENT.get().ch; }
    static boolean rtl() { return CURRENT.get().rtl; }

    private static final Pattern RELATIVE = Pattern.compile("[0-9](?:rem|em|ch|vw|vh|vmin|vmax)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern VIEWPORT = Pattern.compile("[0-9]v(?:w|h|min|max)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern DIMENSION = Pattern.compile("([+-]?(?:[0-9]*\\.)?[0-9]+(?:e[+-]?[0-9]+)?)([a-z]+|%)?");

    static boolean usesViewport(String value) {
        return (value.indexOf('v') >= 0 || value.indexOf('V') >= 0) && VIEWPORT.matcher(value).find();
    }

    static boolean contextual(String name, String value) {
        return GcssLayout.logical(name) || name.equals("font") || name.equals("font-size")
            || value.indexOf('%') >= 0 && (name.equals("line-height") || name.equals("text-decoration") || name.equals("text-decoration-thickness"))
            || RELATIVE.matcher(value).find();
    }

    static Length length(String value) {
        String token = value.strip().toLowerCase(Locale.ROOT);
        if (token.equals("auto")) return Length.AUTO;
        Matcher matcher = DIMENSION.matcher(token);
        if (matcher.matches()) {
            float n = Float.parseFloat(matcher.group(1));
            String unit = matcher.group(2);
            if (unit != null) return dimension(n, unit);
            if (n == 0) return Length.ZERO;
        } else if (token.endsWith(")") && !token.startsWith("(")) {
            return new MathParser(token, matcher).parse();
        }
        throw new IllegalArgumentException("Expected a length: " + value);
    }

    private static Length dimension(float n, String unit) {
        if (unit.equals("px")) return Length.px(n);
        if (unit.equals("%")) return Length.percent(n);
        Context c = CURRENT.get();
        return Length.px(n * switch (unit) {
            case "em" -> c.em;
            case "rem" -> c.rem;
            case "ch" -> c.ch;
            case "vw" -> c.width / 100f;
            case "vh" -> c.height / 100f;
            case "vmin" -> Math.min(c.width, c.height) / 100f;
            case "vmax" -> Math.max(c.width, c.height) / 100f;
            default -> throw new IllegalArgumentException("Unknown length unit: " + unit);
        });
    }

    /** A scalar may multiply a length, but cannot be added to one. */
    private record Value(Length length, float scalar) {
        Value(Length length) { this(length, 0); }
        Value(float scalar) {
            this(null, scalar);
            if (!Float.isFinite(scalar)) throw new IllegalArgumentException("Non-finite GCSS number");
        }

        Value scale(float factor) {
            return length == null ? new Value(scalar * factor) : new Value(length.times(factor));
        }

        Value combine(char operation, Value other) {
            if ((length == null) != (other.length == null)) throw new IllegalArgumentException("Incompatible GCSS math units");
            if (length == null) {
                return new Value(switch (operation) {
                    case '<' -> Math.min(scalar, other.scalar);
                    case '>' -> Math.max(scalar, other.scalar);
                    default -> scalar + other.scalar;
                });
            }
            return new Value(switch (operation) {
                case '<' -> length.min(other.length);
                case '>' -> length.max(other.length);
                default -> length.plus(other.length);
            });
        }
    }

    private static final class MathParser {
        private final String text;
        private final Matcher number;
        private int position;
        private int depth;
        private int terms;

        MathParser(String text, Matcher number) {
            this.text = text;
            this.number = number;
        }

        Length parse() {
            Value value = atom();
            if (position != text.length() || value.length == null) throw invalid();
            return value.length;
        }

        private Value sum() {
            Value value = product();
            while (position < text.length() && (text.charAt(position) == '+' || text.charAt(position) == '-')) {
                char sign = text.charAt(position++);
                if (!Character.isWhitespace(text.charAt(position - 2)) || !space()) throw invalid();
                Value right = product();
                value = value.combine('+', sign == '-' ? right.scale(-1) : right);
            }
            return value;
        }

        private Value product() {
            Value value = atom();
            space();
            while (position < text.length() && (text.charAt(position) == '*' || text.charAt(position) == '/')) {
                char op = text.charAt(position++);
                Value right = atom();
                if (op == '/') {
                    if (right.length != null || right.scalar == 0) throw invalid();
                    value = value.scale(1 / right.scalar);
                } else if (right.length == null) value = value.scale(right.scalar);
                else if (value.length == null) value = right.scale(value.scalar);
                else throw invalid();
                space();
            }
            return value;
        }

        private Value atom() {
            if (++terms > 256) throw invalid();
            space();
            if (number.region(position, text.length()).lookingAt()) {
                position = number.end();
                float n = Float.parseFloat(number.group(1));
                String unit = number.group(2);
                return unit == null ? new Value(n) : new Value(dimension(n, unit));
            }
            if (++depth > 32) throw invalid();
            int start = position;
            while (position < text.length() && Character.isLetter(text.charAt(position))) position++;
            String function = text.substring(start, position);
            if (!take('(')) throw invalid();
            Value result = sum();
            switch (function) {
                case "", "calc" -> { }
                case "min", "max" -> {
                    char op = function.equals("min") ? '<' : '>';
                    while (take(',')) result = result.combine(op, sum());
                }
                case "clamp" -> {
                    if (!take(',')) throw invalid();
                    Value center = sum();
                    if (!take(',')) throw invalid();
                    result = result.combine('>', center.combine('<', sum()));
                }
                default -> throw invalid();
            }
            if (!take(')')) throw invalid();
            depth--;
            return result;
        }

        private boolean space() {
            int start = position;
            while (position < text.length() && Character.isWhitespace(text.charAt(position))) position++;
            return start != position;
        }

        private boolean take(char c) {
            if (position >= text.length() || text.charAt(position) != c) return false;
            position++;
            return true;
        }

        private IllegalArgumentException invalid() {
            return new IllegalArgumentException("Invalid GCSS math expression at " + position + ": " + text);
        }
    }
}
