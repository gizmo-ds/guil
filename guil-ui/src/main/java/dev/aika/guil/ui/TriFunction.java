package dev.aika.guil.ui;

/** Computes a value from three inputs. */
@FunctionalInterface
public interface TriFunction<A, B, C, R> {
    R apply(A first, B second, C third);
}
