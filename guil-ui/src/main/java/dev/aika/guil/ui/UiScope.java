package dev.aika.guil.ui;

import java.util.function.Function;

/** Registers state and cleanup during {@link Element#mount(UiScope)}. */
public interface UiScope {
    /** Creates a mutable state that can be read and updated after mounting. */
    <T> State<T> state(T initialValue);

    /** Creates a read-only state computed from the current value of {@code source}. */
    <A, B> ReadOnlyState<B> derived(ReadOnlyState<A> source, Function<A, B> derive);

    /** Registers cleanup to run when the runtime is disposed. */
    void onDispose(Runnable cleanup);
}
