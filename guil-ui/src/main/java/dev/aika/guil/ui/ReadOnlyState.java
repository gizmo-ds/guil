package dev.aika.guil.ui;

/** A readable reactive value retained by a mounted UI. */
public interface ReadOnlyState<T> {
    T get();
}
