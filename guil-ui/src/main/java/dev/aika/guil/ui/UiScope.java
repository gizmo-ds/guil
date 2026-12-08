package dev.aika.guil.ui;

import java.util.Objects;
import java.util.function.Function;

/** State and cleanup facilities available while an {@link Element} is mounted. */
public interface UiScope {
    <T> State<T> useState(T initialValue);

    /**
     * Creates a state whose value is derived from {@code source}. Implementations that cannot observe
     * state changes through their public API may keep source compatibility by using this default;
     * callers should then expect {@link UnsupportedOperationException}.
     */
    default <A, B> State<B> derived(State<A> source, Function<A, B> derive) {
        Objects.requireNonNull(source, "source must not be null");
        Objects.requireNonNull(derive, "derive must not be null");
        throw new UnsupportedOperationException("This UiScope does not support derived state");
    }

    void onDispose(Runnable cleanup);
}
