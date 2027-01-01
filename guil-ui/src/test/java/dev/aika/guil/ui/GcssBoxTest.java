package dev.aika.guil.ui;

import dev.aika.guil.Length;
import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GcssBoxTest {
    private static final int RED = 0xffff0000;
    private static final int GREEN = 0xff00ff00;
    private static final int BLUE = 0xff0000ff;

    @Test
    void sidesCompeteIndependentlyAndHiddenEdgesDoNotConsumeLayoutSpace() {
        UiNode box = Ui.row().style("""
            color: #00f; border-left-width: 2px !important; border: solid 1px currentColor;
            border-color: #f00 currentColor #0f0; border-right: 4px hidden #123;
            border-bottom-style: none; border-bottom-width: 3px;
            """);
        try (UiRuntime runtime = mount(box, 20, 10)) {
            Canvas canvas = render(runtime);
            var layout = box.style().layoutStyle();
            assertEquals(Length.ZERO, layout.borderRight());
            assertEquals(Length.ZERO, layout.borderBottom());
            assertEquals(Length.px(2), layout.borderLeft());
            assertEquals(RED, canvas.pixel(8, 0));
            assertEquals(BLUE, canvas.pixel(1, 5));
            assertEquals(0, canvas.pixel(2, 5));
            assertEquals(0, canvas.pixel(19, 5));
            assertEquals(0, canvas.pixel(8, 9));
            box.style("border: none; border-top-style: solid; color: #0f0");
            assertEquals(GREEN, render(runtime).pixel(8, 2));
            assertEquals(Length.px(3), box.style().layoutStyle().borderTop());
            box.style("border: 2px solid red; border-top-style: initial");
            assertEquals(0, render(runtime).pixel(8, 0));
            assertEquals(Length.ZERO, box.style().layoutStyle().borderTop());
        }
    }

    @Test
    void javaBorderColorCompetesWithImportantSideColorAndTransparentIsNotFallback() {
        UiNode box = Ui.row().style(s -> s.border(2).borderColor(RED)).style("""
            border-color: #0f0; border-top-color: #00f !important; border-right-color: transparent !important;
            """);
        try (UiRuntime runtime = mount(box, 16, 10)) {
            Canvas canvas = render(runtime);
            assertEquals(BLUE, canvas.pixel(8, 0));
            assertEquals(0, canvas.pixel(15, 5));
            assertEquals(RED, canvas.pixel(8, 9));
            assertEquals(RED, canvas.pixel(1, 3));
        }
    }

    @Test
    void unpaintedBorderStillInsetsShadowsAndAllowsIndividualEdges() {
        UiNode box = Ui.row().style(s -> s.border(2)).style("background: blue; box-shadow: inset 2px 0 red");
        try (UiRuntime runtime = mount(box, 16, 10)) {
            Canvas canvas = render(runtime);
            assertEquals(BLUE, canvas.pixel(0, 5));
            assertEquals(RED, canvas.pixel(2, 5));
            assertEquals(BLUE, canvas.pixel(4, 5));
            box.style("color: #0f0; border-color: transparent; border-left-color: currentColor");
            canvas = render(runtime);
            assertEquals(GREEN, canvas.pixel(0, 5));
            assertEquals(0, canvas.pixel(15, 5));
        }
    }

    @Test
    void mixedStrokePatternsKeepGapsAndDoNotDoublePaintTranslucentCorners() {
        UiNode box = Ui.row().style("border: 3px double #00ff0080; border-top: 1px dashed #f00; border-left: 1px dotted #00f");
        try (UiRuntime runtime = mount(box, 20, 12)) {
            Canvas canvas = render(runtime);
            assertEquals(RED, canvas.pixel(6, 0));
            assertEquals(0, canvas.pixel(10, 0));
            assertEquals(BLUE, canvas.pixel(0, 4));
            assertEquals(0, canvas.pixel(0, 5));
            assertEquals(0x8000ff00, canvas.pixel(8, 11));
            assertEquals(0, canvas.pixel(8, 10));
            assertEquals(0x8000ff00, canvas.pixel(8, 9));
            assertEquals(1, canvas.fills.stream().filter(f -> f.rect.contains(19, 11)).count());
        }
    }

    @Test
    void roundedCornersClipAllLayersAndCurrentColorFollowsInheritedText() {
        UiNode box = Ui.row().style("background: currentColor; border-radius: 75% / 100%; border-bottom-right-radius: 0");
        UiNode root = Ui.column(box).style("color: #00f");
        box.style(s -> s.size(14, 10));
        try (UiRuntime runtime = mount(root, 14, 10)) {
            Canvas canvas = render(runtime);
            assertEquals(0, canvas.pixel(0, 0));
            assertEquals(0, canvas.pixel(13, 0));
            assertEquals(BLUE, canvas.pixel(7, 0));
            assertEquals(BLUE, canvas.pixel(13, 9));
            root.style("color: #0f0");
            assertEquals(GREEN, render(runtime).pixel(7, 5));
        }
    }

    @Test
    void gradientsUseUnclippedCoordinatesHardStopsAndPremultipliedAlpha() {
        UiNode box = Ui.row().style("background: linear-gradient(to right, #f00 0% 50%, #00f 50%); color: #0f0");
        try (UiRuntime runtime = mount(box, 10, 6)) {
            Canvas canvas = render(runtime);
            assertEquals(RED, canvas.pixel(4, 0));
            assertEquals(BLUE, canvas.pixel(5, 5));
            box.style("background-image: linear-gradient(90deg, currentColor, transparent); color: #0f0");
            canvas = render(runtime);
            assertEquals(0xf200ff00, canvas.pixel(0, 2));
            assertEquals(0x7300ff00, canvas.pixel(5, 2));
            box.style("background-image: linear-gradient(blue, red); background: #0f0");
            assertEquals(GREEN, render(runtime).pixel(3, 3));
        }
    }

    @Test
    void repeatedPartsWithSharedStyleKeepIndependentTransitionsAndPaint() {
        UiNode owner = Ui.row().style(s -> s.size(40, 10));
        StylePart first = owner.createPart("item");
        StylePart second = owner.createPart("item");
        first.hovered(true);
        owner.styleSheet(GcssStyleSheet.parse("""
            :root::part(item) { background: red; opacity: 1; transition: opacity 100ms linear; }
            :root::part(item):hover { opacity: 0; }
            """));
        var clock = new UiHost() {
            long nanos;
            @Override public long nanoTime() { return nanos; }
            @Override public TextMeasurer textMeasurer() { return text -> Size.ZERO; }
        };
        owner.surfacePainter(context -> {
            UiRect left = new UiRect(0, 0, 20, 10), right = new UiRect(20, 0, 40, 10);
            assertEquals(.5, first.visual(context, left).alpha(), 1e-8);
            assertEquals(1, second.visual(context, right).alpha());
            context.paintGcssBox(first, left);
            context.paintGcssBox(second, right);
        });
        try (UiRuntime runtime = new UiRuntime(scope -> owner, clock, 40, 10)) {
            runtime.layout();
            first.hovered(false);
            // Intern identical target styles while only the first part is fading in.
            owner.gcss.partStyles.put(first.key, second.style());
            GcssEffects.updateParts(owner, owner.gcss);
            clock.nanos = 50_000_000L;
            Canvas canvas = render(runtime);
            assertEquals(0x80ff0000, canvas.pixel(5, 5));
            assertEquals(RED, canvas.pixel(25, 5));
        }
    }

    @Test
    void tabHeaderPaintsTheIndicatorUsingTheTabsTimeline() {
        Tabs tabs = Ui.tabs(new Tabs.Tab("One", Ui.row()));
        tabs.styleSheet(GcssStyleSheet.parse(":root::part(indicator) { background: red; opacity: .5; }"));
        try (UiRuntime runtime = new UiRuntime(scope -> tabs, () -> text -> new Size(30, 10), 100, 40)) {
            Canvas canvas = render(runtime);
            UiRect header = tabs.children().get(0).children().get(0).bounds();
            assertEquals(0x80ff0000, canvas.pixel(header.left() + 1, header.bottom() - 1));
        }
    }

    @Test
    void gradientDoesNotRestartOrEmitOutsideVisiblePart() {
        UiNode box = Ui.row().style("background: linear-gradient(to bottom, #00f 50%, #f00 50%)");
        UiRect visible = new UiRect(1, 4, 8, 10);
        box.surfacePainter(context -> GcssBox.paint(context, box.style(), context.bounds(), visible, null));
        try (UiRuntime runtime = mount(box, 10, 10)) {
            Canvas canvas = render(runtime);
            assertEquals(BLUE, canvas.pixel(3, 4));
            assertEquals(RED, canvas.pixel(3, 5));
            assertTrue(canvas.fills.stream().allMatch(fill -> visible.contains(fill.rect)));
        }
    }

    @Test
    void hostReceivesUnclippedCornerGradientAndResolvedStops() {
        UiNode box = Ui.row().style("""
            color: #0f0; background: linear-gradient(to top right, red 0% 2px, currentColor 2px, blue, red);
            """);
        UiRect bounds = new UiRect(2, 3, 10, 9);
        box.surfacePainter(ctx -> GcssBox.paint(ctx, box.style(), bounds, new UiRect(4, 5, 12, 10), null));
        try (UiRuntime runtime = mount(box, 12, 10)) {
            assertGradient(runtime, (clip, gradient) -> {
                assertEquals(bounds, gradient.bounds());
                assertEquals(new UiRect(4, 5, 10, 9), clip);
                assertEquals(0, gradient.radius());
                assertEquals(.6, gradient.dx(), 1e-8);
                assertEquals(-.8, gradient.dy(), 1e-8);
                assertEquals(4.7, gradient.start(), 1e-8);
                int[] colors = {RED, RED, GREEN, BLUE, RED};
                double[] positions = {0, 2, 2, 5.8, 9.6};
                assertEquals(colors.length, gradient.stopCount());
                for (int i = 0; i < colors.length; i++) {
                    assertEquals(colors[i], gradient.color(i));
                    assertEquals(positions[i], gradient.position(i), 1e-8);
                }
            });
        }
    }

    @Test
    void hostReceivesAngledGradientOnlyForUniformCircularCorners() {
        String background = "background: linear-gradient(30deg, red, blue); border-radius: ";
        UiNode box = Ui.row().style(background + "3px").visual(v -> v.translateX(2));
        try (UiRuntime runtime = mount(box, 12, 8)) {
            assertGradient(runtime, (clip, gradient) -> {
                assertEquals(new UiRect(0, 0, 10, 8), clip);
                assertEquals(new UiRect(0, 0, 12, 8), gradient.bounds());
                assertEquals(3, gradient.radius());
                assertEquals(.5, gradient.dx(), 1e-8);
                assertEquals(-Math.sqrt(3) / 2, gradient.dy(), 1e-8);
            });
            for (String radius : List.of("4px 2px", "4px / 3px")) {
                box.style(background + radius);
                Canvas canvas = renderFallback(runtime);
                assertEquals(0, canvas.pixel(0, 0));
                assertEquals(255, canvas.pixel(6, 4) >>> 24);
            }
        }
    }

    @Test
    void simulatedOpacityFallsBackAndTintsAfterGradientInterpolation() {
        UiNode box = Ui.row().style("opacity: .5; background: linear-gradient(to right, #0f0, transparent)");
        try (UiRuntime runtime = mount(box, 10, 6)) {
            assertEquals(0x0700ff00, renderFallback(runtime).pixel(9, 2));
        }
    }

    @Test
    void transformedHostReceivesShadowLayersInPaintOrderWithoutRectExpansion() {
        record Layer(UiRect clip, UiRect bounds, double radius, int x, int y, int blur, int spread, int color, boolean inset) { }
        var layers = new ArrayList<Layer>();
        Canvas host = new Canvas() {
            @Override public boolean supportsTransforms() { return true; }
            @Override public void fillBoxShadow(UiRect clip, BoxShadow shadow) {
                layers.add(new Layer(clip, shadow.bounds(), shadow.radius(), shadow.offsetX(), shadow.offsetY(),
                    shadow.blur(), shadow.spread(), shadow.color(), shadow.inset()));
            }
        };
        UiNode box = Ui.row().style(s -> s.size(16, 12).border(2)).visual(v -> v.translateX(2)).style("""
            color: #0f0; border-radius: 5px;
            box-shadow: -2px 1px 3px -1px currentColor, 3px 0 #ff000080, inset 1px -2px 4px 2px blue;
            """);
        try (UiRuntime runtime = mount(Ui.column(box).style(s -> s.padding(4)), 24, 20)) {
            runtime.render(host, 0, 0);
            UiRect clip = new UiRect(-2, 0, 22, 20);
            UiRect outer = new UiRect(4, 4, 20, 16);
            UiRect inner = new UiRect(6, 6, 18, 14);
            assertEquals(List.of(
                new Layer(clip, outer, 5, 3, 0, 0, 0, 0x80ff0000, false),
                new Layer(clip, outer, 5, -2, 1, 3, -1, GREEN, false),
                new Layer(inner, inner, 3, 1, -2, 4, 2, BLUE, true)), layers);
            assertTrue(host.fills.isEmpty());
        }
    }

    @Test
    void complexContoursAndSimulatedOpacityKeepShadowsOnCpu() {
        UiNode box = Ui.row().style(s -> s.size(16, 12));
        try (UiRuntime runtime = mount(Ui.column(box).style(s -> s.padding(4)), 24, 20)) {
            for (String radius : List.of("5px / 3px", "5px 2px")) {
                box.style("box-shadow: 3px 0 red; border-radius: " + radius);
                assertEquals(RED, renderFallback(runtime).pixel(21, 10));
            }
            box.style("border-radius: 5px; border-left-width: 2px; box-shadow: inset 3px 0 blue");
            assertEquals(BLUE, renderFallback(runtime).pixel(6, 10));
            box.style("border-radius: 0; box-shadow: 3px 0 red; opacity: .5");
            assertEquals(0x80ff0000, renderFallback(runtime).pixel(21, 10));
        }
    }

    @Test
    void shadowsAndOutlineOverflowTheBoxButNotItsAncestorAndDoNotAffectLayout() {
        UiNode box = Ui.row().style(s -> s.size(10, 8)).style("""
            outline: currentColor solid 1px; outline-offset: 1px; color: #0f0;
            box-shadow: 4px 0 0 #f00, inset 2px 0 #00f;
            """);
        UiNode root = Ui.column(box).style(s -> s.padding(5).clip());
        try (UiRuntime runtime = mount(root, 22, 18)) {
            Canvas canvas = render(runtime);
            assertEquals(new UiRect(5, 5, 15, 13), box.bounds());
            assertEquals(GREEN, canvas.pixel(3, 8));
            assertEquals(0, canvas.pixel(4, 8));
            assertEquals(BLUE, canvas.pixel(6, 8));
            assertEquals(0, canvas.pixel(10, 8));
            assertEquals(RED, canvas.pixel(15, 8));
            assertEquals(GREEN, canvas.pixel(16, 8));
            assertEquals(RED, canvas.pixel(18, 8));
            box.style("box-shadow: 0 0 4px 1px currentColor; color: #f00; background: #0000ff80");
            canvas = render(runtime);
            assertEquals(0x800000ff, canvas.pixel(10, 8));
            assertTrue(canvas.fills.stream().filter(f -> (f.color & 0xffffff) == 0xff0000)
                .allMatch(f -> f.rect.intersect(box.bounds()).isEmpty()));
            assertTrue((canvas.pixel(15, 8) >>> 24) > (canvas.pixel(18, 8) >>> 24));
            assertEquals(0xff0000, canvas.pixel(18, 8) & 0xffffff);
            assertTrue(canvas.fills.stream().allMatch(f -> root.bounds().contains(f.rect)));
        }
    }

    @Test
    void strictParsingRejectsMalformedLayersRadiiAndNegativeWidths() {
        GcssParser parser = new GcssParser().strict(true);
        for (String invalid : List.of("border: -1px solid", "border-top: dashed solid", "border-radius: 2px /",
            "border-radius: 1px / 2px / 3px", "box-shadow: 1px 1px -1px red", "box-shadow: 1px 2px,",
            "background: linear-gradient(to top bottom, red, blue)", "background: linear-gradient(red)",
            "background: red, linear-gradient(black, white)", "outline-offset: 5%")) {
            assertThrows(IllegalArgumentException.class, () -> parser.parseDeclarations(invalid), invalid);
        }
    }

    @Test
    void surfaceOwnsTheBoxAndOverlayFollowsChildContent() {
        var order = new ArrayList<String>();
        UiNode child = Ui.custom(ctx -> order.add("child")).style(s -> s.size(5, 5));
        UiNode root = Ui.custom(ctx -> order.add("content")).add(child).style("background: #ff000080")
            .surfacePainter(ctx -> {
                order.add("surface");
                ctx.paintGcssBox();
            }).overlayPainter(ctx -> order.add("overlay"));
        try (UiRuntime runtime = mount(root, 20, 10)) {
            Canvas canvas = render(runtime);
            assertEquals(List.of("surface", "content", "child", "overlay"), order);
            assertEquals(List.of(new Fill(root.bounds(), 0x80ff0000)), canvas.fills);
        }
    }

    @Test
    void fullControlPainterSuppressesBothGcssAndSurfaceCallback() {
        Slider slider = Ui.slider(0, 1).style("background: red; border: solid 1px blue")
            .surfacePainter(ctx -> fail("duplicate surface"))
            .painter(ctx -> ctx.canvas().fillRect(1, 1, 2, 2, GREEN));
        try (UiRuntime runtime = mount(slider, 20, 10)) {
            assertEquals(List.of(new Fill(new UiRect(1, 1, 2, 2), GREEN)), render(runtime).fills);
        }
    }

    private static UiRuntime mount(UiNode root, int width, int height) {
        root.style(style -> style.size(width, height));
        return new UiRuntime(scope -> root, () -> text -> Size.ZERO, width, height);
    }

    private static Canvas render(UiRuntime runtime) {
        Canvas canvas = new Canvas();
        runtime.render(canvas, 0, 0);
        return canvas;
    }

    private record Fill(UiRect rect, int color) { }

    private static void assertGradient(UiRuntime runtime, java.util.function.BiConsumer<UiRect, LinearGradient> check) {
        var host = new Canvas() {
            int calls;
            @Override public boolean supportsTransforms() { return true; }
            @Override public void fillLinearGradient(UiRect clip, LinearGradient gradient) {
                calls++;
                check.accept(clip, gradient);
            }
            @Override public void fillRect(int left, int top, int right, int bottom, int argb) {
                fail("Unexpected CPU gradient expansion");
            }
        };
        runtime.render(host, 0, 0);
        assertEquals(1, host.calls);
    }

    private static Canvas renderFallback(UiRuntime runtime) {
        Canvas canvas = new Canvas() {
            @Override public void fillLinearGradient(UiRect clip, LinearGradient gradient) {
                fail("Expected CPU gradient fallback");
            }
            @Override public void fillBoxShadow(UiRect clip, BoxShadow shadow) {
                fail("Expected CPU shadow fallback");
            }
        };
        runtime.render(canvas, 0, 0);
        return canvas;
    }

    private static class Canvas implements PaintCanvas {
        private final List<Fill> fills = new ArrayList<>();
        private final ArrayDeque<UiRect> clips = new ArrayDeque<>();

        int pixel(int x, int y) {
            for (int i = fills.size() - 1; i >= 0; i--) {
                Fill fill = fills.get(i);
                if (fill.rect.contains(x, y)) return fill.color;
            }
            return 0;
        }

        @Override public void fillRect(int left, int top, int right, int bottom, int argb) {
            UiRect rect = new UiRect(left, top, right, bottom);
            assertFalse(rect.isEmpty());
            assertNotEquals(0, argb >>> 24);
            if (!clips.isEmpty()) rect = clips.peek().intersect(rect);
            if (!rect.isEmpty()) fills.add(new Fill(rect, argb));
        }

        @Override public void drawText(String text, int x, int y, int argb, boolean shadow) { }

        @Override public void pushClip(int left, int top, int right, int bottom) {
            UiRect rect = new UiRect(left, top, right, bottom);
            clips.push(clips.isEmpty() ? rect : clips.peek().intersect(rect));
        }

        @Override public void popClip() { clips.pop(); }
    }
}
