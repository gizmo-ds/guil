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
        private int transformDepth;

        @Override public boolean supportsTransforms() { return true; }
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
