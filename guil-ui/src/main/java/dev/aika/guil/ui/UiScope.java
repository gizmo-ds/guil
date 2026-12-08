package dev.aika.guil.ui;

import java.util.function.Function;

/** State and cleanup facilities available while an {@link Element} is mounted. */
public interface UiScope {
    <T> State<T> useState(T initialValue);

    /** Creates a state whose value stays synchronized with {@code source}. */
    <A, B> State<B> derived(State<A> source, Function<A, B> derive);

    void onDispose(Runnable cleanup);
}
