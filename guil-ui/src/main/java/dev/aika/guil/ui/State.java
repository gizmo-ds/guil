package dev.aika.guil.ui;

/** Mutable value retained by a mounted UI. */
public interface State<T> {
    T get();

    void set(T value);
}
