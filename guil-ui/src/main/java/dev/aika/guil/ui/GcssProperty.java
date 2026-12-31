package dev.aika.guil.ui;

import java.util.Objects;
import java.util.function.Function;

/** A typed extension to the style vocabulary. GCSS variables ({@code --*}) need no registration. */
public final class GcssProperty<T> {
    public enum Impact { PAINT, LAYOUT }

    private final String name;
    private final Function<String, T> decoder;
    private final T initial;
    private final boolean inherited;
    private final Impact impact;

    private GcssProperty(Builder<T> builder) {
        name = builder.name;
        decoder = builder.decoder;
        initial = Objects.requireNonNull(builder.initial, "An initial value is required for " + name);
        inherited = builder.inherited;
        impact = builder.impact;
    }

    /** The decoder should return immutable values and reject invalid input with IllegalArgumentException. */
    public static <T> Builder<T> builder(String name, Function<String, T> decoder) {
        return new Builder<>(name, decoder);
    }

    public String name() { return name; }
    public T initial() { return initial; }
    public boolean inherited() { return inherited; }
    public Impact impact() { return impact; }
    public boolean affectsLayout() { return impact == Impact.LAYOUT; }

    T decode(String value) {
        T result = decoder.apply(value);
        if (result == null) throw new IllegalArgumentException("Invalid value for " + name);
        return result;
    }

    /** Properties default to non-inherited and paint-only. */
    public static final class Builder<T> {
        private final String name;
        private final Function<String, T> decoder;
        private T initial;
        private boolean inherited;
        private Impact impact = Impact.PAINT;

        private Builder(String name, Function<String, T> decoder) {
            this.name = GcssParser.extensionName(name);
            this.decoder = Objects.requireNonNull(decoder, "decoder");
        }

        public Builder<T> initial(T value) {
            initial = Objects.requireNonNull(value, "initial");
            return this;
        }

        public Builder<T> inherited(boolean value) {
            inherited = value;
            return this;
        }

        public Builder<T> affects(Impact value) {
            impact = Objects.requireNonNull(value, "impact");
            return this;
        }

        public GcssProperty<T> build() { return new GcssProperty<>(this); }
    }
}
