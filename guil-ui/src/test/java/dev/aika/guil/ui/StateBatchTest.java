package dev.aika.guil.ui;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class StateBatchTest {
    @Test
    void observerUpdatesCoalesceWithStatesStillWaitingToNotify() {
        AtomicReference<State<Integer>> first = new AtomicReference<>();
        AtomicReference<State<Integer>> second = new AtomicReference<>();
        List<Integer> received = new ArrayList<>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            first.set(scope.useState(0));
            second.set(scope.useState(0));
            return Ui.custom().bind(first.get(), value -> second.get().set(value * 2))
                .bind(second.get(), received::add);
        }, new TestHost(), 50, 20)) {
            runtime.batch(() -> {
                first.get().set(2);
                second.get().set(3);
            });
            assertEquals(List.of(0, 4), received);
        }
    }

    @Test
    void nestedBatchNotifiesChangedStatesOnceWithLatestAndSkipsNetNoChange() {
        AtomicReference<State<Integer>> sourceRef = new AtomicReference<>();
        AtomicReference<State<Integer>> otherRef = new AtomicReference<>();
        List<Integer> derivedValues = new ArrayList<>();
        List<Integer> derivedValuesSeenByOtherObserver = new ArrayList<>();

        UiRuntime runtime = new UiRuntime(scope -> {
            State<Integer> source = scope.useState(0);
            State<Integer> other = scope.useState(0);
            sourceRef.set(source);
            otherRef.set(other);
            State<Integer> first = scope.derived(source, value -> value * 10);
            State<Integer> second = scope.derived(first, value -> value + 1);
            UiNode observer = Ui.custom()
                .bind(other, ignored -> derivedValuesSeenByOtherObserver.add(second.get()))
                .bind(second, derivedValues::add);
            return observer;
        }, new TestHost(), 50, 20);

        assertEquals(List.of(1), derivedValues);
        assertEquals(List.of(1), derivedValuesSeenByOtherObserver);

        runtime.batch(() -> {
            // Queue the observer of another state before changing the source.
            otherRef.get().set(2);
            sourceRef.get().set(1);
            sourceRef.get().set(2);
            runtime.batch(() -> {
                otherRef.get().set(1);
            });
            sourceRef.get().set(3);
        });

        assertEquals(List.of(1, 31), derivedValues, "derived chain sees only the committed source value");
        assertEquals(List.of(1, 31), derivedValuesSeenByOtherObserver,
            "an earlier queued observer reads derived state already synchronized to the latest source");

        runtime.batch(() -> {
            sourceRef.get().set(4);
            sourceRef.get().set(3);
        });
        assertEquals(List.of(1, 31), derivedValues, "returning to the original value emits nothing");
        runtime.close();
    }

    @Test
    void failedActionStillCommitsStateAndPreservesTheActionFailure() {
        AtomicReference<State<Integer>> stateRef = new AtomicReference<>();
        List<Integer> values = new ArrayList<>();
        UiRuntime runtime = new UiRuntime(scope -> {
            State<Integer> state = scope.useState(1);
            stateRef.set(state);
            return Ui.custom().bind(state, values::add);
        }, new TestHost(), 50, 20);

        IllegalStateException failure = new IllegalStateException("batch action failed");
        IllegalStateException thrown = assertThrows(IllegalStateException.class, () -> runtime.batch(() -> {
            stateRef.get().set(2);
            throw failure;
        }));

        assertSame(failure, thrown);
        assertEquals(List.of(1, 2), values, "the latest value is published while unwinding a failed batch");
        runtime.close();
    }

    @Test
    void ordinaryWritesRemainSynchronousAndSourceObserversSeeUpdatedDerivedValues() {
        AtomicReference<State<Integer>> sourceRef = new AtomicReference<>();
        List<Integer> readsFromSourceObserver = new ArrayList<>();
        UiRuntime runtime = new UiRuntime(scope -> {
            State<Integer> source = scope.useState(0);
            sourceRef.set(source);
            State<Integer> derived = scope.derived(source, value -> value + 1);
            return Ui.custom().bind(source, ignored -> readsFromSourceObserver.add(derived.get()));
        }, new TestHost(), 50, 20);

        sourceRef.get().set(4);
        assertEquals(List.of(1, 5), readsFromSourceObserver,
            "derived values and observers update before an ordinary set returns");
        runtime.close();
    }

    @Test
    void batchRemainsOwnerThreadConfined() throws InterruptedException {
        UiRuntime runtime = new UiRuntime(scope -> Ui.custom(), new TestHost(), 20, 20);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread otherThread = new Thread(() -> {
            try {
                runtime.batch(() -> { });
            } catch (Throwable ex) {
                failure.set(ex);
            }
        });
        otherThread.start();
        otherThread.join();
        assertInstanceOf(IllegalStateException.class, failure.get());
        runtime.close();
    }

    @Test
    void derivedStateRejectsForeignRuntimeSources() {
        AtomicReference<State<Integer>> foreignRef = new AtomicReference<>();
        UiRuntime owner = new UiRuntime(scope -> {
            foreignRef.set(scope.useState(1));
            return Ui.custom();
        }, new TestHost(), 20, 20);

        assertThrows(IllegalArgumentException.class, () -> new UiRuntime(
            scope -> {
                scope.derived(foreignRef.get(), value -> value + 1);
                return Ui.custom();
            }, new TestHost(), 20, 20));
        owner.close();
    }

    private static final class TestHost implements UiHost {
        @Override public TextMeasurer textMeasurer() { return text -> new dev.aika.guil.Size(text.length(), 1); }
    }
}
