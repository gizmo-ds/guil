package dev.aika.guil.ui;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

final class RuntimeScope implements UiScope {
    final UiRuntime runtime;
    final RuntimeScope scheduler;
    private final List<StateImpl<?>> states = new ArrayList<>();
    private final List<Runnable> cleanups = new ArrayList<>();
    private final Map<StateImpl<?>, Object> pendingChanges;
    private final Set<AnimatedState> playing;
    private AnimatedState[] animationSnapshot;
    private long nextStateIndex;
    private boolean mounting = true;
    private boolean disposed;
    private boolean flushing;
    private int batchDepth;

    RuntimeScope(UiRuntime runtime) {
        this.runtime = runtime;
        scheduler = this;
        pendingChanges = new LinkedHashMap<>();
        playing = new LinkedHashSet<>();
    }

    RuntimeScope(RuntimeScope scheduler) {
        this.scheduler = scheduler;
        runtime = scheduler.runtime;
        pendingChanges = scheduler.pendingChanges;
        playing = scheduler.playing;
    }

    long nextStateIndex() { return scheduler.nextStateIndex++; }

    boolean isDisposed() { return disposed; }

    private void checkMount(String what) {
        runtime.checkThread();
        if (!mounting) throw new IllegalStateException(what + " is only available while mounting");
    }

    @Override
    public <T> State<T> state(T initialValue) {
        checkMount("state()");
        MutableStateImpl<T> state = new MutableStateImpl<>(this, initialValue);
        states.add(state);
        return state;
    }

    @Override
    public <A, B> ReadOnlyState<B> derived(ReadOnlyState<A> source, Function<A, B> derive) {
        checkMount("derived()");
        StateImpl<A> first = sourceOf(source);
        Objects.requireNonNull(derive, "derive must not be null");
        return derived(List.of(first), () -> derive.apply(first.get()));
    }

    @Override
    public <A, B, C> ReadOnlyState<C> derived(
        ReadOnlyState<A> first, ReadOnlyState<B> second, BiFunction<A, B, C> derive
    ) {
        checkMount("derived()");
        Objects.requireNonNull(derive, "derive must not be null");
        StateImpl<A> a = sourceOf(first);
        StateImpl<B> b = sourceOf(second);
        return derived(List.of(a, b), () -> derive.apply(a.get(), b.get()));
    }

    @Override
    public <A, B, C, D> ReadOnlyState<D> derived(
        ReadOnlyState<A> first, ReadOnlyState<B> second, ReadOnlyState<C> third,
        TriFunction<A, B, C, D> derive
    ) {
        checkMount("derived()");
        Objects.requireNonNull(derive, "derive must not be null");
        StateImpl<A> a = sourceOf(first);
        StateImpl<B> b = sourceOf(second);
        StateImpl<C> c = sourceOf(third);
        return derived(List.of(a, b, c), () -> derive.apply(a.get(), b.get(), c.get()));
    }

    private <T> StateImpl<T> sourceOf(ReadOnlyState<T> source) {
        Objects.requireNonNull(source, "source must not be null");
        if (source instanceof StateImpl<T> state && state.belongsTo(runtime)) return state;
        throw new IllegalArgumentException("Source state must belong to this UiRuntime");
    }

    private <T> ReadOnlyState<T> derived(List<StateImpl<?>> sources, Supplier<T> compute) {
        StateImpl<T> result = new StateImpl<>(this, compute.get());
        result.deriveFrom(sources, compute);
        states.add(result);
        return result;
    }

    @Override
    public AnimatedDouble animated(double initialValue, Motion motion) {
        checkMount("animated()");
        AnimatedState state = new AnimatedState(initialValue, motion);
        states.add(state);
        return state;
    }

    @Override
    public AnimatedOverlay animatedModal(Supplier<UiNode> content, int x, int y, Presence presence) {
        if (disposed) throw new IllegalStateException("UiScope is disposed");
        AnimatedOverlay overlay = runtime.animatedModal(content, x, y, presence);
        if (scheduler != this) cleanups.add(overlay::dispose);
        return overlay;
    }

    // Keep stopped tracks in the frame queue; publishing here could re-enter their observers.
    void finishAnimations() {
        for (AnimatedState state : playing) state.track.stop();
    }

    void advanceAnimations(long now) {
        int count = playing.size();
        if (count == 0) return;
        if (animationSnapshot == null || animationSnapshot.length < count) {
            animationSnapshot = new AnimatedState[count];
        }
        // Publishing can change which animations are playing during this frame.
        playing.toArray(animationSnapshot);
        batchDepth++;
        Throwable failure = null;
        try {
            for (int i = 0; i < count; i++) {
                AnimatedState state = animationSnapshot[i];
                if (!playing.contains(state)) continue;
                if (state.track.active()) state.track.advance(now);
                else state.track.finish();
                state.publish();
            }
        } catch (RuntimeException | Error ex) {
            failure = ex;
            throw ex;
        } finally {
            Arrays.fill(animationSnapshot, 0, count, null);
            endBatch(failure);
        }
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
            endBatch(failure);
        }
    }

    private void endBatch(Throwable failure) {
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

    void changed(StateImpl<?> state, Object previousValue) {
        publish(state, previousValue, propagate(state));
    }

    /**
     * Publishes the changed graph in post-order, matching the old recursive behavior:
     * changed dependents notify in registration order before their source, and each
     * changed derived state is published once even when a diamond reaches it twice.
     */
    private void publish(StateImpl<?> state, Object previousValue, Map<StateImpl<?>, Object> changed) {
        if (!changed.isEmpty()) {
            for (StateImpl<?> dependent : List.copyOf(state.dependents())) {
                if (changed.containsKey(dependent)) publish(dependent, changed.remove(dependent), changed);
            }
        }
        if (batchDepth > 0 || flushing) {
            if (!pendingChanges.containsKey(state)) pendingChanges.put(state, previousValue);
        } else {
            state.notifyObservers();
        }
    }

    /**
     * Recomputes derived states in creation order. Sources are always created before their
     * dependents, so a diamond is computed once with every branch already up to date.
     */
    private Map<StateImpl<?>, Object> propagate(StateImpl<?> state) {
        if (state.dependents().isEmpty()) return Map.of();
        TreeSet<StateImpl<?>> dirty = new TreeSet<>(Comparator.comparingLong(derived -> derived.index));
        dirty.addAll(state.dependents());
        Map<StateImpl<?>, Object> changed = null;
        StateImpl<?> next;
        while ((next = dirty.pollFirst()) != null) {
            Object previous = next.value();
            if (next.refresh()) {
                if (changed == null) changed = new HashMap<>();
                changed.put(next, previous);
                dirty.addAll(next.dependents());
            }
        }
        return changed == null ? Map.of() : changed;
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
        checkMount("onDispose()");
        cleanups.add(Objects.requireNonNull(cleanup, "cleanup must not be null"));
    }

    UiNode mount(Element element) {
        try {
            UiNode node = Objects.requireNonNull(element.mount(this), "Element.mount() returned null");
            if (node.parent != null || node.runtime != null) {
                throw new IllegalArgumentException("Element.mount() must return a detached UI tree");
            }
            return node;
        } finally {
            mounting = false;
        }
    }

    void dispose() {
        if (disposed) return;
        mounting = false;
        disposed = true;
        for (StateImpl<?> state : states) {
            pendingChanges.remove(state);
            playing.remove(state);
            state.clearObservers();
        }
        Throwable failure = null;
        for (int i = cleanups.size() - 1; i >= 0; i--) {
            failure = UiRuntime.cleanup(failure, cleanups.get(i));
        }
        cleanups.clear();
        states.clear();
        UiRuntime.rethrow(failure);
    }

    private static final class MutableStateImpl<T> extends StateImpl<T> implements State<T> {
        MutableStateImpl(RuntimeScope scope, T value) { super(scope, value); }
        @Override public void set(T value) { update(value); }
    }

    private final class AnimatedState extends StateImpl<Double> implements AnimatedDouble {
        private final MotionTrack track;
        private final Motion motion;

        AnimatedState(double initialValue, Motion motion) {
            super(RuntimeScope.this, initialValue);
            this.motion = Objects.requireNonNull(motion, "motion must not be null");
            track = new MotionTrack(initialValue);
        }

        @Override
        public void animateTo(double target) {
            checkMutation();
            if (runtime.motionPreference() != MotionPreference.FULL) {
                defer(target);
                return;
            }
            track.retarget(target, motion, runtime.nanoTime());
            publish();
        }

        private void defer(double target) {
            track.deferTarget(target);
            playing.add(this);
        }

        @Override
        public void snapTo(double value) {
            checkMutation();
            track.snapTo(value);
            publish();
        }

        @Override
        public void play(Keyframes keyframes) {
            checkMutation();
            Objects.requireNonNull(keyframes, "keyframes must not be null");
            if (runtime.motionPreference() != MotionPreference.FULL) {
                var frames = keyframes.frames();
                defer(frames.get(frames.size() - 1).value());
                return;
            }
            track.play(keyframes, runtime.nanoTime());
            publish();
        }

        @Override
        public boolean isAnimating() {
            runtime.checkThread();
            return playing.contains(this);
        }

        private void checkMutation() {
            runtime.checkUserMutation();
            if (disposed) throw new IllegalStateException("UiScope is disposed");
        }

        private void publish() {
            if (track.active()) playing.add(this);
            else playing.remove(this);
            update(track.value());
        }
    }
}

class StateImpl<T> implements ReadOnlyState<T> {
    final long index;
    private final RuntimeScope scope;
    private final List<Consumer<T>> observers = new ArrayList<>();
    private final List<StateImpl<?>> dependents = new ArrayList<>();
    private List<StateImpl<?>> sources;
    private Supplier<T> recompute;
    private T value;

    StateImpl(RuntimeScope scope, T value) {
        this.scope = scope;
        this.index = scope.nextStateIndex();
        this.value = value;
    }

    @Override
    public T get() {
        scope.runtime.checkStateAccess();
        return value;
    }

    void update(T next) {
        scope.runtime.checkUserMutation();
        if (Objects.equals(value, next)) return;
        T previous = value;
        value = next;
        if (!scope.isDisposed()) scope.scheduler.changed(this, previous);
    }

    void addObserver(Consumer<T> observer) {
        scope.runtime.checkStateAccess();
        observers.add(observer);
    }

    void removeObserver(Consumer<T> observer) {
        observers.remove(observer);
    }

    void deriveFrom(List<StateImpl<?>> sources, Supplier<T> compute) {
        this.sources = sources;
        recompute = compute;
        for (StateImpl<?> source : sources) source.dependents.add(this);
    }

    List<StateImpl<?>> dependents() { return dependents; }
    T value() { return value; }

    /** Recomputes a derived value; returns whether it changed. */
    boolean refresh() {
        T next = recompute.get();
        if (Objects.equals(value, next)) return false;
        value = next;
        return true;
    }

    void notifyObservers() {
        T notifiedValue = value;
        for (Consumer<T> observer : List.copyOf(observers)) observer.accept(notifiedValue);
    }

    boolean belongsTo(UiRuntime owner) { return scope.runtime == owner && !scope.isDisposed(); }

    void clearObservers() {
        observers.clear();
        dependents.clear();
        if (sources != null) {
            for (StateImpl<?> source : sources) source.dependents.remove(this);
            sources = null;
            recompute = null;
        }
    }
}
