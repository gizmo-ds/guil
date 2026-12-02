package dev.aika.guil;

import java.util.Objects;

/**
 * Immutable CSS Grid item placement value for a single line or span.
 */
public final class GridPlacement {

    /**
     * Placement kind.
     */
    public enum Kind {
        /**
         * Automatic placement.
         */
        AUTO,
        /**
         * Explicit numeric grid line (1-based positive or negative from end, never 0).
         */
        LINE,
        /**
         * Named grid line with 1-based positive or negative occurrence.
         */
        NAMED_LINE,
        /**
         * Numeric span count (positive).
         */
        SPAN,
        /**
         * Named span count (positive).
         */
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

    /**
     * Returns {@code auto} placement.
     *
     * @return {@code auto} placement
     */
    public static GridPlacement auto() {
        return AUTO;
    }

    /**
     * Creates a numbered grid line placement (1-based positive, or negative from end).
     *
     * @param index non-zero line index
     * @return line placement
     */
    public static GridPlacement line(int index) {
        if (index == 0) {
            throw new IllegalArgumentException("Grid line index must not be 0");
        }
        return new GridPlacement(Kind.LINE, index, null);
    }

    /**
     * Creates a named grid line placement.
     *
     * @param name       line name
     * @param occurrence non-zero 1-based occurrence (negative searches from end)
     * @return named line placement
     */
    public static GridPlacement namedLine(String name, int occurrence) {
        if (name == null || name.isEmpty()) {
            throw new IllegalArgumentException("Grid line name must not be null or empty");
        }
        if (occurrence == 0) {
            throw new IllegalArgumentException("Named grid line occurrence must not be 0");
        }
        return new GridPlacement(Kind.NAMED_LINE, occurrence, name);
    }

    /**
     * Creates a numeric span placement.
     *
     * @param count positive span count
     * @return span placement
     */
    public static GridPlacement span(int count) {
        if (count <= 0) {
            throw new IllegalArgumentException("Grid span count must be positive: " + count);
        }
        return new GridPlacement(Kind.SPAN, count, null);
    }

    /**
     * Creates a named span placement.
     *
     * @param name  line name
     * @param count positive occurrence count
     * @return named span placement
     */
    public static GridPlacement namedSpan(String name, int count) {
        if (name == null || name.isEmpty()) {
            throw new IllegalArgumentException("Grid span line name must not be null or empty");
        }
        if (count <= 0) {
            throw new IllegalArgumentException("Named grid span count must be positive: " + count);
        }
        return new GridPlacement(Kind.NAMED_SPAN, count, name);
    }

    /**
     * Returns the placement kind.
     *
     * @return kind
     */
    public Kind kind() {
        return kind;
    }

    /**
     * Returns the numeric line index, occurrence, or span count (0 for {@link Kind#AUTO}).
     *
     * @return numeric value
     */
    public int value() {
        return value;
    }

    /**
     * Returns the line name for named placements, or {@code null} otherwise.
     *
     * @return line name or {@code null}
     */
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
        return switch (kind) {
            case AUTO -> "auto";
            case LINE -> Integer.toString(value);
            case NAMED_LINE -> name + " " + value;
            case SPAN -> "span " + value;
            case NAMED_SPAN -> "span " + value + " " + name;
        };
    }
}
