package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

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
    void switchingMotionPrunesExistingTweensAndFiltersNewOnesWithoutMediaRules() {
        try (var runtime = mount("""
            #tile { background: black; transition: all 1s linear; }
            #tile.on { transform: translateX(10px); translate: 4px 8px; scale: 2;
                       opacity: .5; background: white; }
            """)) {
            render(runtime, 0);
            tile.addClass("on");
            render(runtime, 500);
            assertEquals(9.5, tile.visuals.displayed.x());
            runtime.motionPreference(MotionPreference.REDUCED);
            Visual reduced = tile.visuals.displayed;
            assertEquals(24, reduced.x());
            assertEquals(8, reduced.y());
            assertEquals(2, reduced.zoom());
            assertEquals(.75, reduced.alpha());
            assertEquals(0xff808080, reduced.backgroundColor());
            render(runtime, 750);
            assertEquals(.625, tile.visuals.displayed.alpha());
            assertEquals(0xffbfbfbf, tile.visuals.displayed.backgroundColor());
            tile.removeClass("on");
            render(runtime, 1250);
            assertEquals(0, tile.visuals.displayed.x());
            assertEquals(1, tile.visuals.displayed.zoom());
            assertEquals(.8125, tile.visuals.displayed.alpha());
            assertEquals(0xff606060, tile.visuals.displayed.backgroundColor());
            runtime.motionPreference(MotionPreference.OFF);
            assertEquals(1, tile.visuals.displayed.alpha());
            assertEquals(0xff000000, tile.visuals.displayed.backgroundColor());
            tile.addClass("on");
            render(runtime, 1250);
            runtime.motionPreference(MotionPreference.FULL);
            render(runtime, 1300);
            assertEquals(24, tile.visuals.displayed.x());
            assertEquals(.5, tile.visuals.displayed.alpha());
            assertEquals(0xffffffff, tile.visuals.displayed.backgroundColor());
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
    void stepsSupportAllJumpPositionsAndRejectInvalidCounts() {
        for (String value : List.of("steps(4, start)", "steps(4, jump-start)")) {
            assertEquals(.5, GcssTiming.parse(value).apply(.25));
        }
        for (String value : List.of("steps(4)", "steps(4, end)", "steps(4, jump-end)")) {
            assertEquals(.25, GcssTiming.parse(value).apply(.25));
        }
        assertEquals(.5, GcssTiming.parse("steps(1, jump-both)").apply(0));
        assertEquals(1, GcssTiming.parse("steps(2, jump-none)").apply(1));
        var strict = new GcssParser().strict(true);
        var diagnostics = new ArrayList<GcssDiagnostic>();
        var parser = new GcssParser().onDiagnostic(diagnostics::add);
        for (String declaration : List.of("transition: opacity 1s steps(0, jump-both)",
                "transition-timing-function: steps(1, jump-none)")) {
            assertThrows(IllegalArgumentException.class, () -> strict.parseDeclarations(declaration), declaration);
            var remaining = parser.parseDeclarations(declaration + "; opacity: .5");
            assertEquals(1, remaining.size());
            assertEquals("opacity", remaining.get(0).name());
        }
        assertEquals(2, diagnostics.size());
    }

    @Test
    void stepsJumpAtBothEndpointsOrOnlyInsideTheInterval() {
        try (var runtime = mount("""
            @keyframes fade { from { opacity: 0; } to { opacity: 1; } }
            #tile { animation: fade 1s steps(4, jump-both) forwards;
                    transition: transform 1s steps(4, jump-none); }
            #tile.move { transform: translateX(30px); }
            """)) {
            render(runtime, 0);
            tile.addClass("move");
            render(runtime, 249);
            assertEquals(.2, canvas.alpha, 1e-8);
            assertEquals(0, canvas.x);
            render(runtime, 250);
            assertEquals(.4, canvas.alpha, 1e-8);
            assertEquals(10, canvas.x);
            render(runtime, 999);
            assertEquals(.8, canvas.alpha, 1e-8);
            assertEquals(30, canvas.x);
            render(runtime, 1000);
            assertEquals(1, canvas.alpha);
            assertEquals(30, canvas.x);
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
    void mediaKeyframesOverrideOnlyInMatchingViewports() {
        try (var runtime = mount("""
            @keyframes fade { from { opacity: 0; } to { opacity: 1; } }
            @media (max-width: 100px) {
                @keyframes fade { from { opacity: 1; } to { opacity: 0; } }
            }
            #tile.on { animation: fade 1s linear; }
            """)) {
            tile.addClass("on");
            render(runtime, 250);
            assertEquals(.25, canvas.alpha);
            tile.removeClass("on");
            runtime.resize(100, 80);
            render(runtime, 250);
            tile.addClass("on");
            render(runtime, 500);
            assertEquals(.75, canvas.alpha);
        }
    }

    @Test
    void reducedKeyframesOnlyAnimateOpacityAndBackgroundAndOffRestoresStaticStyle() {
        try (var runtime = mount("""
            @keyframes pulse {
                from { transform: translateX(10px); translate: 4px; scale: 2; opacity: .5; background-color: black; }
                to { transform: translateX(30px); translate: 8px; scale: 3; opacity: 1; background-color: white; }
            }
            #tile { translate: 2px; background-color: red; }
            #tile.on { animation: pulse 1s linear; }
            """)) {
            runtime.motionPreference(MotionPreference.REDUCED);
            tile.addClass("on");
            render(runtime, 500);
            assertEquals(2, canvas.x);
            assertEquals(1, canvas.zoom);
            assertEquals(.75, canvas.alpha);
            assertEquals(0xff808080, canvas.color);
            runtime.motionPreference(MotionPreference.OFF);
            render(runtime, 750);
            assertEquals(1, canvas.alpha);
            assertEquals(0xffff0000, canvas.color);
            tile.removeClass("on");
            render(runtime, 750);
            tile.addClass("on");
            render(runtime, 1250);
            assertEquals(2, canvas.x);
            assertEquals(1, canvas.zoom);
            assertEquals(1, canvas.alpha);
            assertEquals(0xffff0000, canvas.color);
        }
    }

    @Test
    void reducedMotionStopsRepeatingKeyframes() {
        try (var runtime = mount("""
            @keyframes pulse { from { opacity: 1; } to { opacity: .5; } }
            #tile { animation: pulse 1s linear infinite alternate; }
            """)) {
            render(runtime, 500);
            assertEquals(.75, canvas.alpha);
            runtime.motionPreference(MotionPreference.REDUCED);
            render(runtime, 750);
            assertEquals(1, canvas.alpha);
            render(runtime, 1500);
            assertEquals(1, canvas.alpha);
        }
    }

    @Test
    void malformedFramesAndAnimationValuesAreRejected() {
        var parser = new GcssParser().strict(true);
        assertThrows(IllegalArgumentException.class, () -> parser.parse("@keyframes bad { 110% { opacity: .4; } }"));
        for (String declaration : List.of("animation: run 1s cubic-bezier(2,0,0,1)",
                "animation-duration: -1s", "animation-iteration-count: -1", "animation-play-state: stopped")) {
            assertThrows(IllegalArgumentException.class, () -> parser.parseDeclarations(declaration), declaration);
        }
    }

    @Test
    void mixedTransitionsFinishOnlyBlockedChannelsAndDoNotReplayWhenFullReturns() {
        try (var runtime = mount("""
            #tile { opacity: 0; background: black; transition: all 1s linear; }
            #tile.on { translate: 80px; scale: 2; opacity: 1; background: white; width: 40px !important; }
            """)) {
            render(runtime, 0);
            tile.addClass("on");
            render(runtime, 250);
            assertEquals(40, tile.bounds().width());
            assertEquals(20, tile.visuals.displayed.x());
            runtime.motionPreference(MotionPreference.REDUCED);
            assertEquals(80, tile.visuals.displayed.x());
            assertEquals(2, tile.visuals.displayed.zoom());
            render(runtime, 500);
            assertEquals(.5, tile.visuals.displayed.alpha());
            assertEquals(0xff808080, tile.visuals.displayed.backgroundColor());
            runtime.motionPreference(MotionPreference.FULL);
            assertEquals(80, tile.visuals.displayed.x());
            runtime.motionPreference(MotionPreference.OFF);
            assertEquals(1, tile.visuals.displayed.alpha());
            assertEquals(0xffffffff, tile.visuals.displayed.backgroundColor());
            runtime.motionPreference(MotionPreference.FULL);
            render(runtime, 600);
            assertEquals(1, tile.visuals.displayed.alpha());
            assertEquals(80, tile.visuals.displayed.x());
        }
    }

    @Test
    void motionMediaCanReplaceTransformsButCannotEnableSpatialTweens() {
        try (var runtime = mount("""
            #tile { opacity: 0; transition: all 1s linear; }
            #tile.on { opacity: 1; transform: translateX(80px); }
            @media (prefers-reduced-motion: reduce) {
                #tile.on { transform: translateX(12px); translate: 4px; opacity: .75; transition: all 1s linear 2s; }
            }
            """)) {
            render(runtime, 0);
            tile.addClass("on");
            render(runtime, 250);
            assertEquals(.25, tile.visuals.displayed.alpha());
            assertEquals(20, tile.visuals.displayed.x());
            runtime.motionPreference(MotionPreference.REDUCED);
            assertEquals(.25, tile.visuals.displayed.alpha());
            assertEquals(16, tile.visuals.displayed.x());
            render(runtime, 2750);
            assertEquals(.5, tile.visuals.displayed.alpha());
            assertEquals(16, tile.visuals.displayed.x());
            render(runtime, 3250);
            assertEquals(.75, tile.visuals.displayed.alpha());
        }
    }

    @Test
    void disabledTransitionsIgnoreDelayAndRespectStaticTransforms() {
        try (var runtime = mount("""
            #tile { opacity: .75; scale: 3; background: blue; transition: all 1s linear 10s; }
            #tile.on { opacity: .25; transform: translateX(50%); scale: 2; }
            """)) {
            render(runtime, 0);
            tile.addClass("on");
            render(runtime, 0);
            assertEquals(.75, tile.visuals.displayed.alpha());
            assertEquals(3, tile.visuals.displayed.zoom());
            runtime.motionPreference(MotionPreference.REDUCED);
            assertEquals(.75, tile.visuals.displayed.alpha());
            assertEquals(20, tile.visuals.displayed.x());
            assertEquals(2, tile.visuals.displayed.zoom());
            assertEquals(0xff0000ff, tile.visuals.displayed.backgroundColor());
            runtime.motionPreference(MotionPreference.OFF);
            assertEquals(.25, tile.visuals.displayed.alpha());
            assertEquals(20, tile.visuals.displayed.x());
            render(runtime, 10500);
            assertEquals(.25, tile.visuals.displayed.alpha());
            assertEquals(2, tile.visuals.displayed.zoom());
            assertEquals(0xff0000ff, tile.visuals.displayed.backgroundColor());
        }
    }

    @Test
    void viewportUnitsResizeWithoutRestartingAnIndependentTransition() {
        try (var runtime = mount("""
            #tile { translate: 25vw; transition: transform 1s linear; --travel: 60px; }
            #tile.on { transform: translateX(var(--travel)); }
            """)) {
            render(runtime, 0);
            tile.addClass("on");
            render(runtime, 500);
            assertEquals(80, canvas.x);
            runtime.resize(320, 100);
            render(runtime, 500);
            assertEquals(110, canvas.x);
            render(runtime, 1000);
            assertEquals(140, canvas.x);
        }
    }

    @Test
    void concurrentTransitionsUseIndependentDurationsAndTimingFunctions() {
        try (var runtime = mount("""
            #tile { opacity: .8; transition-property: opacity, translate; transition-duration: 250ms, 1s;
                    transition-timing-function: linear, steps(4, end); }
            #tile.on { opacity: .2; translate: 80px; }
            """)) {
            render(runtime, 0);
            tile.addClass("on");
            render(runtime, 125);
            assertEquals(.5, canvas.alpha, 1e-8);
            assertEquals(0, canvas.x);
            render(runtime, 625);
            assertEquals(.2, canvas.alpha, 1e-8);
            assertEquals(40, canvas.x);
            tile.removeClass("on");
            render(runtime, 1125);
            assertEquals(.8, canvas.alpha, 1e-8);
            assertEquals(20, canvas.x);
        }
    }

    @Test
    void overlayPartWithoutOwnerEffectsRefreshesAtTheSameTimestamp() {
        UiNode popup = Ui.row().registerParts("thumb").styleSheet(new GcssParser().strict(true).parse("""
            row::part(thumb) { transition: transform 1s linear, opacity 1s linear; }
            row.on::part(thumb) { transform: translateX(50%); opacity: .5; }
            """));
        UiRect thumb = new UiRect(0, 0, 12, 10);
        try (var runtime = mount(""); var layer = runtime.showOverlay(popup, 0, 0)) {
            popup.addClass("on");
            clock.now = 500_000_000;
            assertEquals(3, GcssEffects.part(popup, "thumb", clock.now, thumb).x());
            runtime.motionPreference(MotionPreference.REDUCED);
            Visual reduced = GcssEffects.part(popup, "thumb", clock.now, thumb);
            assertEquals(6, reduced.x());
            assertEquals(.75, reduced.alpha());
            runtime.motionPreference(MotionPreference.OFF);
            assertEquals(.5, GcssEffects.part(popup, "thumb", clock.now, thumb).alpha());
            runtime.motionPreference(MotionPreference.FULL);
            clock.now = 600_000_000;
            Visual full = GcssEffects.part(popup, "thumb", clock.now, thumb);
            assertEquals(6, full.x());
            assertEquals(.5, full.alpha());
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
    void malformedTransitionsAndTransformsAreDiagnosed() {
        var parser = new GcssParser().strict(true);
        assertThrows(IllegalArgumentException.class, () -> parser.parse("#tile { transition: opacity -1s; }"));
        assertThrows(IllegalArgumentException.class, () -> parser.parse("#tile { transition-property: opacity, none; }"));
        assertThrows(IllegalArgumentException.class, () -> parser.parse("#tile { transform: translateY(auto); }"));
        assertThrows(IllegalArgumentException.class, () -> parser.parse("#tile { transition: opacity 1s cubic-bezier(2,0,0,1); }"));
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
