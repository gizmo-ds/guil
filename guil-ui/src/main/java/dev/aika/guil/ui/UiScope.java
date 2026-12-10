package dev.aika.guil.ui;

import dev.aika.guil.ui.animation.AnimatedDouble;
import dev.aika.guil.ui.animation.Motion;
import dev.aika.guil.ui.animation.Presence;

import java.util.function.Function;
import java.util.function.Supplier;

/** Registers state and cleanup during {@link Element#mount(UiScope)}. */
public interface UiScope {
    /** Creates a mutable state that can be read and updated after mounting. */
    <T> State<T> state(T initialValue);

    /** Creates a read-only state computed from the current value of {@code source}. */
    <A, B> ReadOnlyState<B> derived(ReadOnlyState<A> source, Function<A, B> derive);

    /** Creates a number that can be read by state bindings and animated after mounting. */
    default AnimatedDouble animated(double initialValue, Motion motion) {
        throw new UnsupportedOperationException("This UI scope does not support animation");
    }

    /** Declares a closed modal that can be opened after mounting. */
    default AnimatedOverlay animatedModal(Supplier<UiNode> content, int x, int y, Presence presence) {
        throw new UnsupportedOperationException("This UI scope does not support animated modals");
    }

    /** Registers cleanup to run when the runtime is disposed. */
    void onDispose(Runnable cleanup);
}
