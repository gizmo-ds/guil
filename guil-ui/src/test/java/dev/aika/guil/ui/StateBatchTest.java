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
            return Ui.custom()
                .bind(other, ignored -> derivedValuesSeenByOtherObserver.add(second.get()))
                .bind(second, derivedValues::add);
        }, new TestHost(), 50, 20);

        assertEquals(List.of(1), derivedValues);
        assertEquals(List.of(1), derivedValuesSeenByOtherObserver);

        runtime.batch(() -> {
            // Queue the observer of another state before changing the source.
            otherRef.get().set(2);
            sourceRef.get().set(1);
            sourceRef.get().set(2);
            runtime.batch(() -> otherRef.get().set(1));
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
    void batchThatReturnsToNullDoesNotNotifySourceOrDerivedObservers() {
        var source = new AtomicReference<State<String>>();
        var received = new ArrayList<String>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            source.set(scope.state(null));
            var derived = scope.derived(source.get(), text -> text);
            return Ui.custom().bind(source.get(), received::add).bind(derived, received::add);
        }, new TestHost(), 50, 20)) {
            assertEquals(2, received.size());
            runtime.batch(() -> {
                source.get().set("temporary");
                source.get().set(null);
            });
            assertEquals(2, received.size());
        }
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

    @Test
    void multiSourceDerivedSupportsTypedTwoAndThreeSourceOverloads() {
        AtomicReference<State<Integer>> numberRef = new AtomicReference<>();
        AtomicReference<State<String>> textRef = new AtomicReference<>();
        AtomicReference<State<Boolean>> flagRef = new AtomicReference<>();
        AtomicReference<ReadOnlyState<String>> pairRef = new AtomicReference<>();
        AtomicReference<ReadOnlyState<String>> tripleRef = new AtomicReference<>();
        List<String> pairs = new ArrayList<>();
        List<String> triples = new ArrayList<>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            State<Integer> number = scope.state(1);
            State<String> text = scope.state("x");
            State<Boolean> flag = scope.state(true);
            numberRef.set(number);
            textRef.set(text);
            flagRef.set(flag);
            ReadOnlyState<String> pair = scope.derived(number, text, (n, t) -> n + t);
            ReadOnlyState<String> triple = scope.derived(number, text, flag, (n, t, f) -> n + t + f);
            pairRef.set(pair);
            tripleRef.set(triple);
            return Ui.custom().bind(pair, pairs::add).bind(triple, triples::add);
        }, new TestHost(), 20, 20)) {
            assertEquals(List.of("1x"), pairs);
            assertEquals(List.of("1xtrue"), triples);

            numberRef.get().set(2);
            textRef.get().set("y");
            assertEquals(List.of("1x", "2x", "2y"), pairs);
            assertEquals(List.of("1xtrue", "2xtrue", "2ytrue"), triples);

            runtime.batch(() -> {
                numberRef.get().set(3);
                assertEquals("3y", pairRef.get().get(), "multi-source derived reads update synchronously inside a batch");
                assertEquals("3ytrue", tripleRef.get().get());
                flagRef.get().set(false);
                assertEquals("3yfalse", tripleRef.get().get());
            });
            assertEquals(List.of("1x", "2x", "2y", "3y"), pairs, "observers only see the final batched value");
            assertEquals(List.of("1xtrue", "2xtrue", "2ytrue", "3yfalse"), triples);
        }
    }

    @Test
    void diamondDerivedRecomputesOnceWithConsistentSources() {
        AtomicReference<State<Integer>> sourceRef = new AtomicReference<>();
        List<String> computations = new ArrayList<>();
        List<String> observed = new ArrayList<>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            State<Integer> source = scope.state(0);
            sourceRef.set(source);
            ReadOnlyState<Integer> plusOne = scope.derived(source, value -> value + 1);
            ReadOnlyState<Integer> timesTen = scope.derived(source, value -> value * 10);
            ReadOnlyState<Integer> combined = scope.derived(plusOne, timesTen, (left, right) -> {
                computations.add(left + "," + right);
                return left + right;
            });
            return Ui.custom().bind(combined, value ->
                observed.add(source.get() + ":" + plusOne.get() + ":" + timesTen.get() + ":" + value));
        }, new TestHost(), 20, 20)) {
            assertEquals(List.of("1,0"), computations);
            assertEquals(List.of("0:1:0:1"), observed);

            sourceRef.get().set(5);

            assertEquals(List.of("1,0", "6,50"), computations,
                "a diamond must derive once after both branches are updated");
            assertEquals(List.of("0:1:0:1", "5:6:50:56"), observed,
                "notifications must never observe a mix of old and new branch values");
        }
    }

    @Test
    void directAndUnevenDiamondPathsRecomputeOncePerSet() {
        AtomicReference<State<Integer>> sourceRef = new AtomicReference<>();
        List<String> computations = new ArrayList<>();
        List<String> observed = new ArrayList<>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            State<Integer> source = scope.state(0);
            sourceRef.set(source);
            ReadOnlyState<Integer> step = scope.derived(source, value -> value + 1);
            ReadOnlyState<Integer> deep = scope.derived(step, value -> value * 10);
            ReadOnlyState<Integer> combined = scope.derived(source, deep, (direct, indirect) -> {
                computations.add(direct + "," + indirect);
                return direct + indirect;
            });
            return Ui.custom().bind(combined, value ->
                observed.add(source.get() + ":" + step.get() + ":" + deep.get() + ":" + value));
        }, new TestHost(), 20, 20)) {
            assertEquals(List.of("0,10"), computations);
            assertEquals(List.of("0:1:10:10"), observed);

            sourceRef.get().set(3);

            assertEquals(List.of("0,10", "3,40"), computations,
                "a direct source edge and a longer derived path must settle before one recomputation");
            assertEquals(List.of("0:1:10:10", "3:4:40:43"), observed);
        }
    }

    @Test
    void ordinaryAndBatchSetsKeepDescendantFirstNotificationOrder() {
        AtomicReference<State<Integer>> sourceRef = new AtomicReference<>();
        List<String> order = new ArrayList<>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            State<Integer> source = scope.state(0);
            sourceRef.set(source);
            ReadOnlyState<Integer> first = scope.derived(source, value -> value + 1);
            ReadOnlyState<Integer> second = scope.derived(first, value -> value + 1);
            ReadOnlyState<Integer> sibling = scope.derived(source, value -> value * 10);
            return Ui.custom()
                .bind(source, value -> order.add("source"))
                .bind(first, value -> order.add("first"))
                .bind(second, value -> order.add("second"))
                .bind(sibling, value -> order.add("sibling"));
        }, new TestHost(), 20, 20)) {
            order.clear();
            sourceRef.get().set(1);
            assertEquals(List.of("second", "first", "sibling", "source"), order);

            order.clear();
            runtime.batch(() -> sourceRef.get().set(2));
            assertEquals(List.of("second", "first", "sibling", "source"), order,
                "batch flush must keep the same descendant-first order");
        }
    }

    @Test
    void sourceObserverWritingSourceDoesNotRepeatOuterDerivedNotification() {
        AtomicReference<State<Integer>> sourceRef = new AtomicReference<>();
        List<Integer> observed = new ArrayList<>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            State<Integer> source = scope.state(0);
            sourceRef.set(source);
            ReadOnlyState<Integer> first = scope.derived(source, value -> value + 1);
            ReadOnlyState<Integer> second = scope.derived(first, value -> value + 1);
            return Ui.custom()
                .bind(second, observed::add)
                .bind(source, value -> { if (value == 1) source.set(2); });
        }, new TestHost(), 20, 20)) {
            observed.clear();
            sourceRef.get().set(1);
            assertEquals(List.of(3, 4), observed,
                "the outer set must not publish the derived state again after a source observer writes the source");
        }
    }

    @Test
    void multiSourceDerivedRejectsForeignRuntimeSources() {
        AtomicReference<State<Integer>> foreignRef = new AtomicReference<>();
        UiRuntime owner = new UiRuntime(scope -> {
            foreignRef.set(scope.state(1));
            return Ui.custom();
        }, new TestHost(), 20, 20);

        assertThrows(IllegalArgumentException.class, () -> new UiRuntime(scope -> {
            State<Integer> local = scope.state(2);
            scope.derived(local, foreignRef.get(), (left, right) -> left + right);
            return Ui.custom();
        }, new TestHost(), 20, 20));
        owner.close();
    }

    private static final class TestHost implements UiHost {
        @Override public TextMeasurer textMeasurer() { return text -> new dev.aika.guil.Size(text.length(), 1); }
    }
}
