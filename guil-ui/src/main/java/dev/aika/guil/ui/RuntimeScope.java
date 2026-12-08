package dev.aika.guil.ui;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

final class RuntimeScope implements UiScope {
    private final UiRuntime runtime;
    private final List<StateImpl<?>> states = new ArrayList<>();
    private final List<Runnable> cleanups = new ArrayList<>();
    private final Map<StateImpl<?>, Object> pendingChanges = new LinkedHashMap<>();
    private boolean mounting = true;
    private boolean disposed;
    private boolean flushing;
    private int batchDepth;

    RuntimeScope(UiRuntime runtime) { this.runtime = runtime; }

    @Override
    public <T> State<T> state(T initialValue) {
        runtime.checkThread();
        if (!mounting) throw new IllegalStateException("state() is only available during Element.mount()");
        MutableStateImpl<T> state = new MutableStateImpl<>(this, runtime, initialValue);
        states.add(state);
        return state;
    }

    @Override
    public <A, B> ReadOnlyState<B> derived(ReadOnlyState<A> source, Function<A, B> derive) {
        runtime.checkThread();
        if (!mounting) throw new IllegalStateException("derived() is only available while mounting");
        Objects.requireNonNull(source, "source must not be null");
        Objects.requireNonNull(derive, "derive must not be null");
        if (!(source instanceof StateImpl<A> sourceState) || !sourceState.belongsTo(runtime)) {
            throw new IllegalArgumentException("Source state must belong to this UiRuntime");
        }
        StateImpl<B> result = new StateImpl<>(this, runtime, derive.apply(sourceState.get()));
        states.add(result);
        sourceState.depend(value -> result.update(derive.apply(value)));
        return result;
    }

    /** Runs a nested-safe batch and notifies each changed state once on outer completion. */
    void batch(Runnable action) {
        batchDepth++;
        Throwable failure = null;
        try {
            action.run();
        } catch (RuntimeException | Error ex) {
            failure = ex;
            throw ex;
        } finally {
            batchDepth--;
            if (batchDepth == 0 && !disposed && !flushing) {
                try {
                    flushChanges();
                } catch (RuntimeException | Error ex) {
                    if (failure != null) failure.addSuppressed(ex);
                    else throw ex;
                }
            }
        }
    }

    void changed(StateImpl<?> state, Object previousValue) {
        state.updateDependents();
        if (batchDepth > 0 || flushing) {
            pendingChanges.putIfAbsent(state, previousValue);
        } else {
            state.notifyObservers();
        }
    }

    private void flushChanges() {
        flushing = true;
        try {
            while (!pendingChanges.isEmpty()) {
                Iterator<Map.Entry<StateImpl<?>, Object>> it = pendingChanges.entrySet().iterator();
                Map.Entry<StateImpl<?>, Object> change = it.next();
                it.remove();
                StateImpl<?> state = change.getKey();
                if (!Objects.equals(change.getValue(), state.value())) {
                    state.notifyObservers();
                }
            }
        } finally {
            flushing = false;
        }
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
        disposed = true;
        pendingChanges.clear();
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

    private static final class MutableStateImpl<T> extends StateImpl<T> implements State<T> {
        MutableStateImpl(RuntimeScope scope, UiRuntime runtime, T value) {
            super(scope, runtime, value);
        }

        @Override
        public void set(T value) {
            update(value);
        }
    }
}

class StateImpl<T> implements ReadOnlyState<T> {
    private final RuntimeScope scope;
    private final UiRuntime runtime;
    private final List<Consumer<T>> observers = new ArrayList<>();
    private final List<Consumer<T>> dependents = new ArrayList<>();
    private T value;

    StateImpl(RuntimeScope scope, UiRuntime runtime, T value) {
        this.scope = scope;
        this.runtime = runtime;
        this.value = value;
    }

    @Override
    public T get() {
        runtime.checkStateAccess();
        return value;
    }

    void update(T next) {
        runtime.checkUserMutation();
        if (Objects.equals(value, next)) return;
        T previous = value;
        value = next;
        scope.changed(this, previous);
    }

    Runnable observe(Consumer<T> observer) {
        runtime.checkStateAccess();
        Objects.requireNonNull(observer, "observer must not be null");
        observers.add(observer);
        return () -> observers.remove(observer);
    }

    void depend(Consumer<T> dependent) {
        dependents.add(dependent);
    }

    T value() { return value; }

    void updateDependents() {
        T updatedValue = value;
        for (Consumer<T> dependent : List.copyOf(dependents)) dependent.accept(updatedValue);
    }

    void notifyObservers() {
        T notifiedValue = value;
        for (Consumer<T> observer : List.copyOf(observers)) observer.accept(notifiedValue);
    }

    boolean belongsTo(UiRuntime owner) { return runtime == owner; }

    void clearObservers() {
        observers.clear();
        dependents.clear();
    }
}
