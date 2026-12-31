package dev.aika.guil.ui;

import java.util.Locale;
import java.util.regex.Pattern;

/** GCSS progress functions, independent of the Java API's polynomial easings. */
interface GcssTiming {
    GcssTiming LINEAR = t -> t;
    GcssTiming EASE = new Bezier(.25, .1, .25, 1);
    GcssTiming IN = new Bezier(.42, 0, 1, 1);
    GcssTiming OUT = new Bezier(0, 0, .58, 1);
    GcssTiming IN_OUT = new Bezier(.42, 0, .58, 1);
    Pattern NUMBER = Pattern.compile("[+-]?(?:[0-9]*\\.)?[0-9]+(?:[eE][+-]?[0-9]+)?");

    double apply(double progress);

    static double number(String token) {
        if (NUMBER.matcher(token).matches()) {
            double value = Double.parseDouble(token);
            if (Double.isFinite(value)) return value;
        }
        throw new IllegalArgumentException("Invalid GCSS number: " + token);
    }

    static GcssTiming parse(String value) {
        String token = value.toLowerCase(Locale.ROOT);
        return switch (token) {
            case "linear" -> LINEAR;
            case "ease" -> EASE;
            case "ease-in" -> IN;
            case "ease-out" -> OUT;
            case "ease-in-out" -> IN_OUT;
            case "step-start" -> new Steps(1, 1, 1);
            case "step-end" -> new Steps(1, 0, 1);
            default -> {
                if (token.startsWith("cubic-bezier(") && token.endsWith(")")) {
                    String[] parts = token.substring(13, token.length() - 1).split(",", -1);
                    if (parts.length != 4) throw new IllegalArgumentException("Expected four coordinates: " + value);
                    yield new Bezier(number(parts[0].strip()), number(parts[1].strip()),
                        number(parts[2].strip()), number(parts[3].strip()));
                }
                if (token.startsWith("steps(") && token.endsWith(")")) {
                    String[] parts = token.substring(6, token.length() - 1).split(",", -1);
                    int count = Integer.parseInt(parts[0].strip());
                    if (count <= 0 || parts.length > 2) throw new IllegalArgumentException("Invalid steps: " + value);
                    yield switch (parts.length == 1 ? "end" : parts[1].strip()) {
                        case "start", "jump-start" -> new Steps(count, 1, count);
                        case "end", "jump-end" -> new Steps(count, 0, count);
                        case "jump-both" -> new Steps(count, 1, count + 1.0);
                        case "jump-none" -> {
                            if (count == 1) throw new IllegalArgumentException("jump-none requires at least two steps");
                            yield new Steps(count, 0, count - 1);
                        }
                        default -> throw new IllegalArgumentException("Invalid step position: " + value);
                    };
                }
                yield null;
            }
        };
    }

    record Steps(int count, int offset, double jumps) implements GcssTiming {
        @Override public double apply(double t) {
            return Math.min(1, (Math.floor(t * count) + offset) / jumps);
        }
    }

    record Bezier(double x1, double y1, double x2, double y2) implements GcssTiming {
        public Bezier {
            if (x1 < 0 || x1 > 1 || x2 < 0 || x2 > 1) {
                throw new IllegalArgumentException("Bezier x coordinates must be in [0, 1]");
            }
        }

        @Override public double apply(double t) {
            if (t == 0 || t == 1) return t;
            // Invert the monotone x curve, including curves with a horizontal tangent.
            double lo = 0, hi = 1;
            for (int i = 0; i < 30; i++) {
                double mid = (lo + hi) / 2;
                double x = coordinate(mid, x1, x2);
                if (x == t) return coordinate(mid, y1, y2);
                if (x < t) lo = mid;
                else hi = mid;
            }
            return coordinate((lo + hi) / 2, y1, y2);
        }

        private static double coordinate(double t, double a, double b) {
            double u = 1 - t;
            return 3 * u * u * t * a + 3 * u * t * t * b + t * t * t;
        }
    }
}
