package dev.aika.guil.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

final class RuntimeScope implements UiScope {
    private final UiRuntime runtime;
    private final List<StateImpl<?>> states = new ArrayList<>();
    private final List<Runnable> cleanups = new ArrayList<>();
    private boolean mounting = true;

    RuntimeScope(UiRuntime runtime) { this.runtime = runtime; }

    @Override
    public <T> State<T> useState(T initialValue) {
        runtime.checkThread();
        if (!mounting) throw new IllegalStateException("useState() is only available while mounting");
        StateImpl<T> state = new StateImpl<>(runtime, initialValue);
        states.add(state);
        return state;
    }

    @Override
    public void onDispose(Runnable cleanup) {
        runtime.checkThread();
        if (!mounting) throw new IllegalStateException("onDispose() is only available while mounting");
        cleanups.add(Objects.requireNonNull(cleanup, "cleanup must not be null"));
    }

    void finishMount() { mounting = false; }

    void dispose() {
        mounting = false;
        for (StateImpl<?> state : states) state.clearObservers();
        Throwable failure = null;
        for (int i = cleanups.size() - 1; i >= 0; i--) {
            try {
                cleanups.get(i).run();
            } catch (RuntimeException | Error ex) {
                if (failure == null) failure = ex;
                else failure.addSuppressed(ex);
            }
        }
        cleanups.clear();
        states.clear();
        if (failure instanceof RuntimeException runtimeException) throw runtimeException;
        if (failure instanceof Error error) throw error;
    }
}

final class StateImpl<T> implements State<T> {
    private final UiRuntime runtime;
    private final List<Consumer<T>> observers = new ArrayList<>();
    private T value;

    StateImpl(UiRuntime runtime, T value) {
        this.runtime = runtime;
        this.value = value;
    }

    @Override
    public T get() {
        runtime.checkStateAccess();
        return value;
    }

    @Override
    public void set(T next) {
        runtime.checkStateAccess();
        runtime.checkUserMutation();
        if (Objects.equals(value, next)) return;
        value = next;
        for (Consumer<T> observer : List.copyOf(observers)) observer.accept(next);
    }

    Runnable observe(Consumer<T> observer) {
        Objects.requireNonNull(observer, "observer must not be null");
        observers.add(observer);
        return () -> observers.remove(observer);
    }

    boolean belongsTo(UiRuntime owner) { return runtime == owner; }

    void clearObservers() { observers.clear(); }
}
