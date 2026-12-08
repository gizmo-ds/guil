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
            first.set(scope.state(0));
            second.set(scope.state(0));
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
            State<Integer> source = scope.state(0);
            State<Integer> other = scope.state(0);
            sourceRef.set(source);
            otherRef.set(other);
            ReadOnlyState<Integer> first = scope.derived(source, value -> value * 10);
            ReadOnlyState<Integer> second = scope.derived(first, value -> value + 1);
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
            State<Integer> state = scope.state(1);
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
            State<Integer> source = scope.state(0);
            sourceRef.set(source);
            ReadOnlyState<Integer> derived = scope.derived(source, value -> value + 1);
            return Ui.custom().bind(source, ignored -> readsFromSourceObserver.add(derived.get()));
        }, new TestHost(), 50, 20);

        sourceRef.get().set(4);
        assertEquals(List.of(1, 5), readsFromSourceObserver,
            "derived values and observers update before an ordinary set returns");
        runtime.close();
    }

    @Test
    void derivedStateIsReadOnlyAndDrivesOneWayBindings() {
        AtomicReference<State<Integer>> source = new AtomicReference<>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            State<Integer> count = scope.state(0);
            source.set(count);
            ReadOnlyState<String> label = scope.derived(count, value -> "Count: " + value);
            ReadOnlyState<Boolean> shown = scope.derived(count, value -> value > 0);
            assertFalse(label instanceof State<?>);
            return Ui.column().bindChildren(shown, visible ->
                visible ? List.of(Ui.text(label, text -> text)) : List.of());
        }, new TestHost(), 50, 20)) {
            assertTrue(runtime.root().children().isEmpty());
            source.get().set(1);
            TextNode label = assertInstanceOf(TextNode.class, runtime.root().children().get(0));
            assertEquals("Count: 1", label.text());
            source.get().set(2);
            assertEquals("Count: 2", label.text());
            source.get().set(0);
            assertTrue(runtime.root().children().isEmpty());
        }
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
            foreignRef.set(scope.state(1));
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
