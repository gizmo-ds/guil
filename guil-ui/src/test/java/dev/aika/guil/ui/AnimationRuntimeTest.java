package dev.aika.guil.ui;

import dev.aika.guil.Size;
import dev.aika.guil.ui.animation.AnimatedDouble;
import dev.aika.guil.ui.animation.Easing;
import dev.aika.guil.ui.animation.Motion;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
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

    private static final class Clock implements UiHost {
        private long nanos;

        void millis(long value) { nanos = value * 1_000_000L; }
        @Override public long nanoTime() { return nanos; }
        @Override public TextMeasurer textMeasurer() { return text -> new Size(text.length() * 6, 8); }
    }

    private static final class Canvas implements PaintCanvas {
        @Override public void fillRect(int l, int t, int r, int b, int argb) { }
        @Override public void drawText(String text, int x, int y, int argb) { }
        @Override public void pushClip(int l, int t, int r, int b) { }
        @Override public void popClip() { }
    }
}
