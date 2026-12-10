package dev.aika.guil.ui;

import dev.aika.guil.Size;
import dev.aika.guil.ui.animation.AnimatedDouble;
import dev.aika.guil.ui.animation.Easing;
import dev.aika.guil.ui.animation.Motion;
import dev.aika.guil.ui.animation.Presence;
import dev.aika.guil.ui.animation.Transition;
import dev.aika.guil.ui.animation.UiState;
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
            animated.get().setTarget(10);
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
            modal.setOpen(true);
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
            animated.get().setTarget(10);
            host.millis(50);
            runtime.render(canvas);

            // At 50 ms the animated value is 5, so the animated parent contributes
            // opacity 0.5: 0.5 (animated) * 0.4 (static) * 0.5 (leaf) = 0.1.
            assertEquals(0.1, painted.get(leaf), 1e-9);
            assertEquals(1.0, painted.get(sibling), 1e-9);
        }
    }

    @Test
    void paintContextOpacityIsOneWhenCanvasDoesNotSupportTransforms() {
        var painted = new AtomicReference<Double>();
        CustomNode leaf = Ui.custom(ctx -> painted.set(ctx.opacity()))
            .style(s -> s.size(20, 20).flexShrink(0));
        leaf.visual(v -> v.opacity(0.5));
        UiNode parent = Ui.column(leaf).style(s -> s.size(20, 20).flexShrink(0));
        parent.visual(v -> v.opacity(0.25));
        Canvas noTransforms = new Canvas(false);

        try (UiRuntime runtime = new UiRuntime(scope -> parent, host, 100, 100)) {
            runtime.render(noTransforms);
            assertEquals(1.0, painted.get(), 1e-9);
            assertTrue(noTransforms.opacity.isEmpty());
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
            modal.setOpen(true);
            host.millis(100);
            runtime.render(canvas);
            assertTrue(runtime.mouseDown(45, 45, 0));
            assertSame(inner.get(), runtime.focused());

            assertTrue(runtime.keyDown(UiKey.ESCAPE, false));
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

            modal.setOpen(true);
            canvas.opacity.clear();
            runtime.render(canvas);
            assertEquals(List.of(0.5), canvas.opacity);
            assertEquals(1, mounts.get());
            assertSame(inner.get(), runtime.hitTest(45, 45));

            modal.setOpen(false);
            host.millis(250);
            runtime.render(canvas);
            assertNull(inner.get().runtime);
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
        @Override public void drawText(String text, int x, int y, int argb) { }
        @Override public void pushClip(int l, int t, int r, int b) { clips.add(new UiRect(l, t, r, b)); }
        @Override public void popClip() { }
        @Override public void pushTransform(double x, double y, double scale, double alpha) {
            opacity.add(alpha);
            transformDepth++;
        }
        @Override public void popTransform() { transformDepth--; }
    }
}
