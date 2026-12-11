package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Covers theme painter dispatch and fallback drawing. */
class ThemePaintersTest {
    @Test
    void panelPainterAppliesOnlyToOptedInNodesAndClipsToVisibleBounds() {
        List<UiNode> painted = new ArrayList<>();
        UiTheme theme = UiTheme.builder()
            .panelPainter(context -> {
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
        UiTheme theme = UiTheme.builder().panelPainter(context -> painted.add(context.node())).build();
        Button button = Ui.button("ok").style(style -> style.size(40, 20));
        button.panelBackground(true);

        try (UiRuntime runtime = new UiRuntime(scope -> button, host(theme), 40, 20)) {
            runtime.render(new RecordingCanvas(), 0, 0);
            assertTrue(painted.isEmpty(), "controls overriding paintSelf keep their own painting");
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
        UiTheme theme = UiTheme.builder().panelPainter(panel).scrollbarPainter(scrollbar).build();
        UiTheme copy = theme.toBuilder().build();

        assertSame(panel, copy.panelPainter());
        assertSame(scrollbar, copy.scrollbarPainter());
        assertNull(UiTheme.DEFAULT.panelPainter(), "the default theme stays opt-in");
        assertNull(UiTheme.DEFAULT.scrollbarPainter(), "the default theme keeps the color scrollbars");
    }

    @Test
    void dropdownPaintersReceiveTriggerMenuAndIndependentOptionStates() {
        List<UiNode> triggers = new ArrayList<>();
        List<UiNode> menus = new ArrayList<>();
        List<UiNode> buttons = new ArrayList<>();
        List<OptionState> options = new ArrayList<>();
        UiTheme theme = UiTheme.builder().buttonPainter(context -> buttons.add(context.node())).build();
        Dropdown<String> dropdown = Ui.dropdown("First", "Second");

        try (UiRuntime runtime = new UiRuntime(scope -> dropdown, host(theme), 100, 80)) {
            runtime.render(new RecordingCanvas(), 0, 0);
            assertEquals(List.of(dropdown.button()), buttons);
            assertTrue(runtime.focus(dropdown.button()));
            assertTrue(runtime.keyDown(UiKey.ENTER, false));
            assertTrue(runtime.keyDown(UiKey.DOWN, false));

            runtime.theme(theme.toBuilder()
                .dropdownButtonPainter(context -> triggers.add(context.node()))
                .dropdownMenuPainter(context -> menus.add(context.node()))
                .dropdownOptionPainter((context, index, selected, highlighted) ->
                    options.add(new OptionState(index, selected, highlighted)))
                .build().toBuilder().build());
            buttons.clear();
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas, -1, -1);
            assertEquals(List.of(dropdown.button()), triggers);
            assertEquals(List.of(runtime.focused()), menus);
            assertEquals(List.of(new OptionState(0, true, false), new OptionState(1, false, true)), options);
            assertTrue(buttons.isEmpty());
            assertEquals(List.of("First ▾", "First", "Second"), canvas.labels.stream().map(Label::text).toList());

            assertTrue(runtime.keyDown(UiKey.ENTER, false));
            assertEquals("Second", dropdown.selected());
            assertSame(dropdown.button(), runtime.focused());
        }
    }

    @Test
    void openDropdownReadsHighlightColorsFromTheCurrentTheme() {
        Dropdown<String> dropdown = Ui.dropdown("First", "Second");
        try (UiRuntime runtime = new UiRuntime(scope -> dropdown, host(UiTheme.DEFAULT), 100, 80)) {
            assertTrue(runtime.focus(dropdown.button()));
            assertTrue(runtime.keyDown(UiKey.ENTER, false));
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
        UiTheme theme = UiTheme.builder().tabPainter((context, index, active) -> {
            headers.add(context);
            if (active) selected.add(index);
        }).build().toBuilder().build();
        Tabs tabs = Ui.tabs(new Tabs.Tab("One", Ui.text("Page one")), new Tabs.Tab("Two", Ui.text("Page two")));
        UiNode root = Ui.column(tabs).style(style -> style.size(42, 80)).clip();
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
    void progressBarLocalPainterOverridesThemeAndNullRestoresIt() {
        ProgressBar bar = Ui.progressBar(0, 100).value(40);
        List<Double> paintedProgress = new ArrayList<>();
        UiTheme theme = UiTheme.builder().progressBarPainter(context ->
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
    void textAreaThemePainterReplacesOnlyTheSurface() {
        TextArea editor = Ui.textArea().text("First\nSecond");
        List<UiNode> surfaces = new ArrayList<>();
        UiTheme theme = UiTheme.builder().textAreaPainter(context -> surfaces.add(context.node()))
            .build().toBuilder().build();

        try (UiRuntime runtime = new UiRuntime(scope -> editor, host(theme), 150, 100)) {
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas);
            assertEquals(List.of(editor), surfaces);
            assertEquals(List.of("First", "Second"), canvas.labels.stream().map(Label::text).toList());
            assertTrue(canvas.fills.isEmpty());

            editor.painter(context -> { });
            canvas.labels.clear();
            runtime.render(canvas);
            assertEquals(List.of(editor), surfaces);
            assertTrue(canvas.labels.isEmpty());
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
    private static final class RecordingCanvas implements PaintCanvas {
        private final List<Fill> fills = new ArrayList<>();
        private final List<Label> labels = new ArrayList<>();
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

        @Override public void drawText(String text, int x, int y, int argb) { labels.add(new Label(text, argb)); }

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
