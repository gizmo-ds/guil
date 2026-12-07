package dev.aika.guil;

import java.util.OptionalDouble;

/** Single-axis available space constraint: either a finite pixel limit ({@link Definite}) or an {@link Intrinsic} probe. */
public sealed interface AvailableSpace permits AvailableSpace.Definite, AvailableSpace.Intrinsic {

    default boolean isDefinite() {
        return this instanceof Definite;
    }

    default float orElse(float fallback) {
        return this instanceof Definite d ? d.value() : fallback;
    }

    default OptionalDouble toOptional() {
        return this instanceof Definite d ? OptionalDouble.of(d.value()) : OptionalDouble.empty();
    }

    record Definite(float value) implements AvailableSpace {
        public Definite {
            if (!Float.isFinite(value)) {
                throw new IllegalArgumentException("AvailableSpace.Definite value must be finite: " + value);
            }
        }
    }

    enum Intrinsic implements AvailableSpace {
        MIN_CONTENT,
        MAX_CONTENT
    }

    static Definite available(float value) {
        return new Definite(value);
    }

    static Intrinsic minContent() {
        return Intrinsic.MIN_CONTENT;
    }

    static Intrinsic maxContent() {
        return Intrinsic.MAX_CONTENT;
    }
}
