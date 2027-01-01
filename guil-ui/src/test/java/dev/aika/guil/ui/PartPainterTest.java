package dev.aika.guil.ui;

import dev.aika.guil.Direction;
import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PartPainterTest {
    private static final int TRACK = 0xff121212;
    private static final int FILL = 0xffff6600;
    private static final int SPARK = 0xffffddaa;

    @Test
    void eachLayerDelegatesOnlyItsOwnSlotOnce() {
        List<String> calls = new ArrayList<>();
        UiTheme theme = UiTheme.builder().controlBackground(TRACK).accentColor(FILL)
            .partPainter("progress", "track", ctx -> {
                calls.add("track");
                ctx.paintDefault();
            })
            .partPainter("progress", "fill", ctx -> {
                calls.add("theme fill");
                ctx.paintDefault();
                ctx.paintDefault();
            })
            .overlayPainter("progress", ctx -> {
                assertNull(ctx.part());
                calls.add("theme frame");
                ctx.paintDefault();
            }).build();
        ProgressBar bar = Ui.progressBar().value(.25).theme(theme)
            .surfacePainter(PaintContext::paintDefault)
            .painter(ctx -> {
                calls.add("control");
                ctx.paintDefault();
                ctx.paintDefault();
            }).partPainter("fill", ctx -> {
                assertSame(ctx.node().partHandle("fill"), ctx.part());
                assertSame(ctx.part().computedStyle(), ctx.computedStyle());
                calls.add("instance fill");
                ctx.paintDefault();
                ctx.paintDefault();
                calls.add("spark");
            }).overlayPainter(ctx -> {
                calls.add("instance frame");
                ctx.paintDefault();
            });
        try (UiRuntime runtime = mount(bar)) {
            Canvas canvas = render(runtime);
            assertEquals(List.of("control", "track", "instance fill", "theme fill", "spark", "instance frame",
                "theme frame"), calls);
            assertEquals(List.of(new Fill(bar.trackBounds(), TRACK), new Fill(new UiRect(0, 0, 25, 8), FILL)), canvas.fills);
            bar.partPainter("fill", ctx -> calls.add("replacement")).overlayPainter(null);
            calls.clear();
            assertEquals(List.of(new Fill(bar.trackBounds(), TRACK)), render(runtime).fills);
            assertEquals(List.of("control", "track", "replacement", "theme frame"), calls);
        }
    }

    @Test
    void strictTextureClipUsesFilledWidthAndDoesNotLeakToDecorations() {
        for (Direction direction : List.of(Direction.LTR, Direction.RTL)) {
            ProgressBar bar = Ui.progressBar().value(.25).style(s -> s.direction(direction));
            UiRect segment = direction == Direction.RTL ? new UiRect(75, 0, 100, 8) : new UiRect(0, 0, 25, 8);
            bar.theme(UiTheme.builder().partPainter("progress", "fill", CustomPainter.clipped(ctx -> {
                assertEquals(segment, ctx.bounds());
                UiRect track = bar.trackBounds();
                ctx.canvas().fillRect(track.left(), track.top(), track.right(), track.bottom(), FILL);
            })).build());
            bar.partPainter("fill", ctx -> {
                ctx.paintDefault();
                ctx.canvas().fillRect(-100, -100, 200, 200, SPARK);
            });
            try (UiRuntime runtime = mount(bar)) {
                assertEquals(List.of(new Fill(segment, FILL), new Fill(bar.bounds(), SPARK)), render(runtime).fills);
                bar.value(0);
                assertTrue(render(runtime).fills.isEmpty());
            }
        }
    }

    @Test
    void buttonSurfaceAndRealLabelHaveIndependentDefaultsAndOverlayFollowsBoth() {
        List<String> calls = new ArrayList<>();
        Button button = Ui.button("Run").theme(UiTheme.builder().buttonBackground(TRACK)
            .surfacePainter("button", ctx -> {
                assertNull(ctx.part());
                calls.add("theme");
                ctx.paintDefault();
            }).partPainter("button", "label", ctx -> {
                calls.add("theme label");
                ctx.paintDefault();
            }).build());
        button.surfacePainter(ctx -> {
            calls.add("surface");
            ctx.paintDefault();
        }).partPainter("label", ctx -> {
            assertSame(button, ctx.part().owner());
            assertSame(button.children().get(0), ctx.node());
            assertSame(ctx.node().style(), ctx.part().style());
            assertTrue(ctx.node().computedStyle().sameValues(ctx.part().computedStyle()));
            calls.add("label");
            ctx.paintDefault();
        }).overlayPainter(ctx -> calls.add("frame"));
        try (UiRuntime runtime = mount(button)) {
            Canvas canvas = render(runtime);
            assertEquals(List.of("surface", "theme", "label", "theme label", "frame"), calls);
            assertEquals(List.of("Run"), canvas.text);
            assertEquals(List.of(new Fill(button.bounds(), TRACK)), canvas.fills);
            button.partPainter("label", ctx -> { });
            assertTrue(render(runtime).text.isEmpty());
        }
    }

    @Test
    void indicatorCanBeInstalledAndRemovedAfterMountAndDelegateToTheGlyph() {
        Dropdown<String> dropdown = Ui.dropdown("A", "B");
        dropdown.partPainter("menu", ctx -> ctx.paintDefault());
        try (UiRuntime runtime = mount(dropdown)) {
            assertEquals(List.of("A"), render(runtime).text);
            dropdown.partPainter("arrow", ctx -> {
                assertSame(dropdown.button(), ctx.node());
                assertSame(dropdown, ctx.part().owner());
                assertEquals(dropdown.button().indicatorBounds(), ctx.bounds());
                ctx.paintDefault();
            });
            assertEquals(List.of("A", " ▾"), render(runtime).text);
            dropdown.partPainter("arrow", ctx -> { });
            assertEquals(List.of("A"), render(runtime).text);
            assertFalse(dropdown.button().indicatorBounds().isEmpty());
            dropdown.partPainter("arrow", null);
            assertEquals(List.of("A"), render(runtime).text);
            assertTrue(dropdown.button().indicatorBounds().isEmpty());
        }
    }

    @Test
    void validatesNamesButAllowsDeferredAndRepeatedParts() {
        assertThrows(IllegalArgumentException.class, () -> Ui.progressBar().partPainter("border", ctx -> { }));
        assertThrows(IllegalArgumentException.class, () -> UiTheme.builder().partPainter("progress", "bad name", ctx -> { }));
        assertThrows(IllegalArgumentException.class, () -> UiTheme.builder().surfacePainter("#button", ctx -> { }));
        Checkbox checkbox = Ui.checkbox().partPainter("label", ctx -> { }).label("Late");
        try (UiRuntime runtime = mount(checkbox)) {
            assertTrue(render(runtime).text.isEmpty());
            checkbox.partPainter("label", null);
            assertEquals(List.of("Late"), render(runtime).text);
        }
        List<StylePart> seen = new ArrayList<>();
        CustomNode root = Ui.custom(ctx -> { });
        StylePart first = root.createPart("badge"), second = root.createPart("badge");
        root.partPainter("badge", ctx -> seen.add(ctx.part()));
        root.painter(ctx -> {
            ctx.paintGcssBox(first, new UiRect(0, 0, 10, 8));
            ctx.paintGcssBox(second, new UiRect(10, 0, 20, 8));
        });
        try (UiRuntime runtime = mount(root)) {
            render(runtime);
            assertEquals(List.of(first, second), seen);
        }
    }

    @Test
    void themeSnapshotsAreIndependentAndMatchExactGcssTypes() {
        CustomPainter painter = ctx -> ctx.canvas().fillRect(0, 0, 1, 1, SPARK);
        UiTheme.Builder builder = UiTheme.builder().partPainter("health", "fill", painter);
        UiTheme theme = builder.build();
        builder.partPainter("health", "fill", null);
        UiTheme cleared = theme.toBuilder().partPainter("health", "fill", null).build();
        assertNull(builder.build().partPainter("health", "fill"));
        assertNull(cleared.partPainter("health", "fill"));
        assertSame(painter, theme.partPainter("health", "fill"));
        ProgressBar bar = Ui.progressBar().value(1).theme(theme);
        try (UiRuntime runtime = mount(bar)) {
            assertTrue(render(runtime).fills.isEmpty());
            bar.styleType("health");
            assertEquals(List.of(new Fill(new UiRect(0, 0, 1, 1), SPARK)), render(runtime).fills);
            bar.theme(cleared);
            assertTrue(render(runtime).fills.isEmpty());
        }
    }

    @Test
    void nestedVirtualPartTransformsReachTheHostAndUnwind() {
        CustomNode root = Ui.custom(ctx -> { });
        StylePart outer = root.createPart("outer"), inner = root.createPart("inner");
        root.styleSheet(GcssStyleSheet.parse("""
            custom { transform: translateX(1px); }
            custom::part(outer) { transform: translateX(2px); }
            custom::part(inner) { transform: translateX(4px); opacity: .5; background: red; }
            """));
        root.painter(ctx -> ctx.paintGcssBox(outer, ctx.bounds()));
        root.partPainter("outer", ctx -> ctx.paintGcssBox(inner, ctx.bounds()));
        List<String> events = new ArrayList<>();
        Canvas canvas = new Canvas() {
            @Override public boolean supportsTransforms() { return true; }
            @Override public void pushTransform(double x, double y, double scale, double opacity) {
                events.add(x + "/" + opacity);
            }
            @Override public void popTransform() { events.add("pop"); }
        };
        try (UiRuntime runtime = mount(root)) {
            runtime.render(canvas);
            assertEquals(List.of("1.0/1.0", "2.0/1.0", "4.0/0.5", "pop", "pop", "pop"), events);
        }
    }

    @Test
    void virtualPartsApplyOpacityExactlyOnceAndSkipHiddenParts() {
        ProgressBar bar = Ui.progressBar().value(.5).style("opacity: .5").partPainter("fill", ctx -> {
            assertEquals(.25, ctx.opacity());
            ctx.paintDefault();
            ctx.canvas().fillRect(1, 0, 2, 1, SPARK);
        });
        bar.styleSheet(GcssStyleSheet.parse("progress::part(fill) { opacity: .5; background: #ff6600; }"));
        try (UiRuntime runtime = mount(bar)) {
            assertEquals(List.of(0x40ff6600, 0x40ffddaa), render(runtime).fills.stream().map(Fill::argb).toList());
            for (String hidden : List.of("opacity: 0", "display: none", "visibility: hidden", "width: 0")) {
                bar.styleSheet(GcssStyleSheet.parse("progress::part(fill) { " + hidden + "; }"));
                assertTrue(render(runtime).fills.isEmpty(), hidden);
            }
        }
    }

    @Test
    void delegatingToTheBuiltInBoxPreservesItsOutlineOutsideThePart() {
        ProgressBar bar = Ui.progressBar().value(.5).styleSheet(GcssStyleSheet.parse(
            "progress::part(fill) { height: 4px; background: red; outline: 1px solid blue; }"));
        try (UiRuntime runtime = mount(bar)) {
            List<Fill> expected = render(runtime).fills;
            assertTrue(expected.stream().anyMatch(f -> f.bounds().contains(50, 4)));
            bar.partPainter("fill", PaintContext::paintDefault);
            assertEquals(expected, render(runtime).fills);
        }
    }

    @Test
    void surfaceAndRealPartPaintersKeepOuterShadowsWithoutLettingPlainNodesOverdraw() {
        String gcss = "background: #336699; box-shadow: 2px 1px 6px 2px #000; outline: 1px solid red; outline-offset: 2px;";
        CustomPainter overdraw = ctx -> ctx.canvas().fillRect(-100, -100, 200, 200, SPARK);
        for (boolean part : new boolean[]{false, true}) {
            UiNode box = Ui.row().style(gcss).style(s -> s.size(20, 10));
            UiNode root = Ui.column(box).style(s -> s.padding(14).size(40, 50));
            if (part) box.partOf(root, "card");
            try (UiRuntime runtime = new UiRuntime(scope -> root, () -> text -> Size.ZERO, 40, 50)) {
                List<Fill> expected = render(runtime).fills;
                assertTrue(expected.stream().anyMatch(f -> !box.bounds().contains(f.bounds())));
                for (CustomPainter painter : List.<CustomPainter>of(PaintContext::paintDefault, PaintContext::paintGcssBox)) {
                    if (part) root.partPainter("card", painter);
                    else box.surfacePainter(painter);
                    assertEquals(expected, render(runtime).fills);
                }
                box.style("box-shadow: inset 0 0 4px #000; outline: none");
                if (part) root.partPainter("card", overdraw);
                else box.surfacePainter(overdraw);
                assertEquals(List.of(new Fill(box.bounds(), SPARK)), render(runtime).fills);
            }
        }
    }

    @Test
    void gcssBoxInsideARealPartUsesTheNodesThemeAndInteractionBackground() {
        Dropdown<String> dropdown = Ui.dropdown("A", "B").theme(UiTheme.builder()
            .buttonBackground(TRACK).buttonHoverBackground(FILL).build());
        for (CustomPainter painter : List.<CustomPainter>of(PaintContext::paintDefault, PaintContext::paintGcssBox)) {
            dropdown.partPainter("trigger", painter);
            try (UiRuntime runtime = mount(dropdown)) {
                UiRect bounds = dropdown.button().bounds();
                assertEquals(List.of(new Fill(bounds, TRACK)), render(runtime).fills);
                Canvas canvas = new Canvas();
                runtime.render(canvas, 4, 4);
                assertEquals(List.of(new Fill(bounds, FILL)), canvas.fills);
            }
        }
    }

    @Test
    void scrollbarThemePartsWorkWithAndWithoutAStyleSheet() {
        for (String gcss : List.of("", "button { color: red; }", "scrollbar::part(track) { background: #222; }")) {
            List<String> calls = new ArrayList<>();
            UiNode content = Ui.column().style(s -> s.size(10, 200).flexShrink(0));
            ScrollView scroll = Ui.scroll(content).theme(UiTheme.builder()
                .partPainter("scrollbar", "track", ctx -> calls.add("track"))
                .partPainter("scrollbar", "thumb", ctx -> calls.add("thumb")).build());
            scroll.styleSheet(GcssStyleSheet.parse(gcss)).style(s -> s.size(40, 40));
            try (UiRuntime runtime = new UiRuntime(scope -> scroll, () -> text -> Size.ZERO, 40, 40)) {
                render(runtime);
                assertEquals(List.of("track", "thumb"), calls, gcss);
            }
        }
    }

    @Test
    void indicatorPressAndSliderTrackHoverAreLocalToThePart() {
        List<String> states = new ArrayList<>();
        CustomPainter record = ctx -> states.add(ctx.part().name() + "/" + ctx.hovered() + "/" + ctx.pressed());
        Checkbox checkbox = Ui.checkbox("Enable").partPainter("indicator", record);
        try (UiRuntime runtime = mount(checkbox)) {
            assertTrue(runtime.mouseDown(4, 4, 0));
            runtime.render(new Canvas(), 4, 4);
            assertTrue(runtime.mouseUp(4, 4, 0));
            runtime.render(new Canvas(), 20, 4);
            assertEquals(List.of("indicator/true/true", "indicator/false/false"), states);
        }
        states.clear();
        Slider slider = Ui.slider(0, 10).value(5).partPainter("track", record)
            .partPainter("fill", record).partPainter("thumb", record);
        try (UiRuntime runtime = mount(slider)) {
            runtime.render(new Canvas(), 12, 4);
            assertEquals(List.of("track/true/false", "fill/true/false", "thumb/false/false"), states);
            states.clear();
            slider.value(0);
            runtime.render(new Canvas(), 12, 4);
            assertEquals(List.of("track/true/false", "fill/false/false", "thumb/false/false"), states);
        }
    }

    @Test
    void tabIndicatorUsesTheStripFocusAndDisabledState() {
        List<PaintContext> indicators = new ArrayList<>();
        Tabs tabs = Ui.tabs(new Tabs.Tab("One", Ui.row()), new Tabs.Tab("Two", Ui.row()))
            .partPainter("indicator", indicators::add);
        try (UiRuntime runtime = mount(tabs)) {
            assertTrue(runtime.focus(tabs, true));
            render(runtime);
            tabs.disabled(true);
            render(runtime);
            assertEquals(2, indicators.size());
            PaintContext focused = indicators.get(0);
            assertSame(tabs, focused.node());
            assertSame(tabs.partHandle("indicator"), focused.part());
            assertTrue(focused.focused());
            assertTrue(focused.focusVisible());
            assertFalse(focused.disabled());
            PaintContext disabled = indicators.get(1);
            assertTrue(disabled.disabled());
            assertFalse(disabled.focused());
            assertFalse(disabled.focusVisible());
        }
    }

    @Test
    void aTabSkinStillAllowsIndicatorAndArrowOverrides() {
        List<String> calls = new ArrayList<>();
        UiTheme theme = UiTheme.builder().painter(Tabs.TabPainter.class, (ctx, index, active) -> ctx.paintDefault())
            .painter(Tabs.ArrowPainter.class, (ctx, left) -> {
                calls.add(left ? "left" : "right");
                ctx.paintDefault();
            }).build();
        Tabs tabs = Ui.tabs(new Tabs.Tab("Long first tab", Ui.text("A")), new Tabs.Tab("Second", Ui.text("B")))
            .theme(theme).style(s -> s.size(76, 60))
            .partPainter("indicator", ctx -> calls.add("selected"))
            .partPainter("arrow", ctx -> {
                calls.add("arrow");
                ctx.paintDefault();
            });
        try (UiRuntime runtime = new UiRuntime(scope -> tabs, () -> text -> new Size(text.length() * 6, 10), 76, 60)) {
            Canvas canvas = render(runtime);
            assertEquals(List.of("selected", "arrow", "left", "arrow", "right"), calls);
            assertFalse(canvas.fills.isEmpty());
            calls.clear();
            tabs.partPainter("arrow", ctx -> { });
            assertTrue(render(runtime).fills.isEmpty());
            assertEquals(List.of("selected"), calls);
        }
    }

    @Test
    void virtualizedOptionsCanDelegateThroughTheSpecializedThemeToButtonPainting() {
        List<String> calls = new ArrayList<>();
        Dropdown<String> dropdown = Ui.dropdown("One", "Two").virtualize(12).theme(UiTheme.builder().buttonBackground(TRACK)
            .painter(Dropdown.OptionPainter.class, (ctx, index, selected, highlighted) -> {
                calls.add("option " + index);
                ctx.paintDefault();
            }).build()).partPainter("option", ctx -> {
                calls.add(ctx.part().name());
                ctx.paintDefault();
            });
        try (UiRuntime runtime = new UiRuntime(scope -> dropdown, () -> text -> new Size(30, 10), 100, 80)) {
            assertTrue(runtime.focus(dropdown.button()));
            assertTrue(runtime.keyDown(UiKey.ENTER));
            Canvas canvas = render(runtime);
            assertEquals(List.of("option", "option 0", "option", "option 1"), calls);
            assertEquals(3, canvas.fills.stream().filter(f -> f.argb() == TRACK).count());
        }
    }

    @Test
    void aThrowingPainterDoesNotLeakClipsOrDefaultDelegates() {
        List<PaintContext> captured = new ArrayList<>();
        ProgressBar bar = Ui.progressBar().value(.5).fillColor(FILL).partPainter("fill", CustomPainter.clipped(ctx -> {
            captured.add(ctx);
            throw new IllegalStateException("paint");
        }));
        try (UiRuntime runtime = mount(bar)) {
            Canvas canvas = new Canvas();
            assertThrows(IllegalStateException.class, () -> runtime.render(canvas));
            captured.get(0).paintDefault();
            assertTrue(canvas.clips.isEmpty());
            assertTrue(canvas.fills.isEmpty());
            bar.partPainter("fill", null);
            assertEquals(List.of(new Fill(new UiRect(0, 0, 50, 8), FILL)), render(runtime).fills);
        }
    }

    private static UiRuntime mount(UiNode root) {
        root.style(s -> s.size(100, 8));
        return new UiRuntime(scope -> root, () -> text -> new Size(text.length() * 6, 8), 100, 8);
    }

    private static Canvas render(UiRuntime runtime) {
        Canvas canvas = new Canvas();
        runtime.render(canvas, -1, -1);
        assertTrue(canvas.clips.isEmpty());
        return canvas;
    }

    private record Fill(UiRect bounds, int argb) { }

    private static class Canvas implements PaintCanvas {
        final ArrayDeque<UiRect> clips = new ArrayDeque<>();
        final List<Fill> fills = new ArrayList<>();
        final List<String> text = new ArrayList<>();

        private UiRect clip(UiRect area) { return clips.isEmpty() ? area : clips.peek().intersect(area); }
        @Override public void fillRect(int left, int top, int right, int bottom, int argb) {
            UiRect area = clip(new UiRect(left, top, right, bottom));
            if (!area.isEmpty()) fills.add(new Fill(area, argb));
        }
        @Override public void drawText(String value, int x, int y, int argb, boolean shadow) { text.add(value); }
        @Override public void pushClip(int left, int top, int right, int bottom) {
            clips.push(clip(new UiRect(left, top, right, bottom)));
        }
        @Override public void popClip() { clips.pop(); }
    }
}
