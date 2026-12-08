package dev.aika.guil.ui;

/** Mutable value retained by a mounted UI. */
public interface State<T> extends ReadOnlyState<T> {
    void set(T value);
}
