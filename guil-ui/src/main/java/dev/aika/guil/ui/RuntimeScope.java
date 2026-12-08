package dev.aika.guil.ui;

import java.util.ArrayList;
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
    public <T> State<T> useState(T initialValue) {
        runtime.checkThread();
        if (!mounting) throw new IllegalStateException("useState() is only available while mounting");
        StateImpl<T> state = new StateImpl<>(this, runtime, initialValue);
        states.add(state);
        return state;
    }

    @Override
    public <A, B> State<B> derived(State<A> source, Function<A, B> derive) {
        runtime.checkThread();
        if (!mounting) throw new IllegalStateException("derived() is only available while mounting");
        Objects.requireNonNull(source, "source must not be null");
        Objects.requireNonNull(derive, "derive must not be null");
        if (!(source instanceof StateImpl<?> rawSource) || !rawSource.belongsTo(runtime)) {
            throw new IllegalArgumentException("Source state must belong to this UiRuntime");
        }

        @SuppressWarnings("unchecked")
        StateImpl<A> sourceState = (StateImpl<A>) rawSource;
        StateImpl<B> result = new StateImpl<>(this, runtime, derive.apply(sourceState.get()));
        states.add(result);
        Runnable unsubscribe = sourceState.depend(value -> result.set(derive.apply(value)));
        cleanups.add(unsubscribe);
        return result;
    }

    /** Runs a nested-safe batch and notifies each changed state at most once on outer completion. */
    void batch(Runnable action) {
        Objects.requireNonNull(action, "action must not be null");
        runtime.checkUserMutation();
        if (disposed) throw new IllegalStateException("UiRuntime is closed");

        batchDepth++;
        Throwable failure = null;
        try {
            action.run();
        } catch (RuntimeException | Error ex) {
            failure = ex;
        } finally {
            batchDepth--;
            if (batchDepth == 0 && !disposed && !flushing) {
                try {
                    flushChanges();
                } catch (RuntimeException | Error ex) {
                    failure = combine(failure, ex);
                }
            }
        }
        rethrow(failure);
    }

    void changed(StateImpl<?> state, Object previousValue) {
        Throwable failure = null;
        try {
            state.updateDependents();
        } catch (RuntimeException | Error ex) {
            failure = ex;
        }
        if (batchDepth > 0 || flushing) {
            if (!pendingChanges.containsKey(state)) pendingChanges.put(state, previousValue);
        } else {
            try {
                state.notifyObservers();
            } catch (RuntimeException | Error ex) {
                failure = combine(failure, ex);
            }
        }
        rethrow(failure);
    }

    private void flushChanges() {
        Throwable failure = null;
        flushing = true;
        try {
            while (!pendingChanges.isEmpty()) {
                Map.Entry<StateImpl<?>, Object> change = pendingChanges.entrySet().iterator().next();
                StateImpl<?> state = change.getKey();
                Object initialValue = change.getValue();
                pendingChanges.remove(state);
                if (Objects.equals(initialValue, state.value())) continue;
                try {
                    state.notifyObservers();
                } catch (RuntimeException | Error ex) {
                    failure = combine(failure, ex);
                }
            }
        } finally {
            flushing = false;
        }
        rethrow(failure);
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

    static Throwable combine(Throwable first, Throwable next) {
        if (first == null) return next;
        if (first != next) first.addSuppressed(next);
        return first;
    }

    static void rethrow(Throwable failure) {
        if (failure instanceof RuntimeException runtimeException) throw runtimeException;
        if (failure instanceof Error error) throw error;
    }
}

final class StateImpl<T> implements State<T> {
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

    @Override
    public void set(T next) {
        runtime.checkStateAccess();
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

    Runnable depend(Consumer<T> dependent) {
        runtime.checkStateAccess();
        Objects.requireNonNull(dependent, "dependent must not be null");
        dependents.add(dependent);
        return () -> dependents.remove(dependent);
    }

    T value() { return value; }

    void updateDependents() {
        Throwable failure = null;
        T updatedValue = value;
        for (Consumer<T> dependent : List.copyOf(dependents)) {
            try {
                dependent.accept(updatedValue);
            } catch (RuntimeException | Error ex) {
                failure = RuntimeScope.combine(failure, ex);
            }
        }
        RuntimeScope.rethrow(failure);
    }

    void notifyObservers() {
        Throwable failure = null;
        T notifiedValue = value;
        for (Consumer<T> observer : List.copyOf(observers)) {
            try {
                observer.accept(notifiedValue);
            } catch (RuntimeException | Error ex) {
                failure = RuntimeScope.combine(failure, ex);
            }
        }
        RuntimeScope.rethrow(failure);
    }

    boolean belongsTo(UiRuntime owner) { return runtime == owner; }

    void clearObservers() {
        observers.clear();
        dependents.clear();
    }
}
