package dev.aika.guil;

import java.util.Objects;

/** CSS Grid item placement on a single boundary: {@code auto}, 1-based/negative line index, named line, or span. */
public final class GridPlacement {

    public enum Kind {
        AUTO,
        LINE,
        NAMED_LINE,
        SPAN,
        NAMED_SPAN
    }

    private static final GridPlacement AUTO = new GridPlacement(Kind.AUTO, 0, null);

    private final Kind kind;
    private final int value;
    private final String name;

    private GridPlacement(Kind kind, int value, String name) {
        this.kind = kind;
        this.value = value;
        this.name = name;
    }

    public static GridPlacement auto() {
        return AUTO;
    }

    /** Non-zero 1-based line index (negative counts from the end of the explicit grid). */
    public static GridPlacement line(int index) {
        if (index == 0) {
            throw new IllegalArgumentException("Grid line index must not be 0");
        }
        return new GridPlacement(Kind.LINE, index, null);
    }

    /** Non-zero 1-based occurrence of a named line (negative counts from the end). */
    public static GridPlacement namedLine(String name, int occurrence) {
        if (occurrence == 0) {
            throw new IllegalArgumentException("Named grid line occurrence must not be 0");
        }
        return lineWithName(name, occurrence);
    }

    /** A bare CSS identifier, which looks for a matching area edge before the first named line. */
    public static GridPlacement namedLine(String name) {
        return lineWithName(name, 0);
    }

    private static GridPlacement lineWithName(String name, int occurrence) {
        if (name == null || name.isEmpty()) {
            throw new IllegalArgumentException("Grid line name must not be null or empty");
        }
        return new GridPlacement(Kind.NAMED_LINE, occurrence, name);
    }

    public static GridPlacement span(int count) {
        if (count <= 0) {
            throw new IllegalArgumentException("Grid span count must be positive: " + count);
        }
        return new GridPlacement(Kind.SPAN, count, null);
    }

    public static GridPlacement namedSpan(String name, int count) {
        if (name == null || name.isEmpty()) {
            throw new IllegalArgumentException("Grid span line name must not be null or empty");
        }
        if (count <= 0) {
            throw new IllegalArgumentException("Named grid span count must be positive: " + count);
        }
        return new GridPlacement(Kind.NAMED_SPAN, count, name);
    }

    public Kind kind() {
        return kind;
    }

    public int value() {
        return value;
    }

    public String name() {
        return name;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof GridPlacement other)) return false;
        return kind == other.kind && value == other.value && Objects.equals(name, other.name);
    }

    @Override
    public int hashCode() {
        return Objects.hash(kind, value, name);
    }

    @Override
    public String toString() {
        if (kind == Kind.AUTO) return "auto";
        if (kind == Kind.LINE) return Integer.toString(value);
        if (kind == Kind.NAMED_LINE) return value == 0 ? name : name + " " + value;
        if (kind == Kind.SPAN) return "span " + value;
        return "span " + value + " " + name;
    }
}
