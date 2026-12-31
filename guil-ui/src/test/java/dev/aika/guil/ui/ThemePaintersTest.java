package dev.aika.guil.ui;

import dev.aika.guil.Direction;
import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Covers theme painter dispatch and fallback drawing. */
class ThemePaintersTest {
    private static UiTheme.Builder tabTheme() {
        return UiTheme.builder().metrics(m -> m.tabPadding(6, 10).tabGap(2));
    }

    private static UiTheme.Builder glyphTheme() {
        return UiTheme.builder().metrics(m -> m.dropdownArrowWidth(-1).cycleIndicatorWidth(-1));
    }

    @Test
    void unstyledControlsRetainGeometryAndTextWithoutDecorations() {
        Button button = Ui.button("Run");
        Checkbox checkbox = Ui.checkbox("Remember").checked(true);
        Slider slider = Ui.slider(0, 10).value(4).disabled(true);
        ProgressBar bar = Ui.progressBar().value(.5);
        ScrollView scroll = Ui.scroll(Ui.spacer().style(s -> s.size(60, 150).flexShrink(0)))
            .style(s -> s.size(60, 20));
        UiNode root = Ui.column(button, checkbox, slider, bar, scroll);
        try (UiRuntime runtime = new UiRuntime(scope -> root, host(UiTheme.DEFAULT), 160, 140)) {
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas, 1, 1);
            assertEquals(List.of(new Label("Run", 0xff000000), new Label("Remember", 0xff000000)), canvas.labels);
            assertTrue(canvas.fills.isEmpty());
            assertEquals(button.children().get(0).bounds().height(), button.bounds().height());
            assertEquals(checkbox.bounds().left(), checkbox.indicatorBounds().left());
            assertEquals(checkbox.indicatorBounds().right(), checkbox.children().get(1).bounds().left());
            assertFalse(slider.thumbBounds().isEmpty());
            assertFalse(bar.bounds().isEmpty());
            assertTrue(scroll.maxScrollY() > 0);
            assertTrue(runtime.focus(button));
            runtime.render(canvas, -1, -1);
            assertTrue(canvas.fills.stream().anyMatch(fill -> fill.argb() == 0xff000000));
        }
    }

    @Test
    void labelAndIndicatorPartsFollowOwnerStateAndRestoreGeometryWhenRemoved() {
        Button button = Ui.button("Before");
        Checkbox checkbox = Ui.checkbox("Toggle");
        UiNode root = Ui.column(button, checkbox);
        try (UiRuntime runtime = new UiRuntime(scope -> root, host(UiTheme.DEFAULT), 150, 90)) {
            UiRect original = checkbox.indicatorBounds();
            root.styleSheet(GcssStyleSheet.parse("""
                button::part(label) { color: #112233; }
                checkbox::part(label) { color: #445566; }
                checkbox::part(indicator) { width: 20px; height: 16px; border: 1px solid #aabbcc; }
                checkbox:checked::part(mark) { width: 50%; height: 6px; background: #abcdef; }
                """));
            button.label("After");
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas, -1, -1);
            assertEquals(List.of(new Label("After", 0xff112233), new Label("Toggle", 0xff445566)), canvas.labels);
            UiRect box = checkbox.indicatorBounds();
            assertEquals(20, box.width());
            assertEquals(16, box.height());
            assertEquals(box.right(), checkbox.children().get(1).bounds().left());
            assertTrue(canvas.fills.stream().anyMatch(fill -> fill.argb() == 0xffaabbcc));
            assertFalse(canvas.fills.stream().anyMatch(fill -> fill.argb() == 0xffabcdef));
            checkbox.checked(true);
            canvas.fills.clear();
            runtime.render(canvas, -1, -1);
            assertTrue(canvas.fills.contains(new Fill(new UiRect(box.left() + 5, box.top() + 5,
                box.right() - 5, box.bottom() - 5), 0xffabcdef)));
            root.styleSheet(null);
            canvas.fills.clear();
            runtime.render(canvas, -1, -1);
            assertEquals(original, checkbox.indicatorBounds());
            assertTrue(canvas.fills.isEmpty());
        }
    }

    @Test
    void switchPaintersLeaveLateBoundLabelsVisibleAndRestoreTheTheme() {
        Switch control = Ui.toggleSwitch().uncheckedLabel("Off").style(s -> s.gap(6));
        var theme = UiTheme.builder().partPainter("switch", "track", ctx -> {
            UiRect track = ctx.bounds();
            ctx.canvas().fillRect(track.left(), track.top(), track.right(), track.bottom(), 0xff112233);
        }).build();
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.row(control), host(theme.toBuilder().build()), 120, 32)) {
            assertEquals(control.trackBounds().width(), control.bounds().width());
            control.label(RichText.plain("Sound")).painter(ctx -> ctx.canvas().fillRect(1, 1, 4, 4, 0xff445566));
            var canvas = new RecordingCanvas();
            runtime.render(canvas, -1, -1);
            assertEquals(List.of(new Label("Sound", 0xff000000)), canvas.labels);
            assertEquals(List.of(new Fill(new UiRect(1, 1, 4, 4), 0xff445566)), canvas.fills);
            control.painter(null);
            canvas.fills.clear();
            canvas.labels.clear();
            runtime.render(canvas, -1, -1);
            assertEquals(List.of(new Fill(control.trackBounds(), 0xff112233)), canvas.fills);
            assertEquals(List.of(new Label("Off", 0xff000000), new Label("Sound", 0xff000000)), canvas.labels);
        }
    }

    @Test
    void switchLabelsKeepSpanColorsAndClipNativeTextAgainstTheMovingThumb() {
        var clock = new UiHost() {
            long nanos;
            @Override public long nanoTime() { return nanos; }
            @Override public TextMeasurer textMeasurer() { return text -> new Size(text.length() * 6, 10); }
        };
        HostText nativeLabel = new HostText() {
            @Override public Size measure(float maxWidth, boolean wrap) { return new Size(48, 10); }
            @Override public void paint(PaintContext ctx, UiRect bounds, boolean wrap, TextHorizontalAlign align) {
                ctx.canvas().fillRect(-100, -100, 400, 400, ctx.textColor());
            }
        };
        Switch control = Ui.toggleSwitch("Sound").checkedLabel(nativeLabel)
            .uncheckedLabel(RichText.builder().append("Off").append("!", 0xff445566).build())
            .thumbMotion(Motion.tween(Duration.ofMillis(100), Easing.LINEAR));
        UiNode root = Ui.row(control).styleSheet(GcssStyleSheet.parse(
            "switch::part(track) { width: 44px; color: #112233; }"));
        try (UiRuntime runtime = new UiRuntime(scope -> root, clock, 140, 32)) {
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas);
            assertEquals(List.of(new Label("Off", 0xff112233), new Label("!", 0xff445566),
                new Label("Sound", 0xff000000)), canvas.labels);
            assertTrue(canvas.fills.isEmpty());

            control.checked(true);
            clock.nanos = 50_000_000;
            canvas.labels.clear();
            runtime.render(canvas);
            assertEquals(List.of(new Label("Sound", 0xff000000)), canvas.labels);
            assertEquals(1, canvas.fills.size());
            Fill nativeText = canvas.fills.get(0);
            assertEquals(0xff112233, nativeText.argb());
            assertTrue(control.trackBounds().contains(nativeText.rect()));
            assertTrue(nativeText.rect().right() <= control.thumbBounds().left());

            clock.nanos = 100_000_000;
            root.style(s -> s.direction(Direction.RTL));
            canvas.fills.clear();
            runtime.render(canvas);
            assertEquals(1, canvas.fills.size());
            assertTrue(canvas.fills.get(0).rect().left() >= control.thumbBounds().right());
        }
    }

    @Test
    void switchPartPaintersOverlayGcssWithinTheVisiblePartAndRestoreThemeDefaults() {
        UiTheme theme = UiTheme.builder()
            .partPainter("switch", "track", ctx -> {
                ctx.paintDefault();
                ctx.canvas().fillRect(-100, -100, 400, 400, 0xff111111);
            })
            .partPainter("switch", "thumb", ctx -> {
                ctx.paintDefault();
                ctx.canvas().fillRect(-100, -100, 400, 400, 0xff222222);
            }).build();
        List<PaintContext> parts = new ArrayList<>();
        CustomPainter overdraw = CustomPainter.clipped(ctx -> {
            parts.add(ctx);
            ctx.paintDefault();
            ctx.canvas().fillRect(-100, -100, 400, 400, 0xffabcdef);
        });
        Switch control = Ui.toggleSwitch().checked(true).checkedLabel("On")
            .partPainter("track", overdraw).partPainter("thumb", overdraw)
            .style(s -> s.size(60, 20).flexShrink(0));
        UiNode root = Ui.row(control).style(s -> s.clip()).styleSheet(GcssStyleSheet.parse("""
            switch::part(track) { width: 44px; background: #123456; color: #445566; }
            switch::part(thumb) { background: #654321; }
            """));
        try (UiRuntime runtime = new UiRuntime(scope -> root, host(theme.toBuilder().build()), 36, 20)) {
            // Put the text in the same paint sequence as the GCSS boxes and overlays.
            RecordingCanvas canvas = new RecordingCanvas() {
                @Override public void drawText(String text, int x, int y, int argb, boolean shadow) {
                    fillRect(x, y, x + 1, y + 1, argb);
                }
            };
            runtime.render(canvas, 5, 10);
            assertEquals(List.of(0xff123456, 0xff111111, 0xffabcdef, 0xff445566, 0xff654321, 0xff222222, 0xffabcdef),
                canvas.fills.stream().map(Fill::argb).toList());
            assertEquals(List.of(control.trackBounds(), control.thumbBounds()),
                parts.stream().map(PaintContext::bounds).toList());
            assertEquals(List.of("track", "thumb"), parts.stream().map(ctx -> ctx.part().name()).toList());
            assertTrue(parts.get(0).hovered());
            assertFalse(parts.get(1).hovered());
            for (PaintContext part : parts) {
                assertSame(control, part.node());
                assertEquals(part.bounds().intersect(root.visibleBounds()), part.visibleBounds());
                assertTrue(canvas.fills.contains(new Fill(part.visibleBounds(), 0xffabcdef)));
            }

            control.partPainter("track", null).partPainter("thumb", null);
            canvas.fills.clear();
            runtime.render(canvas);
            assertEquals(List.of(0xff123456, 0xff111111, 0xff445566, 0xff654321, 0xff222222),
                canvas.fills.stream().map(Fill::argb).toList());
            assertEquals(control.visibleBounds(), canvas.fills.get(1).rect());
            assertEquals(control.visibleBounds(), canvas.fills.get(4).rect());
        }
    }

    @Test
    void sliderPartDecorationUsesRoundedGeometryUnlessOverriddenByAPainter() {
        Slider slider = Ui.slider(0, 100).value(50).style(s -> s.size(100, 20));
        slider.styleSheet(GcssStyleSheet.parse("""
            slider::part(track) { height: 6px; background-color: #123456; }
            slider::part(fill) { background-color: #abcdef; }
            slider::part(thumb) { width: 12px; height: 12px; background-color: #ff0000; border-radius: 50%; }
            """));
        try (UiRuntime runtime = new UiRuntime(scope -> slider, host(UiTheme.DEFAULT), 100, 20)) {
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas, -1, -1);
            assertTrue(canvas.fills.contains(new Fill(new UiRect(0, 7, 100, 13), 0xff123456)));
            assertTrue(canvas.fills.contains(new Fill(new UiRect(0, 7, 50, 13), 0xffabcdef)));
            var thumb = canvas.fills.stream().filter(fill -> fill.argb() == 0xffff0000).map(Fill::rect).toList();
            assertTrue(thumb.stream().anyMatch(rect -> rect.contains(50, 10)));
            assertFalse(thumb.stream().anyMatch(rect -> rect.contains(44, 4)));
            slider.painter(ctx -> ctx.canvas().fillRect(0, 0, 1, 1, 0xff765432));
            canvas.fills.clear();
            runtime.render(canvas, -1, -1);
            assertEquals(List.of(new Fill(new UiRect(0, 0, 1, 1), 0xff765432)), canvas.fills);
        }
    }

    @Test
    void colorChangesRepaintWithoutRebuildingBounds() {
        UiNode label = Ui.text("Label");
        UiNode group = Ui.column(label);
        UiNode root = Ui.column(group, Ui.tabs(new Tabs.Tab("Tab", Ui.text("Content"))));
        // An independently built set of equal metrics must also reuse geometry.
        UiTheme red = UiTheme.DEFAULT.toBuilder().metrics(UiMetrics.builder().build()).textColor(0xffff0000).build();
        try (UiRuntime runtime = new UiRuntime(scope -> root, host(UiTheme.DEFAULT), 400, 240)) {
            runtime.layout();
            UiRect bounds = label.bounds();
            runtime.theme(red);
            assertLabelColor(runtime, label, bounds, red.textColor());
            group.theme(UiTheme.DEFAULT);
            assertLabelColor(runtime, label, bounds, UiTheme.DEFAULT.textColor());
            group.theme(null);
            assertLabelColor(runtime, label, bounds, red.textColor());
        }
    }

    private static void assertLabelColor(UiRuntime runtime, UiNode label, UiRect bounds, int color) {
        RecordingCanvas canvas = new RecordingCanvas();
        runtime.render(canvas, -1, -1);
        assertTrue(canvas.labels.contains(new Label("Label", color)));
        assertSame(bounds, label.bounds());
    }

    @Test
    void thumbBoundsMatchHostPaintingAndTrackTheCurrentValue() {
        Slider slider = Ui.slider(-1, 1).value(0).style(s -> s.size(101, 20));
        assertEquals(UiRect.EMPTY, slider.thumbBounds());
        UiTheme theme = UiTheme.builder().buttonHoverBackground(0xff456789).build();
        try (UiRuntime runtime = new UiRuntime(scope -> slider, host(theme), 101, 20)) {
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas, -1, -1);
            assertEquals(new UiRect(47, 1, 55, 19), slider.thumbBounds());
            assertTrue(canvas.fills.contains(new Fill(slider.thumbBounds(), theme.buttonHoverBackground())));
            assertEquals(0, slider.value(-1).thumbBounds().left());
            assertEquals(101, slider.value(1).thumbBounds().right());
        }
    }

    @Test
    void themePaintersSeeUnclippedControlPartsBeforeVisualTransforms() {
        List<UiRect> parts = new ArrayList<>();
        UiTheme theme = UiTheme.builder()
            .partPainter("slider", "thumb", ctx -> parts.add(ctx.bounds()))
            .partPainter("checkbox", "indicator", ctx -> parts.add(ctx.bounds()))
            .build();
        Slider slider = Ui.slider(1, 1).style(s -> s.size(100, 20));
        Checkbox checkbox = Ui.checkbox("Label").style(s -> s.size(100, 20).padding(2, 4));
        UiNode root = Ui.column(slider, checkbox).style(s -> s.size(100, 40));
        root.visual(v -> v.translateX(-6));
        try (UiRuntime runtime = new UiRuntime(scope -> root, host(theme), 100, 40)) {
            runtime.render(new RecordingCanvas(true));
            assertEquals(List.of(new UiRect(0, 1, 8, 19), new UiRect(4, 24, 16, 36)), parts);
            assertEquals(List.of(slider.thumbBounds(), checkbox.indicatorBounds()), parts);
        }
    }

    @Test
    void panelPainterAppliesOnlyToOptedInNodesAndClipsToVisibleBounds() {
        List<UiNode> painted = new ArrayList<>();
        UiTheme theme = UiTheme.builder()
            .surfacePainter("panel", context -> {
                painted.add(context.node());
                // Deliberately overdraw far outside the node to prove the runtime clips it.
                context.canvas().fillRect(-100, -100, 400, 400, 0xFF00FF00);
            })
            .build();
        UiNode panel = Ui.column().panelBackground(true).style(style -> style.size(40, 20));
        UiNode plain = Ui.column().style(style -> style.size(40, 20).backgroundColor(0xFF112233));
        UiNode root = Ui.column(panel, plain).style(style -> style.size(100, 60));

        try (UiRuntime runtime = new UiRuntime(scope -> root, host(theme), 100, 60)) {
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas, 0, 0);

            assertEquals(List.of(panel), painted, "only the opted-in node reaches the panel painter");
            assertTrue(canvas.fills.contains(new Fill(new UiRect(0, 0, 40, 20), 0xFF00FF00)),
                "panel paint is clipped to the node's visible bounds");
            assertTrue(canvas.fills.contains(new Fill(new UiRect(0, 20, 40, 40), 0xFF112233)),
                "the sibling keeps its own background");
            assertTrue(canvas.fills.stream()
                    .noneMatch(fill -> fill.argb() == 0xFF00FF00 && !fill.rect().equals(new UiRect(0, 0, 40, 20))),
                "panel paint does not bleed past the node");
        }
    }

    @Test
    void panelBackgroundFallsBackToStyleBackgroundAndBorderWithoutPainter() {
        UiTheme theme = UiTheme.builder().build();
        UiNode panel = Ui.column().panelBackground(true).style(style -> style.size(40, 20)
            .backgroundColor(0xFF112233).border(1).borderColor(0xFF445566));

        try (UiRuntime runtime = new UiRuntime(scope -> panel, host(theme), 40, 20)) {
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas, 0, 0);

            assertTrue(canvas.fills.contains(new Fill(new UiRect(0, 0, 40, 20), 0xFF112233)),
                "opt-in keeps the style background when the theme has no panel painter");
            assertTrue(canvas.fills.contains(new Fill(new UiRect(0, 0, 40, 1), 0xFF445566)), "top border");
            assertTrue(canvas.fills.contains(new Fill(new UiRect(0, 19, 40, 20), 0xFF445566)), "bottom border");
            assertTrue(canvas.fills.contains(new Fill(new UiRect(0, 0, 1, 20), 0xFF445566)), "left border");
            assertTrue(canvas.fills.contains(new Fill(new UiRect(39, 0, 40, 20), 0xFF445566)), "right border");
        }
    }

    @Test
    void panelBackgroundLeavesControlsThatPaintThemselvesAlone() {
        List<UiNode> painted = new ArrayList<>();
        UiTheme theme = UiTheme.builder().surfacePainter("panel", context -> painted.add(context.node())).build();
        Button button = Ui.button("ok").style(style -> style.size(40, 20));
        button.panelBackground(true);

        try (UiRuntime runtime = new UiRuntime(scope -> button, host(theme), 40, 20)) {
            runtime.render(new RecordingCanvas(), 0, 0);
            assertTrue(painted.isEmpty(), "controls overriding paintSelf keep their own painting");
        }
    }

    @Test
    void scrollbarThicknessTracksThemeChangesUnderAStationaryPointer() {
        assertEquals(4, UiTheme.DEFAULT.metrics().scrollbarThickness());
        assertThrows(IllegalArgumentException.class, () -> UiTheme.builder().metrics(m -> m.scrollbarThickness(0)));
        assertThrows(IllegalArgumentException.class, () -> UiTheme.builder().metrics(m -> m.scrollbarThickness(-1)));
        UiTheme thick = UiTheme.builder().metrics(m -> m.scrollbarThickness(12)).build().toBuilder().build();
        assertEquals(12, thick.metrics().scrollbarThickness());
        List<Boolean> hover = new ArrayList<>();
        UiNode child = Ui.button("child").style(s -> s.size(200, 60).flexShrink(0)).onHover(hover::add);
        ScrollView view = Ui.scrollHorizontal(child).style(s -> s.size(100, 60));
        view.visual(v -> v.scale(0.5));
        RecordingCanvas canvas = new RecordingCanvas(true);
        try (UiRuntime runtime = new UiRuntime(scope -> view, host(UiTheme.DEFAULT), 100, 60)) {
            // At half scale, y=40 is ten logical pixels above the bottom edge.
            runtime.render(canvas, 30, 40);
            runtime.theme(thick);
            runtime.render(canvas, 30, 40);
            assertSame(view, runtime.hitTest(30, 40));
            assertTrue(runtime.mouseDown(30, 40, 0));
            assertTrue(runtime.mouseDrag(55, 40, 0, 25, 0));
            assertTrue(runtime.mouseUp(55, 40, 0));
            assertEquals(view.maxScrollX(), view.scrollX());
            runtime.render(canvas, 30, 40);
            view.theme(UiTheme.DEFAULT);
            runtime.render(canvas, 30, 40);
            assertEquals(List.of(true, false, true), hover);
        }
    }

    @Test
    void scrollbarPainterReceivesBothAxesWithExactTrackAndThumb() {
        List<Bar> bars = new ArrayList<>();
        UiTheme theme = UiTheme.builder()
            .scrollbarPainter((context, vertical, track, thumb) -> bars.add(new Bar(context, vertical, track, thumb)))
            .build();
        ScrollView view = Ui.scrollBoth(Ui.button("child").style(style -> style.size(300, 200)))
            .style(style -> style.size(100, 80).border(2).borderColor(0xFF000000));

        try (UiRuntime runtime = new UiRuntime(scope -> view, host(theme), 100, 80)) {
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas, 0, 0);

            assertEquals(2, bars.size(), "one callback per visible axis");
            Bar vertical = bars.get(0);
            assertTrue(vertical.vertical());
            assertSame(view, vertical.context().node());
            assertEquals(new UiRect(94, 2, 98, 78), vertical.track());
            assertEquals(new UiRect(94, 2, 98, 31), vertical.thumb());

            Bar horizontal = bars.get(1);
            assertFalse(horizontal.vertical());
            assertEquals(new UiRect(2, 74, 98, 78), horizontal.track());
            assertEquals(new UiRect(2, 74, 33, 78), horizontal.thumb());

            assertTrue(canvas.fills.stream().noneMatch(fill -> fill.argb() == theme.scrollbarTrack()),
                "the custom painter replaces the default track fill");
            assertTrue(canvas.fills.stream().noneMatch(fill -> fill.argb() == theme.scrollbarThumb()),
                "the custom painter replaces the default thumb fill");
            assertTrue(canvas.clips.contains(new UiRect(94, 2, 98, 78)), "vertical bar clips to its track");
            assertTrue(canvas.clips.contains(new UiRect(2, 74, 98, 78)), "horizontal bar clips to its track");
        }
    }

    @Test
    void scrollbarPainterKeepsLocalGeometryAndTransformsItsClip() {
        List<Bar> bars = new ArrayList<>();
        UiTheme theme = UiTheme.builder()
            .scrollbarPainter((context, vertical, track, thumb) -> bars.add(new Bar(context, vertical, track, thumb)))
            .build();
        ScrollView view = Ui.scrollBoth(Ui.button("child").style(style -> style.size(300, 200)))
            .style(style -> style.size(100, 80).border(2).borderColor(0xFF000000));
        view.visual(visual -> visual.scale(0.5));

        try (UiRuntime runtime = new UiRuntime(scope -> view, host(theme), 100, 80)) {
            RecordingCanvas canvas = new RecordingCanvas(true);
            runtime.render(canvas, 0, 0);

            assertEquals(2, bars.size());
            assertEquals(new UiRect(94, 2, 98, 78), bars.get(0).track(), "track stays in untransformed node space");
            assertEquals(new UiRect(94, 2, 98, 31), bars.get(0).thumb());
            assertEquals(new UiRect(2, 74, 98, 78), bars.get(1).track());
            assertEquals(new UiRect(2, 74, 33, 78), bars.get(1).thumb());
            // VisualGeometry.local centers a 0.5 scale on the 100x80 node: offset (25, 20).
            assertTrue(canvas.clips.contains(new UiRect(72, 21, 74, 59)),
                "the painter clip is mapped through the node's visual scale");
        }
    }

    @Test
    void customScrollbarPainterDoesNotChangeDragBehavior() {
        List<Bar> bars = new ArrayList<>();
        UiTheme theme = UiTheme.builder()
            .scrollbarPainter((context, vertical, track, thumb) -> bars.add(new Bar(context, vertical, track, thumb)))
            .build();
        ScrollView view = Ui.scrollBoth(Ui.button("child").style(style -> style.size(300, 200)))
            .style(style -> style.size(100, 80).border(2).borderColor(0xFF000000));

        try (UiRuntime runtime = new UiRuntime(scope -> view, host(theme), 100, 80)) {
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas, 0, 0);

            assertTrue(runtime.mouseDown(96, 10, 0), "vertical track still intercepts the pointer");
            assertTrue(runtime.mouseDrag(96, 55, 0, 0, 45));
            assertTrue(view.scrollY() > 0f);
            assertTrue(runtime.mouseUp(96, 55, 0));

            bars.clear();
            runtime.render(canvas, 0, 0);
            assertEquals(2, bars.size());
            assertTrue(bars.get(0).thumb().top() > 2, "the thumb moves with the scroll offset");
        }
    }

    @Test
    void themeBuilderRoundTripRetainsPainters() {
        CustomPainter panel = context -> { };
        ScrollbarPainter scrollbar = (context, vertical, track, thumb) -> { };
        UiTheme theme = UiTheme.builder().surfacePainter("panel", panel).scrollbarPainter(scrollbar).build();
        UiTheme copy = theme.toBuilder().build();

        assertSame(panel, copy.surfacePainter("panel"));
        assertSame(scrollbar, copy.scrollbarPainter());
        assertNull(UiTheme.DEFAULT.surfacePainter("panel"), "the default theme stays opt-in");
        assertNull(UiTheme.DEFAULT.scrollbarPainter(), "scrollbar painting is opt-in");
    }

    @Test
    void dropdownHighlightedTextColorFollowsKeyboardAndCanBeCleared() {
        int background = 0xFF123456, highlight = 0xFFABCDEF;
        UiTheme base = glyphTheme().controlBackground(background).build();
        assertEquals(background, base.dropdownHighlightedTextColor());
        UiTheme custom = base.toBuilder().dropdownHighlightedTextColor(highlight).build()
            .toBuilder().controlBackground(0xFF345678).build();
        assertEquals(highlight, custom.dropdownHighlightedTextColor());
        Dropdown<String> dropdown = Ui.dropdown("First", "Second");
        try (UiRuntime runtime = new UiRuntime(scope -> dropdown, host(custom), 100, 80)) {
            assertTrue(runtime.focus(dropdown.button()));
            assertTrue(runtime.keyDown(UiKey.ENTER, 0));
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas, -1, -1);
            assertEquals(List.of(new Label("First", highlight), new Label("Second", custom.textColor())),
                canvas.labels.subList(2, 4));

            assertTrue(runtime.keyDown(UiKey.DOWN, 0));
            canvas.labels.clear();
            runtime.render(canvas, -1, -1);
            assertEquals(List.of(new Label("First", custom.textColor()), new Label("Second", highlight)),
                canvas.labels.subList(2, 4));

            UiRect menuBounds = runtime.focused().bounds();
            UiTheme transparent = custom.toBuilder().dropdownHighlightedTextColor(0).build();
            runtime.theme(transparent);
            canvas.labels.clear();
            runtime.render(canvas, -1, -1);
            assertEquals(new Label("Second", 0), canvas.labels.get(3));
            assertSame(menuBounds, runtime.focused().bounds());

            UiTheme cleared = transparent.toBuilder().dropdownHighlightedTextColor(null).build()
                .toBuilder().controlBackground(background).build();
            runtime.theme(cleared);
            canvas.labels.clear();
            runtime.render(canvas, -1, -1);
            assertEquals(new Label("Second", background), canvas.labels.get(3));
            assertSame(menuBounds, runtime.focused().bounds());
        }
    }

    @Test
    void dropdownPaintersReceiveTriggerMenuAndIndependentOptionStates() {
        List<UiNode> triggers = new ArrayList<>();
        List<UiNode> menus = new ArrayList<>();
        List<UiNode> buttons = new ArrayList<>();
        List<OptionState> options = new ArrayList<>();
        UiTheme theme = glyphTheme().surfacePainter("button", context -> buttons.add(context.node())).build();
        Dropdown<String> dropdown = Ui.dropdown("First", "Second");

        try (UiRuntime runtime = new UiRuntime(scope -> dropdown, host(theme), 100, 80)) {
            runtime.render(new RecordingCanvas(), 0, 0);
            assertEquals(List.of(dropdown.button()), buttons);
            assertTrue(runtime.focus(dropdown.button()));
            assertTrue(runtime.keyDown(UiKey.ENTER, 0));
            assertTrue(runtime.keyDown(UiKey.DOWN, 0));

            runtime.theme(theme.toBuilder()
                .partPainter("dropdown", "trigger", context -> triggers.add(context.node()))
                .partPainter("dropdown", "menu", context -> menus.add(context.node()))
                .painter(Dropdown.OptionPainter.class, (context, index, selected, highlighted) ->
                    options.add(new OptionState(index, selected, highlighted)))
                .build().toBuilder().build());
            buttons.clear();
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas, -1, -1);
            assertEquals(List.of(dropdown.button()), triggers);
            assertEquals(List.of(runtime.focused()), menus);
            assertEquals(List.of(new OptionState(0, true, false), new OptionState(1, false, true)), options);
            assertTrue(buttons.isEmpty());
            assertEquals(List.of("First", " ▾", "First", "Second"), canvas.labels.stream().map(Label::text).toList());

            assertTrue(runtime.keyDown(UiKey.ENTER, 0));
            assertEquals("Second", dropdown.selected());
            assertSame(dropdown.button(), runtime.focused());
        }
    }

    @Test
    void scrollingOptionsAndScrollbarStayInsideTheMenuFrame() {
        int color = 0xff123456;
        List<UiRect> tracks = new ArrayList<>();
        UiTheme theme = UiTheme.builder().metrics(m -> m.dropdownMenuInset(1))
            .painter(Dropdown.OptionPainter.class, (ctx, index, selected, highlighted) -> ctx.canvas().fillRect(0, 0, 200, 200, color))
            .scrollbarPainter((ctx, vertical, track, thumb) -> tracks.add(track)).build();
        Dropdown<String> dropdown = Ui.dropdown("A", "B", "C", "D", "E", "F", "G", "H", "I", "J");
        try (UiRuntime runtime = new UiRuntime(scope -> dropdown, host(theme), 100, 80)) {
            assertTrue(runtime.focus(dropdown.button()));
            assertTrue(runtime.keyDown(UiKey.ENTER, 0));
            ((ScrollView) runtime.focused()).scrollBy(0, 5);
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas);
            UiRect box = runtime.focused().bounds();
            UiRect inner = new UiRect(box.left() + 1, box.top() + 1, box.right() - 1, box.bottom() - 1);
            var rows = canvas.fills.stream().filter(f -> f.argb() == color).map(Fill::rect).toList();
            assertFalse(rows.isEmpty());
            assertTrue(rows.stream().allMatch(inner::contains));
            assertEquals(List.of(new UiRect(inner.right() - 4, inner.top(), inner.right(), inner.bottom())), tracks);
        }
    }

    @Test
    void selectionChangesKeepExactlyOneSeparateIndicatorPerButton() {
        Dropdown<String> dropdown = Ui.dropdown("A", "B");
        CycleButton<String> cycle = Ui.cycleButton("A", "B");
        var selection = new AtomicReference<State<Integer>>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            State<Integer> index = scope.state(0);
            selection.set(index);
            return Ui.column(dropdown.selectedIndex(index), cycle.selectedIndex(index));
        }, host(glyphTheme().build()), 140, 140)) {
            assertEquals(List.of("A", " ▾", "A", " ↻"), labels(runtime));
            assertTrue(runtime.focus(dropdown.button()));
            assertTrue(runtime.keyDown(UiKey.ENTER, 0));
            assertTrue(runtime.keyDown(UiKey.DOWN, 0));
            assertTrue(runtime.keyDown(UiKey.ENTER, 0));
            assertEquals(List.of("B", " ▾", "B", " ↻"), labels(runtime));
            UiRect b = cycle.button().bounds();
            assertTrue(runtime.mouseDown(b.left() + 1, b.top() + 1, 0));
            assertTrue(runtime.mouseUp(b.left() + 1, b.top() + 1, 0));
            assertEquals(List.of("A", " ▾", "A", " ↻"), labels(runtime));
            assertTrue(runtime.focus(cycle.button()));
            assertTrue(runtime.keyDown(UiKey.SPACE, 0));
            assertEquals(List.of("B", " ▾", "B", " ↻"), labels(runtime));
            selection.get().set(0);
            assertEquals(List.of("A", " ▾", "A", " ↻"), labels(runtime));
            dropdown.selectedIndex(1);
            cycle.selectedIndex(1);
            assertEquals(List.of("B", " ▾", "B", " ↻"), labels(runtime));
        }
    }

    private static List<String> labels(UiRuntime runtime) {
        RecordingCanvas canvas = new RecordingCanvas();
        runtime.render(canvas);
        return canvas.labels.stream().map(Label::text).toList();
    }

    @Test
    void endIndicatorsUseTheContentHeightAndReserveSpaceBeforeClippingLabels() {
        Dropdown<String> dropdown = Ui.dropdown("5", "A very long dropdown label");
        CycleButton<String> cycle = Ui.cycleButton("5", "A very long cycle label");
        dropdown.button().style(s -> s.size(120, 20).padding(3, 0));
        cycle.button().style(s -> s.size(120, 20).padding(3, 0));
        UiNode root = Ui.column(dropdown, cycle);
        int separator = 0xff123456;
        CustomPainter line = ctx -> {
            UiRect b = ctx.bounds();
            ctx.canvas().fillRect(b.left(), b.top(), b.left() + 1, b.bottom(), separator);
        };
        UiTheme inline = UiTheme.builder().metrics(m -> m.dropdownArrowWidth(19).cycleIndicatorWidth(19))
            .partPainter("dropdown", "arrow", line).partPainter("cycle-button", "indicator", line).build();
        UiTheme end = inline.toBuilder().metrics(m -> m.dropdownArrowLayout(IndicatorLayout.END)
            .cycleIndicatorLayout(IndicatorLayout.END)).build().toBuilder().build();
        UiHost host = () -> text -> new Size(text.length() * 6, 9);
        try (UiRuntime runtime = new UiRuntime(scope -> root, host, 120, 60)) {
            runtime.theme(inline);
            runtime.layout();
            UiRect original = dropdown.button().indicatorBounds();
            assertEquals(9, original.height());
            assertTrue(original.right() < 120);

            runtime.theme(end);
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas);
            assertEquals(List.of(new UiRect(101, 3, 102, 17), new UiRect(101, 23, 102, 37)),
                canvas.fills.stream().filter(f -> f.argb() == separator).map(Fill::rect).toList());
            dropdown.selectedIndex(1);
            cycle.selectedIndex(1);
            canvas = new RecordingCanvas();
            runtime.render(canvas);
            for (IndicatorButton button : List.of(dropdown.button(), cycle.button())) {
                UiRect label = button.children().get(0).bounds();
                assertEquals(101, label.right());
                assertTrue(canvas.clips.contains(label));
                assertEquals(101, button.indicatorBounds().left());
            }

            dropdown.selectedIndex(0);
            dropdown.theme(inline);
            runtime.layout();
            assertEquals(original, dropdown.button().indicatorBounds());
            assertEquals(14, cycle.button().indicatorBounds().height());
        }
    }

    @Test
    void cycleEndLayoutCentersTheLabelAndBuiltInGlyphInTheirOwnSlots() {
        CycleButton<String> cycle = Ui.cycleButton("5", "6");
        cycle.button().style(s -> s.size(120, 20).padding(3, 0));
        UiHost host = () -> text -> new Size(text.length() * 6, 10);
        UiTheme inline = UiTheme.builder().metrics(m -> m.cycleIndicatorWidth(20)).build();
        try (UiRuntime runtime = new UiRuntime(scope -> cycle, host, 120, 20)) {
            runtime.theme(inline);
            runtime.layout();
            runtime.theme(inline.toBuilder().metrics(m -> m.cycleIndicatorLayout(IndicatorLayout.END)).build());
            List<Integer> positions = new ArrayList<>();
            runtime.render(new RecordingCanvas() {
                @Override public void drawText(String text, int x, int y, int argb, boolean shadow) {
                    positions.add(x);
                    positions.add(y);
                }
            });
            assertEquals(List.of(47, 5, 104, 5), positions);
        }
    }

    @Test
    void narrowDropdownKeepsTheIndicatorClickableAndRemeasuresAfterFontChanges() {
        int[] advance = {6};
        UiHost host = () -> text -> new Size(text.length() * advance[0], 10);
        Dropdown<String> dropdown = Ui.dropdown("Long label", "B").style(s -> s.width(48));
        dropdown.button().style(s -> s.padding(4, 8));
        List<UiRect> slots = new ArrayList<>();
        dropdown.theme(UiTheme.builder().partPainter("dropdown", "arrow", ctx -> slots.add(ctx.bounds())).build());
        try (UiRuntime runtime = new UiRuntime(scope -> dropdown, host, 100, 100)) {
            runtime.render(new RecordingCanvas());
            assertEquals(new UiRect(28, 4, 40, 14), slots.get(0));
            advance[0] = 8;
            runtime.invalidateTextMetrics();
            runtime.render(new RecordingCanvas());
            assertEquals(new UiRect(24, 4, 40, 14), slots.get(1));
            assertEquals(24, dropdown.button().children().get(0).bounds().right());
            assertTrue(runtime.mouseDown(32, 8, 0));
            assertTrue(runtime.mouseUp(32, 8, 0));
            assertTrue(dropdown.isOpen());
        }
    }

    @Test
    void localIndicatorWidthsAndPaintersFollowButtonStateAndClipOverdraw() {
        List<PaintContext> parts = new ArrayList<>();
        int color = 0xFF123456;
        CustomPainter painter = CustomPainter.clipped(ctx -> {
            parts.add(ctx);
            ctx.canvas().fillRect(-100, -100, 300, 300, color);
        });
        UiTheme local = UiTheme.builder().metrics(m -> m.dropdownArrowWidth(13).cycleIndicatorWidth(9))
            .partPainter("dropdown", "arrow", painter)
            .partPainter("cycle-button", "indicator", painter).build().toBuilder().build();
        Dropdown<String> dropdown = Ui.dropdown("A", "B");
        CycleButton<String> cycle = Ui.cycleButton("C", "D").disabled(true);
        UiNode group = Ui.column(dropdown, cycle).theme(local);
        try (UiRuntime runtime = new UiRuntime(scope -> group, host(glyphTheme().build()), 140, 100)) {
            runtime.layout();
            UiRect b = dropdown.button().bounds();
            assertTrue(runtime.mouseDown(b.left() + 1, b.top() + 1, 0));
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas, b.left() + 1, b.top() + 1);
            assertEquals(List.of("A", "C"), canvas.labels.stream().map(Label::text).toList());
            assertEquals(List.of(dropdown.button(), cycle.button()), parts.stream().map(PaintContext::node).toList());
            assertSame(dropdown, parts.get(0).part().owner());
            assertSame(cycle, parts.get(1).part().owner());
            assertTrue(parts.get(0).hovered());
            assertTrue(parts.get(0).pressed());
            assertTrue(parts.get(0).focused());
            assertTrue(parts.get(1).disabled());
            assertEquals(13, parts.get(0).bounds().width());
            assertEquals(9, parts.get(1).bounds().width());
            assertEquals(parts.get(0).bounds(), dropdown.button().indicatorBounds());
            assertEquals(parts.get(1).bounds(), cycle.button().indicatorBounds());
            assertEquals(parts.stream().map(PaintContext::bounds).toList(),
                canvas.fills.stream().filter(f -> f.argb() == color).map(Fill::rect).toList());
            parts.clear();
            group.theme(local.toBuilder().metrics(m -> m.dropdownArrowWidth(0).cycleIndicatorWidth(0)).build());
            assertEquals(List.of("A", "C"), labels(runtime));
            assertTrue(parts.isEmpty());
            assertEquals(UiRect.EMPTY, dropdown.button().indicatorBounds());
            assertEquals(UiRect.EMPTY, cycle.button().indicatorBounds());
            group.theme(null);
            assertEquals(List.of("A", " ▾", "C", " ↻"), labels(runtime));
        }
    }

    @Test
    void openDropdownReadsHighlightColorsFromTheCurrentTheme() {
        Dropdown<String> dropdown = Ui.dropdown("First", "Second");
        try (UiRuntime runtime = new UiRuntime(scope -> dropdown, host(UiTheme.DEFAULT), 100, 80)) {
            assertTrue(runtime.focus(dropdown.button()));
            assertTrue(runtime.keyDown(UiKey.ENTER, 0));
            int background = 0xFF112233;
            int foreground = 0xFF445566;
            runtime.theme(UiTheme.builder().controlFocusedBorder(background).controlBackground(foreground).build());

            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas, -1, -1);
            assertTrue(canvas.fills.stream().anyMatch(fill -> fill.argb() == background));
            assertTrue(canvas.labels.contains(new Label("First", foreground)));
            assertTrue(canvas.labels.contains(new Label("Second", UiTheme.DEFAULT.textColor())));
        }
    }

    @Test
    void tabPainterReceivesClippedHeadersAndPerTabInteractionState() {
        List<PaintContext> headers = new ArrayList<>();
        List<Integer> selected = new ArrayList<>();
        UiTheme theme = tabTheme().painter(Tabs.TabPainter.class, (context, index, active) -> {
            headers.add(context);
            if (active) selected.add(index);
        }).build().toBuilder().build();
        Tabs tabs = Ui.tabs(new Tabs.Tab("One", Ui.text("Page one")), new Tabs.Tab("Two", Ui.text("Page two")));
        UiNode root = Ui.column(tabs.style(s -> s.minWidth(100))).style(style -> style.size(42, 80)).clip();
        try (UiRuntime runtime = new UiRuntime(scope -> root, host(theme), 100, 80)) {
            assertTrue(runtime.mouseDown(32, 5, 0));
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas, 32, 5);
            assertEquals(List.of(0), selected);
            assertEquals(2, headers.size());
            assertSame(tabs, headers.get(0).node());
            assertTrue(headers.get(0).focused());
            assertTrue(headers.get(1).hovered());
            assertTrue(headers.get(1).pressed());
            assertFalse(headers.get(1).focused());
            assertEquals(42, headers.get(1).visibleBounds().right());
            assertTrue(headers.get(1).bounds().right() > 42);
            assertEquals(List.of("One", "Two", "Page one"), canvas.labels.stream().map(Label::text).toList());
            assertTrue(runtime.mouseUp(32, 5, 0));
            assertEquals(1, tabs.selectedIndex());
        }
    }

    @Test
    void overflowingTabPainterCannotDrawOverScrollArrows() {
        int surface = 0xFF123456;
        UiTheme theme = tabTheme().painter(Tabs.TabPainter.class, (context, index, active) ->
            context.canvas().fillRect(-100, -100, 200, 200, surface)).build();
        Tabs tabs = Ui.tabs(new Tabs.Tab("One", Ui.text("A")), new Tabs.Tab("Two", Ui.text("B")),
            new Tabs.Tab("Three", Ui.text("C")));
        try (UiRuntime runtime = new UiRuntime(scope -> tabs, host(theme), 76, 80)) {
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas);
            int inset = tabs.children().get(0).children().get(0).bounds().left();
            List<UiRect> surfaces = canvas.fills.stream().filter(f -> f.argb == surface).map(Fill::rect).toList();
            assertEquals(2, surfaces.size());
            assertEquals(inset, surfaces.get(0).left());
            assertEquals(76 - inset, surfaces.get(1).right());
            assertTrue(canvas.fills.stream().anyMatch(f -> f.rect.right() <= inset && f.argb == theme.disabledTextColor()));
            assertTrue(canvas.fills.stream().anyMatch(f -> f.rect.left() >= 76 - inset && f.argb == theme.textColor()));
        }
    }

    @Test
    void tabArrowPainterReceivesClippedButtonsAndInteractionStateOnlyOnOverflow() {
        List<PaintContext> arrows = new ArrayList<>();
        int color = 0xFF123456;
        UiTheme theme = tabTheme().metrics(m -> m.tabArrowWidth(40)).painter(Tabs.ArrowPainter.class, (ctx, left) -> {
            assertEquals(left, ctx.bounds().left() == 0);
            arrows.add(ctx);
            ctx.canvas().fillRect(-100, -100, 200, 200, color);
        }).build();
        assertEquals(16, UiTheme.DEFAULT.metrics().tabArrowWidth());
        assertThrows(IllegalArgumentException.class, () -> UiTheme.builder().metrics(m -> m.tabArrowWidth(0)).build());
        assertNull(theme.toBuilder().painter(Tabs.ArrowPainter.class, null).build().painter(Tabs.ArrowPainter.class));
        Tabs tabs = Ui.tabs(new Tabs.Tab("One", Ui.text("A")), new Tabs.Tab("Two", Ui.text("B")),
            new Tabs.Tab("Three", Ui.text("C")));
        try (UiRuntime runtime = new UiRuntime(scope -> tabs, host(theme.toBuilder().build()), 76, 80)) {
            assertTrue(runtime.mouseDown(60, 5, 0));
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas, 60, 5);
            assertEquals(2, arrows.size());
            assertEquals(19, arrows.get(0).bounds().width());
            assertTrue(arrows.get(0).disabled());
            PaintContext right = arrows.get(1);
            assertEquals(57, right.bounds().left());
            assertFalse(right.disabled());
            assertTrue(right.hovered());
            assertTrue(right.pressed());
            assertEquals(arrows.stream().map(PaintContext::bounds).toList(),
                canvas.fills.stream().filter(f -> f.argb == color).map(Fill::rect).toList());
            assertTrue(runtime.mouseUp(60, 5, 0));
            tabs.disabled(true);
            arrows.clear();
            runtime.render(canvas, 60, 5);
            assertEquals(2, arrows.size());
            assertTrue(arrows.stream().allMatch(PaintContext::disabled));
            arrows.clear();
            tabs.disabled(false);
            runtime.resize(200, 80);
            runtime.render(canvas);
            assertTrue(arrows.isEmpty());
        }
    }

    @Test
    void tabArrowHitTargetsFollowRuntimeAndSubtreeThemesBeforeRepaint() {
        Tabs tabs = Ui.tabs(new Tabs.Tab("One", Ui.text("A")), new Tabs.Tab("Two", Ui.text("B")),
            new Tabs.Tab("Three", Ui.text("C")));
        UiNode root = Ui.column(tabs).style(s -> s.fillWidth());
        UiTheme narrow = tabTheme().metrics(m -> m.tabArrowWidth(6)).build();
        try (UiRuntime runtime = new UiRuntime(scope -> root, host(narrow), 76, 80)) {
            runtime.render(new RecordingCanvas());
            runtime.theme(tabTheme().build());
            assertTrue(runtime.mouseDown(68, 5, 0));
            assertTrue(runtime.mouseUp(68, 5, 0));
            assertEquals(0, tabs.selectedIndex());
            root.theme(narrow);
            assertTrue(runtime.mouseDown(68, 5, 0));
            assertTrue(runtime.mouseUp(68, 5, 0));
            assertEquals(2, tabs.selectedIndex());
        }
    }

    @Test
    void progressPainterCanDistinguishAnExplicitAccentAndTransparentFillFromTheDefault() {
        int accent = 0xFF336699;
        int track = 0xFF112233;
        ProgressBar bar = Ui.progressBar().value(1);
        List<Integer> overrides = new ArrayList<>();
        UiTheme theme = UiTheme.builder().accentColor(accent).controlBackground(track)
            .partPainter("progress", "fill", ctx -> overrides.add(((ProgressBar) ctx.node()).fillColor()))
            .build().toBuilder().build();
        try (UiRuntime runtime = new UiRuntime(scope -> bar, host(theme), 100, 20)) {
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas);
            assertNull(overrides.get(0));
            bar.fillColor(accent);
            runtime.render(canvas);
            assertEquals(accent, overrides.get(1));
            bar.fillColor(0);
            runtime.render(canvas);
            assertEquals(0, overrides.get(2));
            Fill background = new Fill(bar.bounds(), track);
            assertEquals(List.of(background, background, background), canvas.fills,
                "replacing the fill leaves the track intact on every frame");

            canvas.fills.clear();
            runtime.theme(theme.toBuilder().partPainter("progress", "fill", null).build());
            runtime.render(canvas);
            assertEquals(List.of(new Fill(bar.bounds(), track)), canvas.fills);

            canvas.fills.clear();
            bar.fillColor(null);
            runtime.render(canvas);
            assertEquals(List.of(new Fill(bar.bounds(), track), new Fill(bar.bounds(), accent)), canvas.fills);
        }
    }

    @Test
    void progressBarLocalPainterOverridesThemeAndNullRestoresIt() {
        ProgressBar bar = Ui.progressBar(0, 100).value(40);
        List<Double> paintedProgress = new ArrayList<>();
        UiTheme theme = UiTheme.builder().partPainter("progress", "fill", context ->
            paintedProgress.add(((ProgressBar) context.node()).progress())).build().toBuilder().build();

        try (UiRuntime runtime = new UiRuntime(scope -> bar, host(theme), 100, 40)) {
            runtime.render(new RecordingCanvas());
            bar.painter(context -> paintedProgress.add(-1.0)).value(60);
            runtime.render(new RecordingCanvas());
            bar.painter(null);
            runtime.render(new RecordingCanvas());
            assertEquals(List.of(0.4, -1.0, 0.6), paintedProgress);
        }
    }

    @Test
    void clearedColorsFollowSubsequentThemeTextChanges() {
        UiTheme original = UiTheme.builder().textColor(0xFF112233).disabledTextColor(0)
            .focusOutlineColor(0xFF445566).placeholderColor(0xFF778899).build();
        UiTheme cleared = original.toBuilder().disabledTextColor(null).focusOutlineColor(null).placeholderColor(null).build();
        UiTheme updated = cleared.toBuilder().textColor(0xFFABCDEF).build();
        for (UiTheme theme : List.of(cleared, updated)) {
            assertEquals(theme.textColor(), theme.disabledTextColor());
            assertEquals(theme.textColor(), theme.focusOutlineColor());
            assertEquals(theme.textColor(), theme.placeholderColor());
        }
        assertEquals(0, original.disabledTextColor());
        assertEquals(0xFF445566, original.focusOutlineColor());
        assertEquals(0xFF778899, original.placeholderColor());
    }

    @Test
    void inputColorFollowsTextUntilOverriddenAndRespectsLocalAndInheritedStyles() {
        int body = 0xFF222222, input = 0xFFEEEEEE, explicit = 0xFF998877;
        UiTheme base = UiTheme.DEFAULT.toBuilder().textColor(body).build();
        assertEquals(body, base.inputTextColor());
        UiTheme local = base.toBuilder().inputTextColor(input).build().toBuilder().build();
        assertEquals(input, local.inputTextColor());
        assertEquals(body, local.toBuilder().inputTextColor(null).build().inputTextColor());
        NumberField number = Ui.numberField(0, 100).value(42);
        UiNode group = Ui.column(Ui.text("Title"), number,
            Ui.textField().text("styled").style(s -> s.textColor(explicit)),
            Ui.column(Ui.textArea().text("inherited")).style(s -> s.textColor(explicit))).theme(local);
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.column(group, Ui.textField().text("outside")),
                host(base), 220, 240)) {
            assertTrue(runtime.focus(number.children().get(0)));
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas);
            assertEquals(List.of(new Label("Title", body), new Label("42", input), new Label("−", body),
                new Label("+", body), new Label("styled", explicit), new Label("inherited", explicit),
                new Label("outside", body)), canvas.labels);
            assertTrue(canvas.fills.stream().anyMatch(f -> f.argb() == input && f.rect().width() == 1));
        }
    }

    @Test
    void inputColorLeavesDisabledTextAndPlaceholdersAlone() {
        UiTheme theme = UiTheme.builder().inputTextColor(0xFFCCDDEE).build();
        UiNode root = Ui.column(Ui.textField().text("single").disabled(true),
            Ui.textArea().text("multi").disabled(true), Ui.textArea().placeholder("empty"));
        try (UiRuntime runtime = new UiRuntime(scope -> root, host(theme), 200, 220)) {
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas);
            assertEquals(List.of(new Label("single", theme.disabledTextColor()),
                new Label("multi", theme.disabledTextColor()), new Label("empty", theme.placeholderColor())), canvas.labels);
        }
    }

    @Test
    void disabledEditorsRespectComputedTextAndPlaceholderColors() {
        int text = 0xffabcdef, placeholder = 0xff123456;
        UiNode root = Ui.column(Ui.textField().text("single").disabled(true).style(s -> s.textColor(text)),
            Ui.textArea().placeholder("empty").disabled(true).style(s -> s.placeholderColor(placeholder)));
        try (UiRuntime runtime = new UiRuntime(scope -> root, host(UiTheme.DEFAULT), 200, 220)) {
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas);
            assertEquals(List.of(new Label("single", text), new Label("empty", placeholder)), canvas.labels);
        }
    }

    @Test
    void gcssPlaceholderColorDoesNotLeakIntoInputText() {
        TextField field = Ui.textField().placeholder("hint");
        UiNode root = Ui.column(field, Ui.textArea().placeholder("multi")).styleSheet(GcssStyleSheet.parse("""
            column { --hint: #123456; }
            input { color: #333333; }
            input::placeholder, textarea::placeholder { color: var(--hint); }
            input:focus::placeholder { color: #abcdef; }
            """));
        try (UiRuntime runtime = new UiRuntime(scope -> root, host(UiTheme.DEFAULT), 200, 220)) {
            assertTrue(runtime.focus(field));
            RecordingCanvas hints = new RecordingCanvas();
            runtime.render(hints);
            assertEquals(List.of(new Label("hint", 0xffabcdef), new Label("multi", 0xff123456)), hints.labels);
            field.text("typed");
            RecordingCanvas typed = new RecordingCanvas();
            runtime.render(typed);
            assertEquals(List.of(new Label("typed", 0xff333333), new Label("multi", 0xff123456)), typed.labels);
        }
    }

    @Test
    void textFieldSurfaceKeepsPlaceholderTextSelectionAndCaret() {
        TextField field = Ui.textField().placeholder("Hint");
        int background = 0xFF123456;
        UiTheme theme = UiTheme.builder().inputTextColor(0xFFEEDDCC).accentColor(0xff234567)
            .surfacePainter("input", ctx -> {
                UiRect b = ctx.bounds();
                ctx.canvas().fillRect(b.left(), b.top(), b.right(), b.bottom(), background);
            }).build().toBuilder().build();
        UiHost host = () -> text -> new Size(text.length() * 8, 10);
        try (UiRuntime runtime = new UiRuntime(scope -> field, host, 150, 20)) {
            runtime.theme(theme);
            RecordingCanvas empty = new RecordingCanvas();
            runtime.render(empty);
            assertEquals(List.of(new Label("Hint", theme.placeholderColor())), empty.labels);
            assertEquals(List.of(new Fill(field.bounds(), background)), empty.fills);

            field.text("abc");
            assertTrue(runtime.focus(field));
            assertTrue(runtime.keyDown(UiKey.A, KeyModifiers.CONTROL));
            RecordingCanvas selected = new RecordingCanvas();
            runtime.render(selected);
            assertEquals(List.of(new Label("abc", theme.inputTextColor())), selected.labels);
            assertEquals(List.of(background, theme.accentColor(), theme.inputTextColor()),
                selected.fills.stream().map(Fill::argb).toList());
            assertEquals(24, selected.fills.get(1).rect().width());
            assertEquals(1, selected.fills.get(2).rect().width());
        }
    }

    @Test
    void fullFieldPaintersTakePrecedenceOverSurfaceAndEditorContent() {
        TextField field = Ui.textField().text("abc");
        List<String> calls = new ArrayList<>();
        UiTheme theme = UiTheme.builder().surfacePainter("input", ctx -> calls.add("surface"))
            .textFieldPainter(ctx -> calls.add("theme")).build();
        try (UiRuntime runtime = new UiRuntime(scope -> field, host(theme), 150, 20)) {
            RecordingCanvas canvas = new RecordingCanvas();
            field.painter(ctx -> calls.add("field"));
            runtime.render(canvas);
            field.painter(null);
            runtime.render(canvas);
            assertEquals(List.of("field", "theme"), calls);
            assertTrue(canvas.labels.isEmpty());
            assertTrue(canvas.fills.isEmpty());
        }
    }

    @Test
    void textAreaSurfacePainterReplacesOnlyTheSurface() {
        TextArea editor = Ui.textArea().text("First\nSecond");
        List<UiNode> surfaces = new ArrayList<>();
        UiTheme theme = UiTheme.builder().inputTextColor(0xFFCCEEFF)
            .surfacePainter("textarea", context -> surfaces.add(context.node())).build().toBuilder().build();

        try (UiRuntime runtime = new UiRuntime(scope -> editor, host(theme), 150, 100)) {
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas);
            assertEquals(List.of(editor), surfaces);
            assertEquals(List.of(new Label("First", theme.inputTextColor()), new Label("Second", theme.inputTextColor())), canvas.labels);
            assertTrue(canvas.fills.isEmpty());

            assertTrue(runtime.focus(editor));
            runtime.render(canvas);
            assertEquals(List.of(theme.inputTextColor()), canvas.fills.stream().map(Fill::argb).toList());

            canvas.fills.clear();
            assertTrue(runtime.focus(editor, true));
            runtime.render(canvas);
            int ring = theme.focusOutlineColor();
            assertEquals(List.of(ring, ring, ring, ring, theme.inputTextColor()),
                canvas.fills.stream().map(Fill::argb).toList());

            editor.painter(context -> { });
            surfaces.clear();
            canvas.labels.clear();
            runtime.render(canvas);
            assertTrue(surfaces.isEmpty());
            assertTrue(canvas.labels.isEmpty());
        }
    }

    @Test
    void fullAreaPaintersTakePrecedenceOverSurfaceAndEditorContent() {
        TextArea editor = Ui.textArea().text("First\nSecond");
        List<String> calls = new ArrayList<>();
        UiTheme theme = UiTheme.builder().surfacePainter("textarea", ctx -> calls.add("surface"))
            .textAreaPainter(ctx -> calls.add("theme")).build();
        try (UiRuntime runtime = new UiRuntime(scope -> editor, host(theme), 150, 100)) {
            RecordingCanvas canvas = new RecordingCanvas();
            editor.painter(ctx -> calls.add("area"));
            runtime.render(canvas);
            editor.painter(null);
            runtime.render(canvas);
            assertEquals(List.of("area", "theme"), calls);
            assertTrue(canvas.labels.isEmpty());
            assertTrue(canvas.fills.isEmpty());
        }
    }

    @Test
    void nearestThemeSuppliesDefaultsAndExplicitStylesStillInherit() {
        int global = 0xFFFFFFFF, local = 0xFF113355, nested = 0xFF335577, explicit = 0xFF557799;
        UiTheme base = UiTheme.builder().textColor(global).textShadow(false).build();
        UiTheme sectionTheme = base.toBuilder().textColor(local).textShadow(true).build();
        UiTheme nestedTheme = base.toBuilder().textColor(nested).build();
        UiNode leaf = Ui.text("Nested").theme(nestedTheme);
        UiNode styled = Ui.column(Ui.text("Styled").theme(nestedTheme)).style(s -> s.textColor(explicit).textShadow(true));
        UiNode section = Ui.column(Ui.text("Local"), leaf, styled).theme(sectionTheme);
        UiNode root = Ui.column(section, Ui.text("Global"));

        try (UiRuntime runtime = new UiRuntime(scope -> root, host(base), 100, 80)) {
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas);
            assertEquals(List.of(new Label("Local", local), new Label("Nested", nested),
                new Label("Styled", explicit), new Label("Global", global)), canvas.labels);
            assertEquals(List.of(true, false, true, false), canvas.shadows);

            leaf.theme(null);
            runtime.theme(base.toBuilder().textColor(nested).build());
            canvas.labels.clear();
            canvas.shadows.clear();
            runtime.render(canvas);
            assertEquals(List.of(new Label("Local", local), new Label("Nested", local),
                new Label("Styled", explicit), new Label("Global", nested)), canvas.labels);
            assertEquals(List.of(true, true, true, false), canvas.shadows);
        }
    }

    @Test
    void themedButtonVisualsAndOpenDropdownFollowTheirSubtree() {
        int localBackground = 0xFF113355, newBackground = 0xFF335577;
        List<UiTheme> menuThemes = new ArrayList<>();
        UiTheme local = UiTheme.DEFAULT.toBuilder()
            .buttonBackground(localBackground).partPainter("dropdown", "menu", ctx -> menuThemes.add(ctx.theme())).build();
        UiTheme replacement = local.toBuilder().buttonBackground(newBackground).build();
        Button button = Ui.button("Visual");
        button.visual(v -> v.opacity(1));
        Dropdown<String> dropdown = Ui.dropdown("First", "Second");
        UiNode section = Ui.column(button, dropdown).theme(local);

        try (UiRuntime runtime = new UiRuntime(scope -> section, host(UiTheme.DEFAULT), 100, 120)) {
            RecordingCanvas canvas = new RecordingCanvas(true);
            runtime.render(canvas);
            assertTrue(canvas.fills.contains(new Fill(button.bounds(), localBackground)));

            UiRect trigger = dropdown.button().bounds();
            assertTrue(runtime.mouseDown(trigger.left() + 1, trigger.top() + 1, 0));
            assertTrue(runtime.mouseUp(trigger.left() + 1, trigger.top() + 1, 0));
            runtime.render(canvas);
            section.theme(replacement);
            canvas.fills.clear();
            runtime.render(canvas);
            assertTrue(canvas.fills.contains(new Fill(button.bounds(), newBackground)));
            assertEquals(List.of(local, replacement), menuThemes);
        }
    }

    @Test
    void subtreeThemeSuppliesDisabledTextColorUnlessStyled() {
        int local = 0xFF113355, explicit = 0xFF335577;
        UiTheme theme = UiTheme.DEFAULT.toBuilder().disabledTextColor(local).build();
        UiNode section = Ui.column(
            Ui.button("Local").disabled(true),
            Ui.button("Styled").disabled(true).style(s -> s.textColor(explicit))
        ).theme(theme);

        try (UiRuntime runtime = new UiRuntime(scope -> section, host(UiTheme.DEFAULT), 100, 80)) {
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas);
            assertEquals(List.of(new Label("Local", local), new Label("Styled", explicit)), canvas.labels);
        }
    }

    @Test
    void tooltipsAndAnchoredLayersUseTheSourceTheme() {
        List<UiTheme> painted = new ArrayList<>();
        CustomPainter capture = ctx -> painted.add(ctx.theme());
        UiTheme local = UiTheme.builder().build();
        UiTheme override = UiTheme.builder().build();
        UiNode anchor = Ui.button("Anchor").theme(local)
            .tooltip(() -> Ui.custom(capture).style(s -> s.size(20, 10))).tooltipDelay(0);

        try (UiRuntime runtime = new UiRuntime(scope -> Ui.column(anchor), host(UiTheme.DEFAULT), 120, 100)) {
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas, anchor.bounds().left() + 1, anchor.bounds().top() + 1);
            assertEquals(List.of(local), painted);

            var first = runtime.showOverlay(Ui.custom(capture).style(s -> s.size(20, 10)), 0, 0).anchorTo(anchor);
            var second = runtime.showOverlay(Ui.custom(capture).style(s -> s.size(20, 10)), 0, 0).anchorTo(first.root());
            runtime.showOverlay(Ui.custom(capture).style(s -> s.size(20, 10)).theme(override), 0, 0).anchorTo(second.root());
            runtime.showOverlay(Ui.custom(capture).style(s -> s.size(20, 10)), 0, 0);
            painted.clear();
            runtime.render(canvas);
            assertEquals(List.of(local, local, override, UiTheme.DEFAULT), painted);

            first.moveTo(0, 30);
            painted.clear();
            runtime.render(canvas);
            assertEquals(List.of(UiTheme.DEFAULT, UiTheme.DEFAULT, override, UiTheme.DEFAULT), painted);
        }
    }

    private static UiHost host(UiTheme theme) {
        return new UiHost() {
            @Override public TextMeasurer textMeasurer() { return text -> new Size(8, 10); }
            @Override public UiTheme theme() { return theme; }
        };
    }

    /** Test-only capture of one scrollbar callback. */
    private record Bar(PaintContext context, boolean vertical, UiRect track, UiRect thumb) { }

    private record Fill(UiRect rect, int argb) { }
    private record Label(String text, int argb) { }
    private record OptionState(int index, boolean selected, boolean highlighted) { }

    /** Records clipped fills and every clip rectangle the runtime pushes. */
    private static class RecordingCanvas implements PaintCanvas {
        private final List<Fill> fills = new ArrayList<>();
        private final List<Label> labels = new ArrayList<>();
        private final List<Boolean> shadows = new ArrayList<>();
        private final List<UiRect> clips = new ArrayList<>();
        private final List<UiRect> clipStack = new ArrayList<>();
        private final boolean transforms;
        private UiRect clip;

        RecordingCanvas() { this(false); }

        RecordingCanvas(boolean transforms) { this.transforms = transforms; }

        @Override public void fillRect(int left, int top, int right, int bottom, int argb) {
            UiRect rect = new UiRect(left, top, right, bottom);
            if (clip != null) rect = rect.intersect(clip);
            if (!rect.isEmpty()) fills.add(new Fill(rect, argb));
        }

        @Override public void drawText(String text, int x, int y, int argb, boolean shadow) {
            labels.add(new Label(text, argb));
            shadows.add(shadow);
        }

        @Override public void pushClip(int left, int top, int right, int bottom) {
            UiRect next = new UiRect(left, top, right, bottom);
            clips.add(next);
            clipStack.add(clip);
            clip = clip == null ? next : clip.intersect(next);
        }

        @Override public void popClip() {
            clip = clipStack.remove(clipStack.size() - 1);
        }

        @Override public boolean supportsTransforms() { return transforms; }

        @Override public void pushTransform(double translateX, double translateY, double scale, double opacity) { }

        @Override public void popTransform() { }
    }
}
