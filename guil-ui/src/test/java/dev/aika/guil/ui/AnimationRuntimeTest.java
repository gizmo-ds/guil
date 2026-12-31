package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class AnimationRuntimeTest {
    private static final Motion TWEEN = Motion.tween(Duration.ofMillis(100), Easing.LINEAR);
    private final Clock host = new Clock();
    private final Canvas canvas = new Canvas();

    @Test
    void animatedStatePublishesToBindingsBeforePaintAndStopsAtItsTarget() {
        var animated = new AtomicReference<AnimatedDouble>();
        var drawn = new ArrayList<Double>();
        var bound = new ArrayList<Integer>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            AnimatedDouble value = scope.animated(0, TWEEN);
            animated.set(value);
            var rounded = scope.derived(value, v -> (int) Math.round(v));
            return Ui.custom(ctx -> drawn.add(value.get())).style(s -> s.size(20, 20)).bind(rounded, bound::add);
        }, host, 100, 100)) {
            animated.get().animateTo(10);
            host.millis(50);
            runtime.render(canvas);
            assertEquals(List.of(5.0), drawn);
            assertTrue(animated.get().isAnimating());
            host.millis(100);
            runtime.render(canvas);
            runtime.render(canvas);
            assertEquals(List.of(0, 5, 10), bound);
            assertFalse(animated.get().isAnimating());
        }
    }

    @Test
    void reducingMotionFinishesGeometryAndSpringsButKeepsPaintTweensOnTheirClock() {
        UiNode node = Ui.column().style(s -> s.size(20, 20))
            .visual(v -> v.backgroundColor(0xff000000))
            .transition(Transition.all(TWEEN));
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.column(node), host, 100, 100)) {
            runtime.render(canvas);
            node.visual(v -> v.translateX(40).scale(2).opacity(0.2).backgroundColor(0xffffffff));
            runtime.render(canvas);
            host.millis(50);
            runtime.render(canvas);
            assertEquals(20, node.visuals.displayed.x());
            runtime.motionPreference(MotionPreference.REDUCED);
            assertEquals(40, node.visuals.displayed.x());
            assertEquals(2, node.visuals.displayed.zoom());
            assertSame(node, runtime.hitTest(55, 10));
            assertEquals(0.6, node.visuals.displayed.alpha(), 1e-6);
            assertEquals(0xff808080, node.visuals.displayed.backgroundColor());
            host.millis(75);
            runtime.render(canvas);
            assertEquals(0.4, node.visuals.displayed.alpha(), 1e-6);
            runtime.motionPreference(MotionPreference.OFF);
            assertEquals(0.2, node.visuals.displayed.alpha());
            assertEquals(0xffffffff, node.visuals.displayed.backgroundColor());
            runtime.motionPreference(MotionPreference.REDUCED);
            node.transition(Transition.all(Motion.spring(Duration.ofMillis(300), 0.2)));
            node.visual(v -> v.opacity(1).scale(1));
            runtime.render(canvas);
            assertEquals(1, node.visuals.displayed.alpha());
            assertEquals(1, node.visuals.displayed.zoom());
        }
    }

    @Test
    void reducedModalFadesInPlaceAndOffReleasesAnExitingLayerImmediately() {
        UiNode panel = Ui.column().style(s -> s.size(20, 20));
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.column(), host, 100, 100)) {
            AnimatedOverlay modal = runtime.animatedModal(() -> panel, 0, 0, Presence.builder()
                .enter(TWEEN, v -> v.opacity(0).translateY(20))
                .exit(TWEEN, v -> v.opacity(0).scale(0.5).translateY(20)).build());
            modal.open(true);
            host.millis(50);
            runtime.render(canvas);
            assertEquals(10, panel.visuals.displayed.y());
            runtime.motionPreference(MotionPreference.REDUCED);
            assertEquals(0, panel.visuals.displayed.y());
            assertEquals(0.5, panel.visuals.displayed.alpha());
            host.millis(100);
            modal.open(false);
            host.millis(150);
            runtime.render(canvas);
            assertEquals(0.5, panel.visuals.displayed.alpha());
            assertEquals(0, panel.visuals.displayed.y());
            assertEquals(1, panel.visuals.displayed.zoom());
            runtime.motionPreference(MotionPreference.OFF);
            assertFalse(runtime.isMounted(panel));
            modal.open(true);
            assertTrue(runtime.isMounted(panel));
            modal.open(false);
            assertFalse(runtime.isMounted(panel));
        }
    }

    @Test
    void switchStopsAtTheCheckedPositionAndDoesNotStartAnotherSlideWhileReduced() {
        Switch toggle = Ui.toggleSwitch().thumbMotion(TWEEN);
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.column(toggle), host, 100, 40)) {
            UiRect off = toggle.thumbBounds();
            toggle.checked(true);
            assertTrue(toggle.isAnimating());
            runtime.motionPreference(MotionPreference.REDUCED);
            assertFalse(toggle.isAnimating());
            assertEquals(toggle.trackBounds().right() - 2, toggle.thumbBounds().right());
            toggle.checked(false);
            assertFalse(toggle.isAnimating());
            assertEquals(off, toggle.thumbBounds());
        }
    }

    @Test
    void onlyOffKeepsTheFocusedCaretVisibleDuringTheBlinkGap() {
        TextField field = Ui.textField();
        field.styleSheet(GcssStyleSheet.parse("::part(caret) { background-color: #fedcba; }"));
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.column(field), host, 100, 40)) {
            runtime.focus(field);
            runtime.render(canvas);
            assertTrue(canvas.colors.contains(0xfffedcba));
            canvas.colors.clear();
            host.millis(550);
            runtime.motionPreference(MotionPreference.REDUCED);
            runtime.render(canvas);
            assertFalse(canvas.colors.contains(0xfffedcba));
            runtime.motionPreference(MotionPreference.OFF);
            runtime.render(canvas);
            assertTrue(canvas.colors.contains(0xfffedcba));
        }
    }

    @Test
    void downgradeFinishesRunningTracksInOneRenderBatchEvenIfFullReturnsBeforePaint() {
        var animations = new ArrayList<AnimatedDouble>();
        var totals = new ArrayList<Double>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            AnimatedDouble tween = scope.animated(0, TWEEN);
            AnimatedDouble sequence = scope.animated(0, TWEEN);
            animations.add(tween);
            animations.add(sequence);
            return Ui.column().bind(scope.derived(tween, sequence, Double::sum), totals::add);
        }, host, 100, 100)) {
            AnimatedDouble tween = animations.get(0);
            AnimatedDouble sequence = animations.get(1);
            tween.animateTo(10);
            sequence.play(Keyframes.of(Keyframes.at(Duration.ZERO, 2), Keyframes.at(Duration.ofMillis(100), 20)));
            assertEquals(2.0, sequence.get());
            host.millis(50);
            runtime.render(canvas);
            assertEquals(List.of(0.0, 2.0, 16.0), totals);

            runtime.motionPreference(MotionPreference.REDUCED);
            runtime.motionPreference(MotionPreference.FULL);
            assertEquals(5.0, tween.get());
            assertEquals(11.0, sequence.get());
            assertTrue(tween.isAnimating());
            assertTrue(sequence.isAnimating());
            runtime.render(canvas);
            assertEquals(10.0, tween.get());
            assertEquals(20.0, sequence.get());
            assertFalse(tween.isAnimating());
            assertFalse(sequence.isAnimating());
            assertEquals(List.of(0.0, 2.0, 16.0, 30.0), totals);
        }
    }

    @Test
    void skippedMotionPublishesOnlyTheLastRequestAndSnapStillCancelsImmediately() {
        var animated = new AtomicReference<AnimatedDouble>();
        var bound = new ArrayList<Double>();
        var frames = Keyframes.of(Keyframes.at(Duration.ZERO, 3), Keyframes.at(Duration.ofSeconds(1), 7));
        try (UiRuntime runtime = new UiRuntime(scope -> {
            animated.set(scope.animated(0, TWEEN));
            return Ui.column().bind(animated.get(), bound::add);
        }, host, 100, 100)) {
            AnimatedDouble value = animated.get();
            runtime.motionPreference(MotionPreference.REDUCED);
            value.animateTo(1);
            value.play(frames);
            assertThrows(IllegalArgumentException.class, () -> value.animateTo(Double.NaN));
            assertThrows(NullPointerException.class, () -> value.play(null));
            assertTrue(value.isAnimating());
            assertEquals(0.0, value.get());
            runtime.render(canvas);
            assertEquals(List.of(0.0, 7.0), bound);
            assertFalse(value.isAnimating());

            runtime.motionPreference(MotionPreference.OFF);
            value.play(frames);
            value.animateTo(9);
            assertEquals(7.0, value.get());
            runtime.render(canvas);
            assertEquals(List.of(0.0, 7.0, 9.0), bound);
            value.animateTo(12);
            value.snapTo(4);
            assertEquals(4.0, value.get());
            assertFalse(value.isAnimating());
            runtime.render(canvas);
            assertEquals(List.of(0.0, 7.0, 9.0, 4.0), bound);
        }
    }

    @Test
    void observerReversalsAfterSwitchingOffWaitForSeparateRenders() {
        var animated = new AtomicReference<AnimatedDouble>();
        var bound = new ArrayList<Double>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            AnimatedDouble value = scope.animated(0, TWEEN);
            animated.set(value);
            return Ui.column().bind(value, next -> {
                bound.add(next);
                if (bound.size() > 1 && bound.size() < 6) value.animateTo(-next);
            });
        }, host, 100, 100)) {
            AnimatedDouble value = animated.get();
            value.animateTo(10);
            runtime.motionPreference(MotionPreference.OFF);
            assertEquals(List.of(0.0), bound);
            runtime.render(canvas);
            assertEquals(List.of(0.0, 10.0), bound);
            assertTrue(value.isAnimating());
            runtime.render(canvas);
            assertEquals(List.of(0.0, 10.0, -10.0), bound);
            runtime.render(canvas);
            assertEquals(List.of(0.0, 10.0, -10.0, 10.0), bound);
            assertTrue(value.isAnimating());
        }
        assertFalse(animated.get().isAnimating());
    }

    @Test
    void newFullMotionReplacesPendingTargetFromLastPublishedValue() {
        var animated = new AtomicReference<AnimatedDouble>();
        var bound = new ArrayList<Double>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            animated.set(scope.animated(0, TWEEN));
            return Ui.column().bind(animated.get(), bound::add);
        }, host, 100, 100)) {
            AnimatedDouble value = animated.get();
            runtime.motionPreference(MotionPreference.OFF);
            value.animateTo(100);
            runtime.motionPreference(MotionPreference.FULL);
            value.animateTo(10);
            host.millis(50);
            runtime.render(canvas);
            assertEquals(List.of(0.0, 5.0), bound);
        }
    }

    @Test
    void boundSwitchStartsAtRestAndReversesFromItsRenderedPosition() {
        var checked = new AtomicReference<State<Boolean>>();
        Switch toggle = Ui.toggleSwitch().thumbMotion(TWEEN);
        try (UiRuntime runtime = new UiRuntime(scope -> {
            checked.set(scope.state(true));
            return Ui.column(toggle.checked(checked.get()));
        }, host, 100, 40)) {
            runtime.render(canvas);
            UiRect on = toggle.thumbBounds();
            assertEquals(toggle.trackBounds().right() - 2, on.right());
            assertFalse(toggle.isAnimating());

            checked.get().set(false);
            assertFalse(toggle.checked());
            assertTrue(toggle.isAnimating());
            assertEquals(on, toggle.thumbBounds());
            host.millis(50);
            runtime.render(canvas);
            UiRect halfway = toggle.thumbBounds();
            int travel = on.left() - (toggle.trackBounds().left() + 2);
            assertEquals(on.left() - travel / 2, halfway.left());

            assertTrue(runtime.focus(toggle));
            assertTrue(runtime.keyDown(UiKey.SPACE));
            assertTrue(checked.get().get());
            assertEquals(halfway, toggle.thumbBounds());
            host.millis(100);
            runtime.render(canvas);
            assertEquals(on.left() - travel / 4, toggle.thumbBounds().left());
            assertTrue(toggle.isAnimating());
            host.millis(150);
            runtime.render(canvas);
            assertEquals(on, toggle.thumbBounds());
            assertFalse(toggle.isAnimating());
        }
    }

    @Test
    void movingSwitchThumbUpdatesStationaryHoverAndSnapsWhenMotionIsCleared() {
        Switch toggle = Ui.toggleSwitch().thumbMotion(TWEEN);
        UiNode root = Ui.column(toggle).styleSheet(GcssStyleSheet.parse(
            "switch::part(thumb):hover { background-color: #123456; }"));
        try (UiRuntime runtime = new UiRuntime(scope -> root, host, 100, 40)) {
            UiRect off = toggle.thumbBounds();
            int x = off.left() + 4;
            int y = off.top() + off.height() / 2;
            runtime.render(canvas, x, y);
            assertEquals(0xff123456, toggle.partStyle("thumb").backgroundColor());

            toggle.checked(true);
            host.millis(25);
            runtime.render(canvas, x, y);
            assertTrue(toggle.thumbBounds().left() <= x);
            assertEquals(0xff123456, toggle.partStyle("thumb").backgroundColor());
            host.millis(50);
            runtime.render(canvas, x, y);
            assertTrue(toggle.thumbBounds().left() > x);
            assertNull(toggle.partStyle("thumb").backgroundColor());

            toggle.thumbMotion(null);
            assertFalse(toggle.isAnimating());
            assertEquals(toggle.trackBounds().right() - 2, toggle.thumbBounds().right());
            toggle.checked(false);
            host.millis(100);
            runtime.render(canvas, x, y);
            assertEquals(off, toggle.thumbBounds());
            assertEquals(0xff123456, toggle.partStyle("thumb").backgroundColor());
        }
    }

    @Test
    void completingOneAnimationStillAdvancesTheRestOfTheFrame() {
        var animations = new ArrayList<AnimatedDouble>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            animations.add(scope.animated(0, TWEEN));
            animations.add(scope.animated(0, TWEEN));
            return Ui.column();
        }, host, 100, 100)) {
            AnimatedDouble first = animations.get(0);
            AnimatedDouble second = animations.get(1);
            first.animateTo(10);
            host.millis(50);
            second.animateTo(20);

            host.millis(100);
            runtime.render(canvas);
            assertEquals(10.0, first.get());
            assertFalse(first.isAnimating());
            assertEquals(10.0, second.get());
            assertTrue(second.isAnimating());

            host.millis(150);
            runtime.render(canvas);
            assertEquals(20.0, second.get());
            assertFalse(second.isAnimating());
        }
    }

    @Test
    void nestedVisualsTransformPaintClipsAndInputWithoutChangingLayout() {
        var clicks = new AtomicInteger();
        Button button = Ui.button("action").style(s -> s.size(20, 20).flexShrink(0).backgroundColor(0xFFFF0000))
            .onClick(clicks::incrementAndGet);
        button.visualWhen(UiState.HOVERED, v -> v.backgroundColor(0xFF0000FF))
            .transition(Transition.of(Transition.Property.BACKGROUND_COLOR, TWEEN));
        UiNode clipped = Ui.column(button, Ui.custom(ctx -> {
            ctx.canvas().pushClip(1, 21, 5, 25);
            ctx.canvas().popClip();
        }).style(s -> s.size(10, 10).flexShrink(0))).style(s -> s.size(20, 25).clip());
        clipped.visual(v -> v.translateX(40).translateY(10).scale(2));
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.column(clipped), host, 100, 100)) {
            runtime.render(canvas, 45, 14);
            assertEquals(new UiRect(0, 0, 20, 20), button.bounds());
            assertEquals(new UiRect(30, 0, 70, 38), button.visibleBounds());
            assertSame(button, runtime.hitTest(65, 30));
            assertFalse(runtime.capturesPointerAt(5, 5));
            assertTrue(runtime.mouseDown(45, 14, 0));
            assertTrue(runtime.mouseUp(45, 14, 0));
            assertEquals(1, clicks.get());
            assertTrue(canvas.clips.contains(new UiRect(32, 39, 40, 48)));
            canvas.colors.clear();
            host.millis(50);
            runtime.render(canvas, 45, 14);
            assertTrue(canvas.colors.contains(0xFF800080));
            assertEquals(0, canvas.transformDepth);
        }
    }

    @Test
    void nestedOriginsRespectParentClipAndInverseHitTesting() {
        UiNode child = Ui.button().style(s -> s.size(16, 16).flexShrink(0))
            .transformOrigin(0.5, 1).visual(v -> v.scale(2));
        UiNode parent = Ui.column(child).style(s -> s.size(30, 30).clip())
            .transformOrigin(1, 0).visual(v -> v.scale(2));
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.column(parent).style(s -> s.padding(50)),
            host, 160, 160)) {
            runtime.render(canvas);
            // The child maps to (4,18,68,82) before the parent's (20,50,80,110) clip.
            assertEquals(new UiRect(20, 50, 68, 82), child.visibleBounds());
            assertSame(child, runtime.hitTest(64, 78));
            assertNotSame(child, runtime.hitTest(12, 60));
        }
    }

    @Test
    void changingOriginImmediatelyReanchorsBoundScaleWithoutRestartingHoverTransition() {
        UiNode button = Ui.button().style(s -> s.size(20, 20))
            .transformOrigin(0.5, 1)
            .visualWhen(UiState.HOVERED, v -> v.scale(2))
            .transition(Transition.of(Transition.Property.SCALE, TWEEN));
        try (UiRuntime runtime = new UiRuntime(scope -> {
            button.bindVisual(scope.state(2.0), (scale, v) -> v.scale(scale));
            return Ui.column(button).style(s -> s.padding(60));
        }, host, 180, 180)) {
            runtime.render(canvas, 70, 70);
            assertEquals(new UiRect(50, 40, 90, 80), button.visibleBounds());
            host.millis(50);
            runtime.render(canvas, 70, 70);
            // At 1.5 × 2 the bottom centre stays at (70,80).
            assertEquals(new UiRect(40, 20, 100, 80), button.visibleBounds());

            button.transformOrigin(0.5, 0);
            runtime.render(canvas, 70, 70);
            assertEquals(new UiRect(40, 60, 100, 120), button.visibleBounds());
            host.millis(100);
            runtime.render(canvas, 70, 70);
            assertEquals(new UiRect(30, 60, 110, 140), button.visibleBounds());
        }
    }

    @Test
    void animatedModalScrollViewClipsToTransformedViewportAtFractionalProgress() {
        var insideClicks = new AtomicInteger();
        var overflowClicks = new AtomicInteger();
        Button inside = Ui.button().style(s -> s.size(40, 20).flexShrink(0))
            .onClick(insideClicks::incrementAndGet);
        Button overflow = Ui.button().style(s -> s.size(40, 20).flexShrink(0))
            .onClick(overflowClicks::incrementAndGet);
        ScrollView scroll = Ui.scroll(inside, overflow).showScrollbar(false)
            .style(s -> s.size(40, 20).flexShrink(0));
        UiNode modalRoot = Ui.column(scroll).style(s -> s.size(80, 60).flexShrink(0));

        try (UiRuntime runtime = new UiRuntime(scope -> Ui.column(), host, 200, 200)) {
            var modal = runtime.animatedModal(() -> modalRoot, 40, 40,
                Presence.builder()
                    .enter(TWEEN, v -> v.translateX(20).translateY(10).scale(2).opacity(0))
                    .build());
            modal.open(true);
            host.millis(50);
            canvas.clips.clear();
            runtime.render(canvas);

            // At 50 ms: translate (10,5), scale 1.5 about the modal centre (80,70),
            // so the ScrollView viewport (40,40,80,60) maps to screen (30,30,90,60).
            // Point (60,75) is the overflow button's centre, inside the modal but below that clip.
            assertEquals(new UiRect(40, 40, 120, 100), modalRoot.bounds());
            assertEquals(new UiRect(40, 40, 80, 60), scroll.bounds());
            assertEquals(new UiRect(30, 30, 90, 60), scroll.visibleBounds());
            assertTrue(canvas.clips.contains(new UiRect(30, 30, 90, 60)));
            assertEquals(new UiRect(40, 60, 80, 80), overflow.bounds());
            assertTrue(overflow.visibleBounds().isEmpty());

            assertSame(inside, runtime.hitTest(60, 45));
            assertSame(modalRoot, runtime.hitTest(60, 75));

            runtime.mouseDown(60, 75, 0);
            runtime.mouseUp(60, 75, 0);
            assertEquals(0, overflowClicks.get());

            assertTrue(runtime.mouseDown(60, 45, 0));
            assertTrue(runtime.mouseUp(60, 45, 0));
            assertEquals(1, insideClicks.get());
        }
    }

    @Test
    void paintContextOpacityMultipliesAncestorsAndResetsForIndependentSibling() {
        var painted = new HashMap<UiNode, Double>();
        CustomPainter painter = ctx -> painted.put(ctx.node(), ctx.opacity());
        var animated = new AtomicReference<AnimatedDouble>();
        CustomNode leaf = Ui.custom(painter).style(s -> s.size(20, 20).flexShrink(0));
        leaf.visual(v -> v.opacity(0.5));
        CustomNode sibling = Ui.custom(painter).style(s -> s.size(20, 20).flexShrink(0));
        UiNode staticParent = Ui.column(leaf).style(s -> s.size(20, 20).flexShrink(0));
        staticParent.visual(v -> v.opacity(0.4));
        UiNode animatedParent = Ui.column(staticParent).style(s -> s.size(20, 20).flexShrink(0));

        try (UiRuntime runtime = new UiRuntime(scope -> {
            AnimatedDouble value = scope.animated(0, TWEEN);
            animated.set(value);
            animatedParent.bindVisual(value, (v, b) -> b.opacity(v / 10.0));
            return Ui.column(animatedParent, sibling);
        }, host, 100, 100)) {
            animated.get().animateTo(10);
            host.millis(50);
            runtime.render(canvas);

            // At 50 ms the animated value is 5, so the animated parent contributes
            // opacity 0.5: 0.5 (animated) * 0.4 (static) * 0.5 (leaf) = 0.1.
            assertEquals(0.1, painted.get(leaf), 1e-9);
            assertEquals(1.0, painted.get(sibling), 1e-9);
        }
    }

    @Test
    void paintContextOpacityStillMultipliesWhenCanvasDoesNotSupportTransforms() {
        var painted = new AtomicReference<Double>();
        CustomNode leaf = Ui.custom(ctx -> painted.set(ctx.opacity()))
            .style(s -> s.size(20, 20).flexShrink(0));
        leaf.visual(v -> v.opacity(0.5));
        UiNode parent = Ui.column(leaf).style(s -> s.size(20, 20).flexShrink(0));
        parent.visual(v -> v.opacity(0.25));
        Canvas noTransforms = new Canvas(false);

        try (UiRuntime runtime = new UiRuntime(scope -> parent, host, 100, 100)) {
            runtime.render(noTransforms);
            assertEquals(0.125, painted.get(), 1e-9);
            assertTrue(noTransforms.opacity.isEmpty());
        }
    }

    @Test
    void fadingSubtreeInputDeactivationKeepsLayoutAndOpacityStaysPaintOnly() {
        var clicks = new AtomicInteger();
        var activeRef = new AtomicReference<State<Boolean>>();
        var opacityRef = new AtomicReference<AnimatedDouble>();
        Button target = Ui.button().style(s -> s.size(20, 20).flexShrink(0).backgroundColor(0xFFFF0000))
            .onClick(clicks::incrementAndGet);
        target.visualWhen(UiState.HOVERED, v -> v.backgroundColor(0xFF0000FF));
        Button sibling = Ui.button("sibling").style(s -> s.size(20, 20).flexShrink(0));
        UiNode subtree = Ui.column(target).style(s -> s.size(20, 20).flexShrink(0));

        try (UiRuntime runtime = new UiRuntime(scope -> {
            State<Boolean> active = scope.state(true);
            activeRef.set(active);
            AnimatedDouble opacity = scope.animated(1, TWEEN);
            opacityRef.set(opacity);
            subtree.inputEnabled(active);
            subtree.bindVisual(opacity, (v, b) -> b.opacity(v));
            return Ui.column(subtree, sibling);
        }, host, 100, 100)) {
            runtime.render(canvas, 10, 10);
            UiRect layout = target.bounds();
            assertEquals(new UiRect(0, 0, 20, 20), layout);
            assertTrue(canvas.colors.contains(0xFF0000FF), "target is hovered at the initial pointer position");

            // Opacity alone is paint-only: at opacity 0 the still-enabled button
            // keeps its layout and remains hit-testable and clickable.
            opacityRef.get().animateTo(0);
            host.millis(100);
            canvas.colors.clear();
            canvas.opacity.clear();
            runtime.render(canvas);
            // renderNode bails before pushTransform at alpha=0, so absence of
            // the target colour (and of any transform in this layout) is the
            // observable proof that nothing of the subtree painted.
            assertFalse(canvas.colors.contains(0xFFFF0000));
            assertTrue(canvas.opacity.isEmpty());
            assertEquals(layout, target.bounds());
            assertSame(target, runtime.hitTest(10, 10));
            assertTrue(runtime.mouseDown(10, 10, 0));
            assertTrue(runtime.mouseUp(10, 10, 0));
            assertEquals(1, clicks.get());

            opacityRef.get().animateTo(1);
            host.millis(200);
            runtime.render(canvas);

            // Populate the same-coordinate hover cache immediately before the
            // press so the post-deactivation render proves it is refreshed.
            canvas.colors.clear();
            runtime.render(canvas, 10, 10);
            assertTrue(canvas.colors.contains(0xFF0000FF), "target is hovered right before the press");

            // Press, then explicitly deactivate at fade-out start. Capture must
            // not deliver the release, and the subtree keeps layout and paint.
            assertTrue(runtime.mouseDown(10, 10, 0));
            assertSame(target, runtime.focused());
            activeRef.get().set(false);
            opacityRef.get().animateTo(0);
            host.millis(250);
            canvas.colors.clear();
            canvas.opacity.clear();
            runtime.render(canvas, 10, 10);

            assertFalse(subtree.inputEnabled());
            assertEquals(layout, target.bounds());
            assertTrue(canvas.opacity.contains(0.5), "subtree still paints mid-fade");
            assertTrue(canvas.colors.contains(0xFFFF0000), "subtree still paints its base colour");
            assertFalse(canvas.colors.contains(0xFF0000FF), "same-coordinate hover is refreshed after deactivation");
            assertNull(runtime.focused());
            assertFalse(runtime.capturesPointerAt(10, 10));
            assertNotSame(target, runtime.hitTest(10, 10));
            assertFalse(runtime.mouseUp(10, 10, 0));
            assertEquals(1, clicks.get(), "a press started before deactivation must not click");
            assertFalse(runtime.mouseDown(10, 10, 0));
            assertFalse(runtime.mouseUp(10, 10, 0));
            assertEquals(1, clicks.get());

            assertTrue(runtime.keyDown(UiKey.TAB, 0));
            assertSame(sibling, runtime.focused(), "Tab skips the input-inactive subtree");

            // At the fade endpoint (TWEEN started at 200 ms, so 300 ms is
            // opacity 0) the subtree is still input-inactive.
            host.millis(300);
            canvas.colors.clear();
            canvas.opacity.clear();
            runtime.render(canvas, 10, 10);
            assertFalse(subtree.inputEnabled());
            assertEquals(layout, target.bounds());
            assertFalse(canvas.colors.contains(0xFFFF0000), "nothing paints at opacity 0");
            assertTrue(canvas.opacity.isEmpty());
            assertNotSame(target, runtime.hitTest(10, 10));
            assertFalse(runtime.mouseDown(10, 10, 0));
            assertFalse(runtime.mouseUp(10, 10, 0));
            assertEquals(1, clicks.get());

            // Intentional separate policy check: re-enabling at opacity 0
            // restores eligibility, because opacity stays paint-only even
            // though the subtree remains invisible at this instant.
            activeRef.get().set(true);
            assertTrue(subtree.inputEnabled());
            canvas.colors.clear();
            canvas.opacity.clear();
            runtime.render(canvas);
            assertFalse(canvas.colors.contains(0xFFFF0000), "still invisible at opacity 0 after re-enabling");
            assertTrue(canvas.opacity.isEmpty());
            assertEquals(layout, target.bounds());
            assertSame(target, runtime.hitTest(10, 10));
            assertTrue(runtime.mouseDown(10, 10, 0));
            assertTrue(runtime.mouseUp(10, 10, 0));
            assertEquals(2, clicks.get());
        }
    }

    @Test
    void selfDeactivationDuringMouseDownPreventsCaptureEvenIfReenabledBeforeMouseUp() {
        var ups = new AtomicInteger();
        CustomNode node = Ui.custom().onInput(new CustomInputHandler() {
            @Override public boolean onMouseDown(UiNode n, double x, double y, int button) {
                n.inputEnabled(false);
                return true;
            }

            @Override public boolean onMouseUp(UiNode n, double x, double y, int button, boolean inside) {
                ups.incrementAndGet();
                return true;
            }
        }).style(s -> s.size(20, 20).flexShrink(0));

        try (UiRuntime runtime = new UiRuntime(scope -> Ui.column(node), host, 100, 100)) {
            runtime.render(canvas);
            runtime.mouseDown(10, 10, 0);
            assertFalse(node.inputEnabled());

            node.inputEnabled(true);
            assertTrue(node.inputEnabled());
            assertFalse(runtime.mouseUp(10, 10, 0));
            assertEquals(0, ups.get(), "re-enabling before mouseUp must not retroactively capture the press");
            assertSame(node, runtime.hitTest(10, 10));
        }
    }

    @Test
    void modalExitReleasesFocusAndCaptureAndReopenReusesTheMountedContent() {
        var mounts = new AtomicInteger();
        var clicks = new AtomicInteger();
        var inner = new AtomicReference<Button>();
        Button opener = Ui.button("open").style(s -> s.size(20, 20));
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.column(opener), host, 100, 100)) {
            runtime.focus(opener);
            var modal = runtime.animatedModal(() -> {
                mounts.incrementAndGet();
                Button child = Ui.button("inside").style(s -> s.size(24, 20)).onClick(clicks::incrementAndGet);
                inner.set(child);
                return child;
            }, 40, 40, Presence.builder().enter(TWEEN, v -> v.opacity(0)).exit(TWEEN, v -> v.opacity(0)).build());
            modal.open(true);
            host.millis(100);
            runtime.render(canvas);
            assertTrue(runtime.mouseDown(45, 45, 0));
            assertSame(inner.get(), runtime.focused());

            assertTrue(runtime.keyDown(UiKey.ESCAPE, 0));
            assertFalse(modal.isOpen());
            assertFalse(runtime.mouseUp(45, 45, 0));
            assertEquals(0, clicks.get());
            assertSame(opener, runtime.focused());
            assertFalse(runtime.capturesPointerAt(45, 45));
            host.millis(150);
            canvas.opacity.clear();
            runtime.render(canvas);
            assertEquals(List.of(0.5), canvas.opacity);
            assertSame(runtime, inner.get().runtime);

            modal.open(true);
            canvas.opacity.clear();
            runtime.render(canvas);
            assertEquals(List.of(0.5), canvas.opacity);
            assertEquals(1, mounts.get());
            assertSame(inner.get(), runtime.hitTest(45, 45));

            modal.open(false);
            host.millis(250);
            runtime.render(canvas);
            assertNull(inner.get().runtime);
        }
    }

    @Test
    void modalBackdropsDimLowerLayersAndFadeWithAnimatedModals() {
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.column().style(s -> s.size(100, 100).backgroundColor(0xFF000001)),
            host, 100, 100)) {
            assertThrows(IllegalStateException.class, () -> runtime.showOverlay(Ui.column(), 0, 0).backdrop(0x80000000));
            runtime.showModal(Ui.column().style(s -> s.size(20, 20).backgroundColor(0xFF000002)), 10, 10).backdrop(0x80000000);
            var modal = runtime.animatedModal(() -> Ui.column().style(s -> s.size(20, 20).backgroundColor(0xFF000003)), 40, 40,
                Presence.builder().enter(TWEEN, v -> v.opacity(0)).build()).backdrop(0x80102030);
            modal.open(true);
            host.millis(50);
            runtime.render(canvas);
            assertEquals(List.of(0xFF000001, 0x80000000, 0xFF000002, 0x40102030, 0xFF000003), canvas.colors);

            host.millis(100);
            canvas.colors.clear();
            runtime.render(canvas);
            assertEquals(List.of(0xFF000001, 0x80000000, 0xFF000002, 0x80102030, 0xFF000003), canvas.colors);
        }
    }

    @Test
    void namedVisualChannelsCombineMotionAndKeepVisibleBoundsAndHitTestingInSync() {
        var paintedOpacity = new AtomicReference<Double>();
        var animations = new ArrayList<AnimatedDouble>();
        CustomNode target = Ui.custom(ctx -> paintedOpacity.set(ctx.opacity()))
            .style(s -> s.size(20, 20).flexShrink(0));
        try (UiRuntime runtime = new UiRuntime(scope -> {
            AnimatedDouble wave = scope.animated(0, TWEEN);
            AnimatedDouble shake = scope.animated(0, TWEEN);
            AnimatedDouble bounce = scope.animated(1, TWEEN);
            animations.add(wave);
            animations.add(shake);
            animations.add(bounce);
            target.bindVisual("wave", wave, (value, visual) -> visual.translateX(value).scale(2).opacity(0.5));
            target.bindVisual("shake", shake, (value, visual) -> visual.translateX(value));
            target.bindVisual("bounce", bounce, (value, visual) -> visual.scale(value).opacity(value / 2));
            return Ui.column(target).style(s -> s.padding(20));
        }, host, 100, 100)) {
            animations.get(0).animateTo(10);
            animations.get(1).animateTo(4);
            animations.get(2).animateTo(2);
            host.millis(50);
            runtime.render(canvas);
            // Scale about (30, 30) by 2 * 1.5, then translate by 5 + 2.
            assertEquals(new UiRect(7, 0, 67, 60), target.visibleBounds());
            assertSame(target, runtime.hitTest(66, 20));
            assertNotSame(target, runtime.hitTest(6, 20));
            assertEquals(0.5 * 0.75, paintedOpacity.get(), 1e-9);
        }
    }

    @Test
    void namedVisualChannelsAccumulatePropertiesAndBackgroundFollowsRegistrationOrder() {
        var first = new AtomicReference<State<Integer>>();
        var second = new AtomicReference<State<Integer>>();
        UiNode node = Ui.column().style(s -> s.size(20, 20).flexShrink(0));
        try (UiRuntime runtime = new UiRuntime(scope -> {
            first.set(scope.state(0xFF101010));
            second.set(scope.state(0xFF202020));
            node.bindVisual("first", first.get(), (value, visual) -> visual.translateX(3).backgroundColor(value));
            node.bindVisual("second", second.get(), (value, visual) -> visual.translateX(4).backgroundColor(value));
            return Ui.column(node);
        }, host, 100, 100)) {
            runtime.render(canvas);
            assertEquals(List.of(0xFF202020), canvas.colors);
            assertEquals(new UiRect(7, 0, 27, 20), node.visibleBounds());
            first.get().set(0xFF303030);
            canvas.colors.clear();
            runtime.render(canvas);
            assertEquals(List.of(0xFF202020), canvas.colors);
            second.get().set(0xFF404040);
            canvas.colors.clear();
            runtime.render(canvas);
            assertEquals(List.of(0xFF404040), canvas.colors);
        }
    }

    @Test
    void defaultAndNamedRebindingDetachOldSubscriptionsAndUnbindIsNoOpForMissingChannel() {
        var oldDefault = new AtomicReference<State<Integer>>();
        var newDefault = new AtomicReference<State<Integer>>();
        var named = new AtomicReference<State<Integer>>();
        UiNode node = Ui.column().style(s -> s.size(20, 20).flexShrink(0));
        try (UiRuntime runtime = new UiRuntime(scope -> {
            oldDefault.set(scope.state(0xFF101010));
            newDefault.set(scope.state(0xFF202020));
            named.set(scope.state(0xFF303030));
            node.bindVisual(oldDefault.get(), (value, visual) -> visual.backgroundColor(value));
            node.bindVisual("named", named.get(), (value, visual) -> visual.translateX(5).backgroundColor(value));
            node.bindVisual(newDefault.get(), (value, visual) -> visual.backgroundColor(value));
            node.unbindVisual("never-registered");
            return Ui.column(node);
        }, host, 100, 100)) {
            runtime.render(canvas);
            assertEquals(List.of(0xFF303030), canvas.colors);
            oldDefault.get().set(0xFFAAAAAA);
            named.get().set(0xFF404040);
            canvas.colors.clear();
            runtime.render(canvas);
            assertEquals(List.of(0xFF404040), canvas.colors);
            node.unbindVisual("named");
            named.get().set(0xFF505050);
            canvas.colors.clear();
            runtime.render(canvas);
            assertEquals(List.of(0xFF202020), canvas.colors);
            node.bindVisual("named", named.get(), (value, visual) -> { });
            canvas.colors.clear();
            runtime.render(canvas);
            assertEquals(new UiRect(0, 0, 20, 20), node.visibleBounds());
            assertEquals(List.of(0xFF202020), canvas.colors);
        }
    }

    @Test
    void detachedVisualBindingsStopListeningAndRemountOnceWithLatestValue() {
        var stateRef = new AtomicReference<State<Integer>>();
        var updates = new AtomicInteger();
        CustomNode child = Ui.custom(ctx -> { }).style(s -> s.size(20, 20).flexShrink(0));
        UiNode root = Ui.column(child);
        try (UiRuntime runtime = new UiRuntime(scope -> {
            State<Integer> state = scope.state(0xFF101010);
            stateRef.set(state);
            child.bindVisual("color", state, (value, visual) -> {
                updates.incrementAndGet();
                visual.backgroundColor(value);
            });
            return root;
        }, host, 100, 100)) {
            runtime.render(canvas);
            assertEquals(1, updates.get());
            root.remove(child);
            stateRef.get().set(0xFF202020);
            assertEquals(1, updates.get());
            root.add(child);
            canvas.colors.clear();
            runtime.render(canvas);
            assertEquals(2, updates.get());
            assertEquals(List.of(0xFF202020), canvas.colors);
            stateRef.get().set(0xFF303030);
            canvas.colors.clear();
            runtime.render(canvas);
            assertEquals(3, updates.get());
            assertEquals(List.of(0xFF303030), canvas.colors);
        }
    }

    @Test
    void failedVisualRebindClearsReplacedChannelContribution() {
        var stateRef = new AtomicReference<State<Integer>>();
        UiNode node = Ui.column().style(s -> s.size(20, 20).flexShrink(0));
        try (UiRuntime runtime = new UiRuntime(scope -> {
            State<Integer> state = scope.state(10);
            stateRef.set(state);
            node.bindVisual("shift", state, (value, visual) -> visual.translateX(value));
            return Ui.column(node);
        }, host, 100, 100)) {
            runtime.render(canvas);
            assertEquals(new UiRect(10, 0, 30, 20), node.visibleBounds());
            assertThrows(IllegalStateException.class, () -> node.bindVisual("shift", stateRef.get(), (value, visual) -> {
                throw new IllegalStateException("boom");
            }));
            runtime.render(canvas);
            assertEquals(new UiRect(0, 0, 20, 20), node.visibleBounds());
        }
    }

    private static final class Clock implements UiHost {
        private long nanos;

        void millis(long value) { nanos = value * 1_000_000L; }
        @Override public long nanoTime() { return nanos; }
        @Override public TextMeasurer textMeasurer() { return text -> new Size(text.length() * 6, 8); }
    }

    private static final class Canvas implements PaintCanvas {
        private final List<UiRect> clips = new ArrayList<>();
        private final List<Integer> colors = new ArrayList<>();
        private final List<Double> opacity = new ArrayList<>();
        private final boolean transformsSupported;
        private int transformDepth;

        Canvas() { this(true); }

        Canvas(boolean transformsSupported) { this.transformsSupported = transformsSupported; }

        @Override public boolean supportsTransforms() { return transformsSupported; }
        @Override public void fillRect(int l, int t, int r, int b, int argb) { colors.add(argb); }
        @Override public void drawText(String text, int x, int y, int argb, boolean shadow) { }
        @Override public void pushClip(int l, int t, int r, int b) { clips.add(new UiRect(l, t, r, b)); }
        @Override public void popClip() { }
        @Override public void pushTransform(double x, double y, double scale, double alpha) {
            opacity.add(alpha);
            transformDepth++;
        }
        @Override public void popTransform() { transformDepth--; }
    }
}
