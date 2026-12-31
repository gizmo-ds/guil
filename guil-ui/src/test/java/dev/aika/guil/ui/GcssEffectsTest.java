package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GcssEffectsTest {
    private final Clock clock = new Clock();
    private final Canvas canvas = new Canvas();
    private final UiNode tile = Ui.column().id("tile").style(s -> s.size(20, 10));

    private UiRuntime mount(String gcss) {
        GcssStyleSheet sheet = new GcssParser().strict(true).parse(gcss);
        return new UiRuntime(scope -> Ui.column(tile).styleSheet(sheet), clock, 200, 100);
    }

    private void render(UiRuntime runtime, long millis) {
        clock.now = millis * 1_000_000;
        canvas.alpha = canvas.zoom = 1;
        canvas.x = canvas.y = 0;
        canvas.color = 0;
        runtime.render(canvas);
    }

    @Test
    void transformsComposeWithJavaAndOperateOnThePaintAndInputBoxOnly() {
        tile.visual(v -> v.translateX(5).opacity(.5));
        try (var runtime = mount("""
            #tile { transform-origin: left top; transform: scale(2) translate(50%, 4px);
                    opacity: 50%; background-color: red; }
            """)) {
            render(runtime, 0);
            assertEquals(new UiRect(0, 0, 20, 10), tile.bounds());
            assertEquals(25, canvas.x);
            assertEquals(8, canvas.y);
            assertEquals(2, canvas.zoom);
            assertEquals(.25, canvas.alpha);
            assertEquals(0xffff0000, canvas.color);
            assertSame(tile, runtime.hitTest(60, 20));
            assertNotSame(tile, runtime.hitTest(10, 5));
            tile.parent.styleSheet(null);
            render(runtime, 20);
            assertEquals(.5, canvas.alpha);
            assertEquals(5, canvas.x);
            assertEquals(1, canvas.zoom);
        }
    }

    @Test
    void transitionsHaveIndependentClocksAndReverseFromTheDisplayedValue() {
        try (var runtime = mount("""
            #tile { opacity: 1; transition: opacity 200ms linear 50ms, transform 100ms linear,
                    background-color 100ms linear; background-color: #f00; }
            #tile.on { opacity: .2; transform: translateX(40px); background-color: #00f; }
            """)) {
            render(runtime, 0);
            tile.addClass("on");
            render(runtime, 50);
            assertEquals(1, canvas.alpha);
            assertEquals(20, canvas.x);
            assertEquals(0xff800080, canvas.color);
            render(runtime, 100);
            assertEquals(.8, canvas.alpha, 1e-8);
            assertEquals(40, canvas.x);
            tile.removeClass("on");
            render(runtime, 125);
            assertEquals(.8, canvas.alpha, 1e-8);
            assertEquals(30, canvas.x);
            render(runtime, 350);
            assertEquals(1, canvas.alpha);
            assertEquals(0, canvas.x);
            assertEquals(0xffff0000, canvas.color);
        }
    }

    @Test
    void hoverChangesTriggerTransitionsWithoutMovingLayout() {
        try (var runtime = mount("""
            #tile { transition: opacity 100ms linear; }
            #tile:hover { opacity: .2; }
            """)) {
            render(runtime, 0);
            runtime.render(canvas, 5, 5);
            clock.now = 50_000_000;
            runtime.render(canvas, 5, 5);
            assertEquals(.6, canvas.alpha, 1e-8);
            assertEquals(new UiRect(0, 0, 20, 10), tile.bounds());
        }
    }

    @Test
    void timingOverridesAndNegativeDelaysAreSampledAtTheStyleChange() {
        try (var runtime = mount("""
            #tile { transition: all 1s linear; transition-delay: -500ms;
                    transition-timing-function: cubic-bezier(.42, 0, 1, 1); }
            #tile.on { opacity: .2; }
            """)) {
            render(runtime, 0);
            tile.addClass("on");
            render(runtime, 0);
            assertEquals(1 - .8 * .315357, canvas.alpha, 1e-5);
            render(runtime, 500);
            assertEquals(.2, canvas.alpha, 1e-8);
        }
    }

    @Test
    void keyframesUseIndependentPropertyStopsVariablesAndFractionalPlayback() {
        try (var runtime = mount("""
            @keyframes move {
                to { transform: translateX(var(--travel)); opacity: .9; }
                50% { opacity: .7; }
                from { transform: translateX(0); opacity: .1; }
            }
            #tile { --travel: 60px; animation: 1s linear 100ms 1.5 alternate both move; }
            #tile.hold { animation-play-state: paused; }
            """)) {
            render(runtime, 0);
            assertEquals(.1, canvas.alpha, 1e-8);
            render(runtime, 350);
            assertEquals(.4, canvas.alpha, 1e-8);
            assertEquals(15, canvas.x);
            tile.addClass("hold");
            render(runtime, 1350);
            assertEquals(15, canvas.x);
            tile.removeClass("hold");
            render(runtime, 2100);
            assertEquals(60, canvas.x);
            render(runtime, 3100);
            assertEquals(30, canvas.x);
            assertEquals(.7, canvas.alpha, 1e-8);
        }
    }

    @Test
    void viewportUnitsInKeyframesResizeWithoutRestartingPlayback() {
        try (var runtime = mount("""
            @keyframes move { from { translate: 0; } to { translate: 50vw; } }
            #tile { animation: move 1s linear; }
            """)) {
            render(runtime, 500);
            assertEquals(50, canvas.x);
            runtime.resize(320, 100);
            render(runtime, 500);
            assertEquals(80, canvas.x);
        }
    }

    @Test
    void concurrentAnimationsFillMissingEndpointsAndReleaseTheUnderlyingStyle() {
        try (var runtime = mount("""
            @keyframes blink { 25%, 75% { opacity: .2; } }
            @keyframes shift { from { translate: 0; } to { translate: 80px; } }
            #tile { opacity: .8; animation: blink 1s linear, shift 1s steps(4, end) infinite; }
            """)) {
            render(runtime, 125);
            assertEquals(.5, canvas.alpha, 1e-8);
            assertEquals(0, canvas.x);
            render(runtime, 625);
            assertEquals(.2, canvas.alpha, 1e-8);
            assertEquals(40, canvas.x);
            render(runtime, 1300);
            assertEquals(.8, canvas.alpha, 1e-8);
            assertEquals(20, canvas.x);
        }
    }

    @Test
    void virtualThumbTransitionsResolveAgainstThePartRatherThanTheOwner() {
        Slider slider = Ui.slider(0, 10).value(5);
        slider.style(s -> s.size(100, 20));
        var sheet = new GcssParser().strict(true).parse("""
            slider::part(thumb) { width: 10px; height: 10px; background: red; opacity: .4;
                                  transition: transform 100ms linear; }
            slider.on::part(thumb) { transform: translateX(100%); }
            """);
        try (var runtime = new UiRuntime(scope -> Ui.column(slider).styleSheet(sheet), clock, 160, 80)) {
            render(runtime, 0);
            assertEquals(.4, canvas.alpha, 1e-8);
            assertEquals(0xffff0000, canvas.color);
            slider.addClass("on");
            render(runtime, 50);
            assertEquals(5, canvas.x);
            assertEquals(10, slider.thumbBounds().width());
        }
    }

    @Test
    void virtualThumbScalesAroundItsOwnGcssOriginThroughoutATransition() {
        Slider slider = Ui.slider(0, 10).value(5);
        slider.style(s -> s.size(100, 20));
        var sheet = new GcssParser().strict(true).parse("""
            slider::part(thumb) { width: 12px; height: 10px; background: red; transform: scale(2); }
            slider.corner::part(thumb) { transform-origin: left top; }
            slider.offset::part(thumb) { transform-origin: 25% 2px; transform: scale(3);
                                         transition: transform 100ms linear; }
            """);
        try (var runtime = new UiRuntime(scope -> Ui.column(slider).styleSheet(sheet), clock, 160, 80)) {
            render(runtime, 0);
            UiRect thumb = slider.thumbBounds();
            assertTrue(thumb.left() > 0 && thumb.top() > 0);
            assertEquals(2, canvas.zoom);
            assertEquals(-(thumb.left() + 6), canvas.x);
            assertEquals(-(thumb.top() + 5), canvas.y);

            slider.addClass("corner");
            render(runtime, 0);
            assertEquals(-thumb.left(), canvas.x);
            assertEquals(-thumb.top(), canvas.y);

            slider.removeClass("corner");
            slider.addClass("offset");
            render(runtime, 50);
            assertEquals(2.5, canvas.zoom);
            assertEquals(-1.5 * (thumb.left() + 3), canvas.x);
            assertEquals(-1.5 * (thumb.top() + 2), canvas.y);
            assertEquals(0xffff0000, canvas.color);
        }
    }

    @Test
    void malformedFramesAndTimeValuesAreDiagnosed() {
        var parser = new GcssParser().strict(true);
        assertThrows(IllegalArgumentException.class, () -> parser.parse("#tile { transition: opacity -1s; }"));
        assertThrows(IllegalArgumentException.class, () -> parser.parse("@keyframes bad { 110% { opacity: .4; } }"));
        assertThrows(IllegalArgumentException.class, () -> parser.parse("#tile { transform: translateY(auto); }"));
        assertThrows(IllegalArgumentException.class, () -> parser.parse("#tile { animation: run 1s cubic-bezier(2,0,0,1); }"));
    }

    private static final class Clock implements UiHost {
        long now;
        @Override public long nanoTime() { return now; }
        @Override public TextMeasurer textMeasurer() { return text -> new Size(text.length() * 6, 8); }
    }

    private static final class Canvas implements PaintCanvas {
        double x, y, zoom, alpha;
        int color;
        @Override public boolean supportsTransforms() { return true; }
        @Override public void pushTransform(double x, double y, double zoom, double alpha) {
            this.x = x;
            this.y = y;
            this.zoom = zoom;
            this.alpha = alpha;
        }
        @Override public void popTransform() { }
        @Override public void fillRect(int left, int top, int right, int bottom, int argb) { color = argb; }
        @Override public void drawText(String text, int x, int y, int argb, boolean shadow) { }
        @Override public void pushClip(int left, int top, int right, int bottom) { }
        @Override public void popClip() { }
    }
}
