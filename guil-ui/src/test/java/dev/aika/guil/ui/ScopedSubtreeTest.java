package dev.aika.guil.ui;

import dev.aika.guil.Size;
import dev.aika.guil.ui.animation.AnimatedDouble;
import dev.aika.guil.ui.animation.Easing;
import dev.aika.guil.ui.animation.Motion;
import dev.aika.guil.ui.animation.Presence;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class ScopedSubtreeTest {
    private static final UiHost HOST = () -> text -> new Size(text.length(), 10);
    private static final Motion TWEEN = Motion.tween(Duration.ofSeconds(1), Easing.LINEAR);

    @Test
    void switchingDisposesLocalStateAndKeepsTheParentLive() {
        var mode = new AtomicReference<State<Boolean>>();
        var parent = new AtomicReference<State<Integer>>();
        var local = new AtomicReference<State<Integer>>();
        var animation = new AtomicReference<AnimatedDouble>();
        var computed = new ArrayList<Integer>();
        var received = new ArrayList<Integer>();
        var disposed = new ArrayList<Integer>();

        try (UiRuntime runtime = new UiRuntime(scope -> {
            mode.set(scope.state(true));
            parent.set(scope.state(1));
            return Ui.switchOn(mode.get(), shown -> shown ? page -> {
                State<Integer> draft = page.state(10);
                local.set(draft);
                animation.set(page.animated(0, TWEEN));
                page.onDispose(() -> disposed.add(draft.get()));
                var label = page.derived(parent.get(), value -> {
                    computed.add(value);
                    return value;
                });
                return Ui.button("page").bind(label, received::add).bind(draft, received::add);
            } : null);
        }, HOST, 100, 100)) {
            var oldAnimation = animation.get();
            oldAnimation.setTarget(5);
            assertTrue(oldAnimation.isAnimating());
            assertTrue(runtime.focus(runtime.root().children().get(0)));

            runtime.batch(() -> {
                local.get().set(12);
                parent.get().set(2);
                parent.get().set(3);
                assertEquals(List.of(1, 10), received);
            });
            assertEquals(4, received.size());
            assertTrue(received.subList(2, 4).containsAll(List.of(12, 3)));

            mode.get().set(false);
            assertEquals(List.of(12), disposed);
            assertFalse(oldAnimation.isAnimating());
            assertTrue(runtime.root().children().isEmpty());
            assertNull(runtime.focused());
            parent.get().set(4);
            assertEquals(List.of(1, 2, 3), computed);

            mode.get().set(true);
            assertEquals(10, local.get().get());
            assertEquals(List.of(4, 10), received.subList(4, received.size()));
        }
        assertEquals(List.of(12, 10), disposed);
    }

    @Test
    void failedReplacementDisposesOnlyTheCandidateAndAllowsRetry() {
        var mode = new AtomicReference<State<Integer>>();
        var disposed = new ArrayList<Integer>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            mode.set(scope.state(0));
            return Ui.switchOn(mode.get(), value -> page -> {
                page.onDispose(() -> disposed.add(value));
                UiNode node = Ui.text("page " + value);
                if (value == 1) node.bind(mode.get(), ignored -> { throw new IllegalStateException("bind"); });
                return node;
            });
        }, HOST, 100, 100)) {
            UiNode first = runtime.root().children().get(0);
            assertEquals("bind", assertThrows(IllegalStateException.class, () -> mode.get().set(1)).getMessage());
            assertEquals(List.of(1), disposed);
            assertEquals(List.of(first), runtime.root().children());

            mode.get().set(2);
            assertEquals(List.of(1, 0), disposed);
            assertEquals("page 2", assertInstanceOf(TextNode.class, runtime.root().children().get(0)).text());
        }
        assertEquals(List.of(1, 0, 2), disposed);
    }

    @Test
    void constructorFailureDisposesPagesThatAlreadyMounted() {
        var disposed = new ArrayList<String>();
        IllegalStateException failure = assertThrows(IllegalStateException.class, () -> new UiRuntime(scope -> {
            var selected = scope.state(0);
            scope.onDispose(() -> disposed.add("root"));
            return Ui.column(
                Ui.switchOn(selected, value -> page -> {
                    page.onDispose(() -> disposed.add("page"));
                    return Ui.text("page");
                }),
                Ui.custom().bind(selected, value -> { throw new IllegalStateException("second node"); })
            );
        }, HOST, 100, 100));
        assertEquals("second node", failure.getMessage());
        assertEquals(List.of("page", "root"), disposed);
    }

    @Test
    void detachingAnOverlayDisposesNestedScopesBeforeTheirParent() {
        var mode = new AtomicReference<State<Integer>>();
        var disposed = new ArrayList<String>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            mode.set(scope.state(1));
            scope.onDispose(() -> disposed.add("root"));
            return Ui.column();
        }, HOST, 100, 100)) {
            UiNode subtree = Ui.switchOn(mode.get(), value -> page -> {
                State<Integer> local = page.state(value);
                page.onDispose(() -> disposed.add("parent"));
                return Ui.switchOn(local, ignored -> nested -> {
                    nested.onDispose(() -> disposed.add("nested"));
                    return Ui.text("nested");
                });
            });
            UiOverlay overlay = runtime.showOverlay(subtree, 0, 0);
            overlay.close();
            mode.get().set(2);
            assertEquals(List.of("nested", "parent"), disposed);
        }
        assertEquals(List.of("nested", "parent", "root"), disposed);
    }

    @Test
    void aPageAnimationCanSwitchPagesAndCleanupCanUpdateTheSelectionAgain() {
        var mode = new AtomicReference<State<Integer>>();
        var modal = new AtomicReference<AnimatedOverlay>();
        var clock = new AtomicLong();
        UiHost host = new UiHost() {
            @Override public TextMeasurer textMeasurer() { return HOST.textMeasurer(); }
            @Override public long nanoTime() { return clock.get(); }
        };
        try (UiRuntime runtime = new UiRuntime(scope -> {
            mode.set(scope.state(0));
            return Ui.switchOn(mode.get(), value -> page -> {
                if (value != 0) return Ui.text("page " + value);
                page.onDispose(() -> mode.get().set(2));
                modal.set(page.animatedModal(() -> Ui.text("modal"), 0, 0, Presence.builder().build()));
                AnimatedDouble valueInMotion = page.animated(0, TWEEN);
                valueInMotion.setTarget(10);
                return Ui.text("page 0").bind(valueInMotion, progress -> {
                    if (progress >= 5) mode.get().set(1);
                });
            });
        }, host, 100, 100)) {
            modal.get().setOpen(true);
            assertTrue(modal.get().isOpen());
            clock.set(Duration.ofMillis(500).toNanos());
            runtime.render(new PaintCanvas() {
                @Override public void fillRect(int l, int t, int r, int b, int color) { }
                @Override public void drawText(String text, int x, int y, int color, boolean shadow) { }
                @Override public void pushClip(int l, int t, int r, int b) { }
                @Override public void popClip() { }
            });
            assertEquals("page 2", assertInstanceOf(TextNode.class, runtime.root().children().get(0)).text());
            assertFalse(modal.get().isOpen());
            assertThrows(IllegalStateException.class, () -> modal.get().setOpen(true));
        }
    }

    @Test
    void mountReturnsRealContentAndDisposesItsNestedScopeOnce() {
        var disposed = new ArrayList<String>();
        var received = new ArrayList<Integer>();
        var animation = new AtomicReference<AnimatedDouble>();
        var local = new AtomicReference<State<Integer>>();
        var content = Ui.custom();
        UiRuntime runtime = new UiRuntime(scope -> {
            scope.onDispose(() -> disposed.add("root"));
            return Ui.column();
        }, HOST, 100, 100);
        try {
            UiNode outer = runtime.root().mount(page -> {
                page.onDispose(() -> disposed.add("outer"));
                local.set(page.state(10));
                animation.set(page.animated(0, TWEEN));
                animation.get().setTarget(5);
                content.bind(local.get(), received::add);
                return content;
            });
            assertSame(content, outer);
            assertTrue(animation.get().isAnimating());
            UiNode inner = outer.mount(page -> {
                page.onDispose(() -> disposed.add("inner"));
                return Ui.text("inner");
            });
            assertEquals(List.of(10), received);
            runtime.root().remove(outer);
            assertEquals(List.of("inner", "outer"), disposed);
            assertFalse(animation.get().isAnimating());
            local.get().set(11);
            assertEquals(List.of(10), received);
            assertEquals("inner", assertInstanceOf(TextNode.class, inner).text());
            runtime.close();
            assertEquals(List.of("inner", "outer", "root"), disposed);
        } finally {
            runtime.close();
        }
    }

    @Test
    void failedMountsLeaveNoResidueAndSuppressCleanupFailures() {
        var mode = new AtomicReference<State<Integer>>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            mode.set(scope.state(0));
            return Ui.column(Ui.text("sibling"));
        }, HOST, 100, 100)) {
            UiNode root = runtime.root();
            UiNode sibling = root.children().get(0);
            IllegalStateException factory = assertThrows(IllegalStateException.class, () -> root.mount(page -> {
                page.onDispose(() -> { throw new IllegalStateException("cleanup-factory"); });
                throw new IllegalStateException("factory");
            }));
            assertEquals("factory", factory.getMessage());
            assertEquals("cleanup-factory", factory.getSuppressed()[0].getMessage());
            assertEquals(List.of(sibling), root.children());

            UiNode failed = Ui.custom().bind(mode.get(), value -> { throw new IllegalStateException("bind"); });
            IllegalStateException binding = assertThrows(IllegalStateException.class, () -> root.mount(page -> {
                page.onDispose(() -> { throw new IllegalStateException("cleanup-bind"); });
                return failed;
            }));
            assertEquals("bind", binding.getMessage());
            assertEquals("cleanup-bind", binding.getSuppressed()[0].getMessage());
            assertEquals(List.of(sibling), root.children());
            assertDoesNotThrow(() -> mode.get().set(1));

            UiNode retried = root.mount(page -> Ui.text("retried"));
            assertEquals(List.of(sibling, retried), root.children());
            assertSame(root, retried.parent());
        }
    }

    @Test
    void mountRejectsUnavailableParentsBeforeCallingTheFactory() {
        var calls = new AtomicInteger();
        Element element = scope -> {
            calls.incrementAndGet();
            return Ui.text("page");
        };
        assertThrows(IllegalStateException.class, () -> Ui.column().mount(element));
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.column(), HOST, 100, 100)) {
            UiNode leaf = Ui.text("leaf");
            runtime.root().add(leaf);
            assertThrows(IllegalStateException.class, () -> leaf.mount(element));
        }
        assertEquals(0, calls.get());
    }
}
