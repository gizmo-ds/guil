package dev.aika.guil.ui;

import dev.aika.guil.ui.animation.AnimatedDouble;
import dev.aika.guil.ui.animation.Motion;
import dev.aika.guil.ui.animation.Presence;

import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Registers state and cleanup during {@link Element#mount(UiScope)}.
 * Derived functions should only compute a value from their inputs.
 */
public interface UiScope {
    /** Creates a mutable state that can be read and updated after mounting. */
    <T> State<T> state(T initialValue);

    /** Creates a read-only state computed from the current value of {@code source}. */
    <A, B> ReadOnlyState<B> derived(ReadOnlyState<A> source, Function<A, B> derive);

    /** Creates a read-only state computed from the current values of two sources. */
    <A, B, C> ReadOnlyState<C> derived(
        ReadOnlyState<A> first, ReadOnlyState<B> second, BiFunction<A, B, C> derive
    );

    /** Creates a read-only state computed from the current values of three sources. */
    <A, B, C, D> ReadOnlyState<D> derived(
        ReadOnlyState<A> first, ReadOnlyState<B> second, ReadOnlyState<C> third,
        TriFunction<A, B, C, D> derive
    );

    /** Creates a number that can be read by state bindings and animated after mounting. */
    AnimatedDouble animated(double initialValue, Motion motion);

    /** Declares a closed modal that can be opened after mounting. */
    AnimatedOverlay animatedModal(Supplier<UiNode> content, int x, int y, Presence presence);

    /** Registers cleanup to run when this scope's page is detached or the runtime closes. */
    void onDispose(Runnable cleanup);
}
