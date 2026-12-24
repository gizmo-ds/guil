package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class OverlayInteractionTest {
    private static final UiHost HOST = () -> text -> new Size(text.length() * 6, 8);

    @Test
    void anchoredOverlayUsesClippedVisibleBoundsAndClampsToTranslatedViewport() {
        Button nearRight = Ui.button("right")
            .style(style -> style.absolute().left(280).top(10).size(40, 10));
        Button nearBottomRight = Ui.button("bottom")
            .style(style -> style.absolute().left(280).top(185).size(40, 10));
        UiNode root = Ui.column(nearRight, nearBottomRight)
            .style(style -> style.relative().size(300, 200));
        UiNode content = Ui.column().style(style -> style.size(40, 20));
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 100, 50, 300, 200)) {
            UiOverlay overlay = runtime.showOverlay(content, 0, 0).anchorTo(nearRight);
            runtime.render(new Canvas());

            // The anchor's logical right edge is clipped by the translated viewport.
            assertEquals(new UiRect(360, 70, 400, 90), overlay.root().visibleBounds());

            overlay.anchorTo(nearBottomRight);
            runtime.render(new Canvas());

            // No room below: flip above, then clamp both axes to the viewport.
            assertEquals(new UiRect(360, 215, 400, 235), overlay.root().visibleBounds());
        }
    }

    @Test
    void oversizedAnchoredOverlayClampsToViewportOrigin() {
        Button anchor = Ui.button("right")
            .style(style -> style.absolute().left(280).top(10).size(40, 10));
        UiNode root = Ui.column(anchor).style(style -> style.relative().size(300, 200));
        UiNode content = Ui.column().style(style -> style.size(400, 20));
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 100, 50, 300, 200)) {
            UiOverlay overlay = runtime.showOverlay(content, 0, 0).anchorTo(anchor);
            runtime.render(new Canvas());

            assertEquals(new UiRect(100, 70, 400, 90), overlay.root().visibleBounds());
        }
    }

    @Test
    void anchoredOverlayUsesTransformedAnchorBounds() {
        Button anchor = Ui.button("anchor")
            .style(style -> style.absolute().left(10).top(10).size(20, 10));
        anchor.visual(visual -> visual.translateX(50).translateY(30));
        UiNode root = Ui.column(anchor).style(style -> style.relative().size(300, 200));
        UiNode content = Ui.column().style(style -> style.size(40, 20));
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 100, 50, 300, 200)) {
            UiOverlay overlay = runtime.showOverlay(content, 0, 0).anchorTo(anchor);
            runtime.render(new Canvas(true));

            assertEquals(new UiRect(160, 100, 200, 120), overlay.root().visibleBounds());
        }
    }

    @Test
    void anchoredOverlayFollowsAnchorLayoutAndViewportChanges() {
        Button anchor = Ui.button("anchor")
            .style(style -> style.absolute().left(10).top(10).size(20, 10));
        UiNode root = Ui.column(anchor).style(style -> style.relative().size(300, 200));
        UiNode content = Ui.column().style(style -> style.size(40, 20));
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 100, 50, 300, 200)) {
            UiOverlay overlay = runtime.showOverlay(content, 0, 0).anchorTo(anchor);
            runtime.render(new Canvas());
            assertEquals(new UiRect(110, 70, 150, 90), overlay.root().visibleBounds());

            anchor.style(style -> style.left(50).top(50));
            runtime.render(new Canvas());
            assertEquals(new UiRect(150, 110, 190, 130), overlay.root().visibleBounds());

            runtime.viewport(20, 30, 300, 200);
            runtime.render(new Canvas());
            assertEquals(new UiRect(70, 90, 110, 110), overlay.root().visibleBounds());
        }
    }

    @Test
    void anchoredOverlayClosesWhenAnchorBecomesInvisibleOrDetached() {
        Button hiddenAnchor = Ui.button("hidden")
            .style(style -> style.absolute().left(10).top(10).size(20, 10));
        Button removedAnchor = Ui.button("removed")
            .style(style -> style.absolute().left(10).top(50).size(20, 10));
        UiNode root = Ui.column(hiddenAnchor, removedAnchor)
            .style(style -> style.relative().size(300, 200));
        AtomicInteger hiddenClosed = new AtomicInteger();
        AtomicInteger removedClosed = new AtomicInteger();
        AtomicReference<UiOverlay> createdFromCallback = new AtomicReference<>();
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 100, 50, 300, 200)) {
            UiOverlay hidden = runtime.showOverlay(content(), 0, 0).anchorTo(hiddenAnchor);
            hidden.onClose(() -> {
                hiddenClosed.incrementAndGet();
                assertTrue(hidden.isClosed());
                assertNull(hidden.root().runtime);
                createdFromCallback.set(runtime.showOverlay(content(), 0, 0));
            });
            UiOverlay removed = runtime.showOverlay(content(), 0, 0).anchorTo(removedAnchor);
            removed.onClose(removedClosed::incrementAndGet);
            runtime.render(new Canvas());

            hiddenAnchor.visible(false);
            runtime.render(new Canvas());
            assertEquals(1, hiddenClosed.get());
            assertNotNull(createdFromCallback.get());
            assertFalse(createdFromCallback.get().isClosed());

            root.remove(removedAnchor);
            runtime.render(new Canvas());
            assertEquals(1, removedClosed.get());
            assertTrue(removed.isClosed());
            assertNull(removedAnchor.runtime);
        }
    }

    @Test
    void nonmodalLayersDismissOnlyAtTheTopOfTheStackAndConsumeTheWholeGesture() {
        UiNode root = Ui.column().style(style -> style.size(300, 200));
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 0, 0, 300, 200)) {
            UiOverlay lower = runtime.showOverlay(content(), 5, 5)
                .dismissOnBackdropClick(true)
                .dismissOnEscape(true);
            UiOverlay higher = runtime.showOverlay(content(), 100, 100)
                .dismissOnBackdropClick(true)
                .dismissOnEscape(false);
            runtime.render(new Canvas());

            assertTrue(runtime.mouseDown(50, 50, 0));
            assertTrue(runtime.mouseDrag(50, 50, 0, 1, 1));
            assertTrue(runtime.mouseUp(50, 50, 0));
            assertTrue(higher.isClosed());
            assertFalse(lower.isClosed());

            assertTrue(runtime.mouseDown(50, 50, 0));
            assertTrue(runtime.mouseDrag(50, 50, 0, 1, 1));
            assertTrue(runtime.mouseUp(50, 50, 0));
            assertTrue(lower.isClosed());
        }
    }

    @Test
    void escapeDismissesOnlyTheTopEligibleNonmodalLayer() {
        UiNode root = Ui.column().style(style -> style.size(300, 200));
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 0, 0, 300, 200)) {
            UiOverlay lower = runtime.showOverlay(content(), 5, 5).dismissOnEscape(true);
            UiOverlay higher = runtime.showOverlay(content(), 100, 100).dismissOnEscape(false);
            runtime.render(new Canvas());

            assertFalse(runtime.keyDown(UiKey.ESCAPE, 0));
            assertFalse(lower.isClosed());
            assertFalse(higher.isClosed());

            higher.dismissOnEscape(true);
            assertTrue(runtime.keyDown(UiKey.ESCAPE, 0));
            assertTrue(higher.isClosed());
            assertFalse(lower.isClosed());

            assertTrue(runtime.keyDown(UiKey.ESCAPE, 0));
            assertTrue(lower.isClosed());
        }
    }

    @Test
    void modalBlocksDismissalOfLowerLayers() {
        UiNode root = Ui.column().style(style -> style.size(300, 200));
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 0, 0, 300, 200)) {
            UiOverlay lower = runtime.showOverlay(content(), 5, 5)
                .dismissOnBackdropClick(true)
                .dismissOnEscape(true);
            UiOverlay modal = runtime.showModal(content(), 100, 100);
            runtime.render(new Canvas());

            assertTrue(runtime.mouseDown(50, 50, 0));
            assertTrue(runtime.mouseUp(50, 50, 0));
            assertFalse(lower.isClosed());
            assertFalse(modal.isClosed());

            assertTrue(runtime.keyDown(UiKey.ESCAPE, 0));
            assertTrue(modal.isClosed());
            assertFalse(lower.isClosed());

            assertTrue(runtime.keyDown(UiKey.ESCAPE, 0));
            assertTrue(lower.isClosed());
        }
    }

    @Test
    void animatedModalAnchorsAndHonorsDismissalAndFocusContracts() {
        Button trigger = Ui.button("trigger");
        Button anchor = Ui.button("anchor")
            .style(style -> style.absolute().left(10).top(10).size(20, 10));
        UiNode root = Ui.column(trigger, anchor).style(style -> style.relative().size(300, 200));
        UiNode content = Ui.column().style(style -> style.size(40, 20));
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 0, 0, 300, 200)) {
            runtime.render(new Canvas());
            assertTrue(runtime.focus(trigger));
            AnimatedOverlay animated = runtime.animatedModal(() -> content, 0, 0, Presence.builder().build())
                .anchorTo(anchor)
                .dismissOnEscape(false)
                .dismissOnBackdropClick(true);

            assertSame(animated, animated.open(true));
            runtime.render(new Canvas());
            assertTrue(animated.isOpen());
            assertNull(runtime.focused());
            assertSame(content, runtime.hitTest(11, 25));
            assertSame(root, runtime.hitTest(250, 150));

            assertTrue(runtime.keyDown(UiKey.ESCAPE, 0));
            assertTrue(animated.isOpen());

            animated.dismissOnEscape(true);
            assertTrue(runtime.keyDown(UiKey.ESCAPE, 0));
            assertFalse(animated.isOpen());
            runtime.render(new Canvas());
            assertSame(trigger, runtime.focused());

            animated.open(true);
            runtime.render(new Canvas());
            assertTrue(animated.isOpen());
            assertTrue(runtime.mouseDown(250, 150, 0));
            assertTrue(runtime.mouseUp(250, 150, 0));
            assertFalse(animated.isOpen());
            runtime.render(new Canvas());

            animated.open(true);
            runtime.render(new Canvas());
            assertTrue(animated.isOpen());
            anchor.visible(false);
            runtime.render(new Canvas());
            assertFalse(animated.isOpen());
        }
    }

    @Test
    void anchorToRejectsOwnContentAndLaterLayers() {
        Button inner = Ui.button("inner");
        UiNode ownContent = Ui.column(inner).style(style -> style.size(40, 40));
        Button laterAnchor = Ui.button("later")
            .style(style -> style.absolute().left(10).top(10).size(20, 10));
        UiNode laterContent = Ui.column(laterAnchor).style(style -> style.size(40, 40));
        UiNode root = Ui.column().style(style -> style.size(300, 200));
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 0, 0, 300, 200)) {
            UiOverlay lower = runtime.showOverlay(ownContent, 5, 5);
            runtime.render(new Canvas());
            assertThrows(IllegalArgumentException.class, () -> lower.anchorTo(inner));

            runtime.showOverlay(laterContent, 100, 100);
            runtime.render(new Canvas());
            assertThrows(IllegalArgumentException.class, () -> lower.anchorTo(laterAnchor));
        }
    }

    @Test
    void animatedModalFailsAtomicallyWhenStoredAnchorIsDetached() {
        Button anchor = Ui.button("anchor")
            .style(style -> style.absolute().left(10).top(10).size(20, 10));
        UiNode root = Ui.column(anchor).style(style -> style.relative().size(300, 200));
        UiNode content = content();
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 0, 0, 300, 200)) {
            AnimatedOverlay animated = runtime.animatedModal(() -> content, 0, 0, Presence.builder().build())
                .anchorTo(anchor);
            runtime.render(new Canvas());
            root.remove(anchor);

            assertThrows(IllegalArgumentException.class, () -> animated.open(true));
            assertFalse(animated.isOpen());

            animated.moveTo(10, 10);
            animated.open(true);
            runtime.render(new Canvas());
            assertTrue(animated.isOpen());
        }
    }

    @Test
    void animatedModalRetainsItsPositionWhileExitingWithoutAnAnchor() {
        UiHost host = new UiHost() {
            @Override public TextMeasurer textMeasurer() { return HOST.textMeasurer(); }
            @Override public long nanoTime() { return 0; }
        };
        UiNode anchor = Ui.column().style(style -> style.absolute().left(40).top(20).size(20, 10));
        UiNode root = Ui.column(anchor).style(style -> style.relative().size(100, 80));
        UiNode content = content();
        Presence presence = Presence.builder().exit(Motion.tween(Duration.ofMillis(100), Easing.LINEAR),
            visual -> visual.opacity(0)).build();
        try (UiRuntime runtime = new UiRuntime(scope -> root, host, 100, 80)) {
            AnimatedOverlay modal = runtime.animatedModal(() -> content, 0, 0, presence).anchorTo(anchor);
            modal.open(true);
            runtime.render(new Canvas(true));
            UiRect originalBounds = new UiRect(40, 30, 60, 50);
            assertEquals(originalBounds, content.bounds());

            anchor.visible(false);
            runtime.render(new Canvas(true));
            assertFalse(modal.isOpen());
            assertEquals(originalBounds, content.bounds());
            assertSame(runtime, content.runtime);
        }
    }

    @Test
    void staleAnchorReplacedDuringGeometryCallbackDoesNotCloseTheOverlay() {
        Button staleAnchor = Ui.button("stale")
            .style(style -> style.absolute().left(10).top(10).size(20, 10));
        Button replacement = Ui.button("replacement")
            .style(style -> style.absolute().left(150).top(150).size(20, 10));
        GeometryHook hook = new GeometryHook();
        boolean[] schedule = {false};
        AtomicReference<UiOverlay> overlayHolder = new AtomicReference<>();
        AtomicReference<UiRuntime> runtimeRef = new AtomicReference<>();
        CustomNode scheduler = Ui.custom().onLayout(node -> {
            if (!schedule[0]) return;
            schedule[0] = false;
            hook.action = () -> overlayHolder.get().anchorTo(replacement);
            runtimeRef.get().afterGeometry(hook);
        });
        UiNode root = Ui.column(hook, scheduler, staleAnchor, replacement)
            .style(style -> style.relative().size(300, 200));
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 0, 0, 300, 200)) {
            runtimeRef.set(runtime);
            UiOverlay overlay = runtime.showOverlay(content(), 0, 0).anchorTo(staleAnchor);
            overlayHolder.set(overlay);
            runtime.render(new Canvas());
            assertEquals(new UiRect(10, 20, 30, 40), overlay.root().visibleBounds());

            staleAnchor.visible(false);
            schedule[0] = true;
            runtime.render(new Canvas());

            assertFalse(overlay.isClosed());
            assertEquals(new UiRect(150, 160, 170, 180), overlay.root().visibleBounds());
        }
    }

    @Test
    void escapeHandlerThatOpensANewLayerDoesNotImmediatelyDismissIt() {
        AtomicReference<UiOverlay> opened = new AtomicReference<>();
        AtomicReference<UiRuntime> runtimeRef = new AtomicReference<>();
        CustomNode keyTarget = Ui.custom().focusable(true).onInput(new CustomInputHandler() {
            @Override public boolean onKeyDown(UiNode node, UiKey key, int modifiers) {
                if (key == UiKey.ESCAPE) {
                    opened.set(runtimeRef.get().showOverlay(content(), 200, 150).dismissOnEscape(true));
                }
                return false;
            }
        }).style(style -> style.size(100, 20));
        UiNode root = Ui.column(keyTarget).style(style -> style.size(300, 200));
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 0, 0, 300, 200)) {
            runtimeRef.set(runtime);
            runtime.render(new Canvas());
            assertTrue(runtime.focus(keyTarget));

            assertFalse(runtime.keyDown(UiKey.ESCAPE, 0));
            assertNotNull(opened.get());
            assertFalse(opened.get().isClosed());
        }
    }

    @Test
    void escapeConsumedWhenFocusedControlClosesModal() {
        AtomicReference<UiOverlay> modal = new AtomicReference<>();
        CustomNode keyTarget = Ui.custom().focusable(true).onInput(new CustomInputHandler() {
            @Override public boolean onKeyDown(UiNode node, UiKey key, int modifiers) {
                if (key == UiKey.ESCAPE) modal.get().close();
                return false;
            }
        }).style(style -> style.size(40, 20));
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.column(), HOST, 100, 80)) {
            modal.set(runtime.showModal(keyTarget, 10, 10));
            assertTrue(runtime.focus(keyTarget));

            assertTrue(runtime.keyDown(UiKey.ESCAPE, 0));
            assertTrue(modal.get().isClosed());
        }
    }

    @Test
    void exitingAnimatedModalClosingAnotherOverlayDoesNotThrow() {
        long[] now = {0};
        UiHost host = new UiHost() {
            @Override public TextMeasurer textMeasurer() { return HOST.textMeasurer(); }
            @Override public long nanoTime() { return now[0]; }
        };
        UiNode root = Ui.column().style(style -> style.size(100, 80));
        Presence presence = Presence.builder()
            .exit(Motion.tween(Duration.ofMillis(100), Easing.LINEAR), visual -> visual.opacity(0))
            .build();
        try (UiRuntime runtime = new UiRuntime(scope -> root, host, 100, 80)) {
            UiOverlay lower = runtime.showOverlay(content(), 0, 0);
            UiNode upperContent = new ScrollView(false, true) {
                @Override void onUnmount() { lower.close(); }
            };
            upperContent.style(style -> style.size(20, 20));
            AnimatedOverlay upper = runtime.animatedModal(() -> upperContent, 10, 10, presence);
            upper.open(true);
            runtime.render(new Canvas(true));

            upper.open(false);
            now[0] = Duration.ofMillis(200).toNanos();
            runtime.render(new Canvas(true));

            assertTrue(lower.isClosed());
            assertFalse(upper.isOpen());
        }
    }

    @Test
    void cancellingBackdropPressStopsConsumingThePointerSequence() {
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.column(), HOST, 300, 200)) {
            UiOverlay overlay = runtime.showOverlay(content(), 100, 100).dismissOnBackdropClick(true);
            assertTrue(runtime.mouseDown(50, 50, 0));
            assertTrue(overlay.isClosed());
            runtime.cancelPointerCapture();
            assertFalse(runtime.mouseDrag(51, 50, 0, 1, 0));
            assertFalse(runtime.mouseUp(51, 50, 0));
        }
    }

    @Test
    void backdropDismissalClearsOldPointerCapture() {
        AtomicInteger clicks = new AtomicInteger();
        Button button = Ui.button("lower").onClick(clicks::incrementAndGet)
            .style(style -> style.size(20, 20));
        UiNode root = Ui.column().style(style -> style.size(300, 200));
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 0, 0, 300, 200)) {
            runtime.showOverlay(button, 5, 5);
            runtime.render(new Canvas());
            assertTrue(runtime.mouseDown(10, 10, 0));

            UiOverlay higher = runtime.showOverlay(content(), 100, 100).dismissOnBackdropClick(true);
            assertTrue(runtime.mouseDown(50, 50, 0));
            assertTrue(higher.isClosed());
            assertTrue(runtime.mouseUp(10, 10, 0));
            assertEquals(0, clicks.get());
        }
    }

    private static UiNode content() {
        return Ui.column().style(style -> style.size(20, 20));
    }

    private static final class GeometryHook extends ScrollView {
        Runnable action;

        GeometryHook() { super(false, true); }

        @Override void onGeometryReady() {
            Runnable current = action;
            if (current == null) return;
            action = null;
            current.run();
        }
    }

    private static final class Canvas implements PaintCanvas {
        private final boolean transforms;

        Canvas() { this(false); }

        Canvas(boolean transforms) { this.transforms = transforms; }

        @Override public void fillRect(int left, int top, int right, int bottom, int argb) { }
        @Override public void drawText(String text, int x, int y, int argb, boolean shadow) { }
        @Override public void pushClip(int left, int top, int right, int bottom) { }
        @Override public void popClip() { }
        @Override public boolean supportsTransforms() { return transforms; }
    }
}
