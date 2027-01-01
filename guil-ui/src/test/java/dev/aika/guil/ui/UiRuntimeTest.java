package dev.aika.guil.ui;

import dev.aika.guil.Align;
import dev.aika.guil.Direction;
import dev.aika.guil.Display;
import dev.aika.guil.Justify;
 import dev.aika.guil.Node;
import dev.aika.guil.Overflow;
import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class UiRuntimeTest {
    @Test
    void centeredPanelsKeepButtonLabelsStillAcrossWindowSizes() {
        for (int size = 200; size < 204; size++) {
            var button = Ui.button("Back").style(s -> s.size(61, 20));
            var caption = Ui.text("Back");
            var panel = Ui.row(caption, button).style(s -> s.alignItems(Align.CENTER).padding(12));
            var overlayButton = Ui.button("Back").style(s -> s.size(61, 20));
            try (var runtime = new UiRuntime(scope -> Ui.column(panel).style(s -> s.fill().center()),
                    () -> text -> new Size(24, 9), size, size)) {
                runtime.showModal(Ui.column(overlayButton).style(s -> s.fill().center()), 0, 0);
                runtime.layout();
                for (var control : List.of(button, overlayButton)) {
                    var label = control.children().get(0).bounds();
                    assertEquals(6, label.top() - control.bounds().top(), "size " + size);
                    assertEquals(19, label.left() - control.bounds().left(), "size " + size);
                }
                assertEquals(button.children().get(0).bounds().top(), caption.bounds().top());
            }
        }
    }

    @Test
    void zIndexReordersPaintHoverCursorAndPressWithoutChangingTabOrder() {
        List<Integer> clicks = new ArrayList<>();
        UiNode first = Ui.custom().focusable(true).onClick(() -> clicks.add(1))
            .style(s -> s.absolute().left(0).top(0).size(40, 20)).id("first");
        UiNode second = Ui.custom().focusable(true).onClick(() -> clicks.add(2))
            .style(s -> s.absolute().left(0).top(0).size(40, 20)).id("second");
        UiNode root = Ui.column(first, second).style(s -> s.relative().size(40, 20))
            .styleSheet(GcssStyleSheet.parse("""
                #first { background: #a00; cursor: grab; }
                #second { background: #00b; cursor: text; }
                #first:hover { background: #f00; }
                #second:hover { background: #00f; }
                .raised { z-index: 5; }
                .lowered { z-index: -3; }
                """));
        try (UiRuntime runtime = new UiRuntime(scope -> root, new RecordingHost(), 40, 20)) {
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas, 4, 5);
            assertEquals(List.of(0xffaa0000, 0xff0000ff), canvas.fillColors);
            assertSame(second, runtime.hitTest(4, 5));
            assertEquals(CursorShape.TEXT, runtime.cursorAt(4, 5));

            first.addClass("raised");
            assertSame(first, runtime.hitTest(4, 5));
            assertEquals(CursorShape.GRAB, runtime.cursorAt(4, 5));
            canvas.clearPaint();
            runtime.render(canvas, 4, 5);
            assertEquals(List.of(0xff0000bb, 0xffff0000), canvas.fillColors);
            assertTrue(runtime.mouseDown(4, 5, 0));
            assertTrue(runtime.mouseUp(4, 5, 0));
            assertTrue(runtime.keyDown(UiKey.TAB));
            assertSame(second, runtime.focused());

            first.removeClass("raised");
            assertSame(second, runtime.hitTest(4, 5), "a tie restores source order");
            assertTrue(runtime.mouseDown(4, 5, 0));
            assertTrue(runtime.mouseUp(4, 5, 0));
            assertEquals(List.of(1, 2), clicks);
            second.addClass("lowered");
            assertSame(first, runtime.hitTest(4, 5));
        }
    }

    @Test
    void visibilityHidesOnlyTheComputedBoxesAndDoesNotCollapseLayout() {
        Button hidden = Ui.button().style(s -> s.size(30, 12).backgroundColor(0xff00aa00));
        Button shown = Ui.button().style(s -> s.size(30, 12).backgroundColor(0xff0000aa))
            .style("visibility: visible");
        UiNode parent = Ui.column(hidden, shown).style(s -> s.size(30, 24).backgroundColor(0xffaa0000));
        try (UiRuntime runtime = new UiRuntime(scope -> parent, new RecordingHost(), 30, 24)) {
            assertTrue(runtime.mouseDown(4, 5, 0));
            assertSame(hidden, runtime.focused());
            parent.style("visibility: hidden");
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas, 4, 5);
            assertNull(runtime.focused());
            assertFalse(runtime.mouseUp(4, 5, 0));
            assertEquals(List.of(0xff0000aa), canvas.fillColors);
            assertEquals(new UiRect(0, 0, 30, 12), hidden.bounds());
            assertTrue(hidden.visibleBounds().isEmpty());
            assertNull(runtime.hitTest(4, 5));
            assertFalse(runtime.focusAndReveal(hidden));
            assertSame(shown, runtime.hitTest(4, 18));
            assertTrue(runtime.keyDown(UiKey.TAB));
            assertSame(shown, runtime.focused());
            parent.style("");
            assertSame(hidden, runtime.hitTest(4, 5));
        }
    }

    @Test
    void pointerEventsCanBeRestoredInsideAnOverlayAndDoNotDisableKeyboardInput() {
        AtomicInteger clicks = new AtomicInteger();
        Button base = Ui.button().style(s -> s.size(60, 20));
        Button item = Ui.button().onClick(clicks::incrementAndGet).style(s -> s.size(30, 20));
        UiNode menu = Ui.row(item).style(s -> s.size(60, 20)).style("cursor: grab");
        try (UiRuntime runtime = new UiRuntime(scope -> base, new RecordingHost(), 60, 20);
             UiOverlay ignored = runtime.showOverlay(menu, 0, 0)) {
            assertTrue(runtime.mouseDown(2, 2, 0));
            assertSame(item, runtime.focused());
            menu.style("pointer-events: none; cursor: grab");
            assertFalse(runtime.mouseUp(2, 2, 0));
            assertEquals(0, clicks.get());
            assertSame(base, runtime.hitTest(2, 2));
            assertEquals(CursorShape.POINTER, runtime.cursorAt(2, 2));
            assertTrue(runtime.keyDown(UiKey.ENTER));
            assertEquals(1, clicks.get());

            item.style("pointer-events: auto");
            assertSame(item, runtime.hitTest(2, 2));
            assertEquals(CursorShape.GRAB, runtime.cursorAt(2, 2));
            assertSame(base, runtime.hitTest(42, 2));
            item.style("pointer-events: auto; cursor: auto");
            assertEquals(CursorShape.POINTER, runtime.cursorAt(2, 2));
            item.style("pointer-events: auto; cursor: not-allowed");
            assertEquals(CursorShape.DISABLED, runtime.cursorAt(2, 2));
            assertTrue(runtime.mouseDown(2, 2, 0));
            assertTrue(runtime.mouseUp(2, 2, 0));
            assertEquals(2, clicks.get());
        }
    }

     private static final class StyleProbe extends UiNode {
        int computations;

        StyleProbe() { super(Node.column(), List.of()); }

        @Override void onComputedStyleChanged() { computations++; }
    }

    @Test
    void staticResizeRelayoutsWithoutRematchingButDirectionStillUpdatesLogicalPadding() {
        AtomicReference<Direction> direction = new AtomicReference<>(Direction.LTR);
        RecordingHost host = new RecordingHost() {
            @Override public Direction defaultDirection() { return direction.get(); }
        };
        StyleProbe child = new StyleProbe();
        UiNode root = Ui.column(child.addClass("item")).style(s -> s.fill()).styleSheet(GcssStyleSheet.parse(
            ".item { width: 50%; height: 20px; padding-inline-start: 7px; }"));
        try (UiRuntime runtime = new UiRuntime(scope -> root, host, 100, 60)) {
            runtime.layout();
            assertEquals(50, child.bounds().width());
            assertEquals(7f, child.layoutSnapshot().padding().left());
            int before = child.computations;
            runtime.resize(200, 60);
            runtime.layout();
            assertEquals(100, child.bounds().width());
            assertEquals(before, child.computations);

            direction.set(Direction.RTL);
            runtime.invalidateDirection();
            runtime.layout();
            assertEquals(0f, child.layoutSnapshot().padding().left());
            assertEquals(7f, child.layoutSnapshot().padding().right());
        }
    }

    @Test
    void combinedSheetsAndInlineVariableFallbackTrackViewportWithoutMediaRules() {
        UiNode scoped = Ui.row().addClass("item").styleSheet(GcssStyleSheet.combine(
            GcssStyleSheet.parse(".item { height: 10px; }"),
            GcssStyleSheet.parse(".item { width: 50vw; }")));
        UiNode inline = Ui.row().style("width: var(--missing, 25vw); height: 10px");
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.column(scoped), new RecordingHost(), 100, 60);
             UiOverlay ignored = runtime.showOverlay(inline, 0, 30)) {
            runtime.layout();
            assertEquals(50, scoped.bounds().width());
            assertEquals(25, inline.bounds().width());
            runtime.resize(200, 60);
            runtime.layout();
            assertEquals(100, scoped.bounds().width());
            assertEquals(50, inline.bounds().width());
        }
    }

    @Test
    void editingVariablesAddsAndRemovesViewportDependency() {
        StyleProbe child = new StyleProbe();
        child.style("width: var(--size, 12px); height: 10px");
        UiNode root = Ui.column(child);
        try (UiRuntime runtime = new UiRuntime(scope -> root, new RecordingHost(), 100, 60)) {
            runtime.layout();
            assertEquals(12, child.bounds().width());
            root.variables(v -> v.set("--size", "50vw"));
            runtime.layout();
            assertEquals(50, child.bounds().width());
            runtime.resize(200, 60);
            runtime.layout();
            assertEquals(100, child.bounds().width());

            root.variables(v -> v.set("--size", null));
            runtime.layout();
            int before = child.computations;
            runtime.resize(160, 60);
            runtime.layout();
            assertEquals(12, child.bounds().width());
            assertEquals(before, child.computations);
        }
    }

    @Test
    void viewportAndHostDirectionRefreshScopedRulesAndOverlayUnitsBeforeInput() {
        AtomicReference<Direction> direction = new AtomicReference<>(Direction.LTR);
        RecordingHost host = new RecordingHost() {
            @Override public Direction defaultDirection() { return direction.get(); }
        };
        GcssStyleSheet sheet = GcssStyleSheet.parse("""
            .responsive { width: 50vw; height: 20px; padding-inline-start: 7px; }
            @media (min-width: 150px) { .responsive { width: 75vw; cursor: grab; } }
            """);
        UiNode nested = Ui.row().addClass("responsive").styleSheet(sheet);
        UiNode overlay = Ui.row().addClass("responsive").styleSheet(sheet);
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.column(nested), host, 100, 60);
             UiOverlay ignored = runtime.showOverlay(overlay, 0, 30)) {
            runtime.layout();
            assertEquals(50, nested.bounds().width());
            assertEquals(50, overlay.bounds().width());
            assertEquals(7f, nested.layoutSnapshot().padding().left());
            runtime.resize(200, 60);
            assertSame(nested, runtime.hitTest(149, 2));
            assertEquals(CursorShape.GRAB, runtime.cursorAt(149, 32));
            assertEquals(150, overlay.bounds().width());
            direction.set(Direction.RTL);
            runtime.invalidateDirection();
            runtime.layout();
            for (UiNode node : List.of(nested, overlay)) {
                assertEquals(0f, node.layoutSnapshot().padding().left());
                assertEquals(7f, node.layoutSnapshot().padding().right());
            }
            runtime.resize(80, 60);
            runtime.layout();
            assertEquals(40, nested.bounds().width());
            assertEquals(40, overlay.bounds().width());
        }
    }

    @Test
    void opacityOnPrimitiveCanvasTintsTextSpansAndStrokesExactlyOnce() {
        List<Integer> strokes = new ArrayList<>();
        RecordingCanvas canvas = new RecordingCanvas() {
            @Override public void strokePolyline(double[] xy, int count, double width, int argb) { strokes.add(argb); }
        };
        CustomNode item = Ui.custom(ctx -> {
            assertEquals(0.25, ctx.opacity());
            ctx.canvas().fillRect(0, 0, 10, 10, 0x80112233);
            ctx.canvas().drawText("plain", 0, 0, 0xff112233);
            ctx.canvas().drawSpan(TextSpan.colored("color", 0x80445566), 0, 0, 0xff000000);
            ctx.canvas().drawSpan(TextSpan.of("fallback"), 0, 0, 0xff778899);
            ctx.canvas().strokePolyline(new double[] {0, 0, 10, 10}, 2, 1, 0xffaabbcc);
        }).style(s -> s.size(20, 20)).style("opacity: 0.5");
        UiNode parent = Ui.column(item).style("opacity: 0.5");
        UiNode sibling = Ui.row().style(s -> s.size(20, 20).backgroundColor(0xffabcdef));
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.column(parent, sibling), new RecordingHost(), 40, 40)) {
            runtime.render(canvas);
            assertEquals(List.of(0x20112233, 0xffabcdef), canvas.fillColors);
            assertEquals(List.of(0x40112233, 0x20445566, 0x40778899), canvas.textColors);
            assertEquals(List.of(0x40aabbcc), strokes);
            parent.style("opacity: 0");
            canvas.clearPaint();
            runtime.render(canvas);
            assertEquals(List.of(0xffabcdef), canvas.fillColors);
            assertTrue(canvas.textColors.isEmpty());
            assertSame(item, runtime.hitTest(1, 1), "opacity alone never disables input");
        }
    }

    @Test
    void switchingBackendsKeepsTheGcssClockButOnlyUsesSupportedGeometry() {
        long[] now = { 0L };
        RecordingHost host = new RecordingHost() {
            @Override public long nanoTime() { return now[0]; }
        };
        UiNode target = Ui.row().style(s -> s.size(20, 20).backgroundColor(0xff112233))
            .styleSheet(GcssStyleSheet.parse("""
                row { opacity: 0; transition: opacity 100ms linear, transform 100ms linear; cursor: grab; }
                row.on { opacity: 1; transform: translateX(40px); }
                """));
        RecordingCanvas simple = new RecordingCanvas();
        List<Double> alphas = new ArrayList<>();
        RecordingCanvas transformed = new RecordingCanvas() {
            @Override public boolean supportsTransforms() { return true; }
            @Override public void pushTransform(double x, double y, double scale, double alpha) { alphas.add(alpha); }
        };
        try (UiRuntime runtime = new UiRuntime(scope -> target, host, 80, 20)) {
            runtime.render(simple);
            assertTrue(simple.fills.isEmpty());
            assertSame(target, runtime.hitTest(1, 1));
            target.addClass("on");
            now[0] = 50_000_000L;
            runtime.render(transformed);
            assertEquals(List.of(0.5), alphas);
            assertEquals(List.of(0xff112233), transformed.fillColors);
            assertNull(runtime.hitTest(1, 1));
            assertEquals(CursorShape.GRAB, runtime.cursorAt(21, 1));
            runtime.render(simple);
            assertEquals(List.of(0x80112233), simple.fillColors);
            assertSame(target, runtime.hitTest(1, 1));
            assertNull(runtime.hitTest(21, 1));
        }
    }

    @Test
    void opacityLayersEncloseDescendantsAndRestoreTheBackendAfterFailure() {
        List<String> operations = new ArrayList<>();
        RecordingCanvas canvas = new RecordingCanvas() {
            @Override public boolean supportsOpacityLayers() { return true; }
            @Override public void pushOpacityLayer(double opacity) { operations.add("begin " + opacity); }
            @Override public void popOpacityLayer() { operations.add("end"); }
            @Override public void fillRect(int l, int t, int r, int b, int argb) { operations.add(Integer.toHexString(argb)); }
        };
        CustomNode child = Ui.custom().style(s -> s.size(20, 20).backgroundColor(0xff112233)).style("opacity: .25");
        UiNode root = Ui.column(child).style(s -> s.size(20, 20).backgroundColor(0xff445566)).style("opacity: .5");
        try (UiRuntime runtime = new UiRuntime(scope -> root, new RecordingHost(), 20, 20)) {
            List<String> expected = List.of("begin 0.5", "ff445566", "begin 0.25", "ff112233", "end", "end");
            runtime.render(canvas);
            assertEquals(expected, operations);
            operations.clear();
            child.painter(ctx -> { throw new IllegalStateException("paint"); });
            assertThrows(IllegalStateException.class, () -> runtime.render(canvas));
            assertEquals(expected, operations);
        }
    }

    @Test
    void unstyledButtonsUseHostForegroundForFeedbackWithoutPaintingAStateSkin() {
        int foreground = 0xff234567;
        Button button = Ui.button("go").style(s -> s.size(40, 20));
        try (UiRuntime runtime = new UiRuntime(scope -> button, new RecordingHost(), 40, 20)) {
            runtime.theme(UiTheme.builder().textColor(foreground).build());
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas, 2, 2);
            assertTrue(canvas.fills.isEmpty());
            assertEquals(List.of(foreground), canvas.textColors);
            assertTrue(runtime.keyDown(UiKey.TAB));
            runtime.render(canvas, 2, 2);
            assertTrue(canvas.fillColors.contains(foreground));
            button.disabled(true);
            canvas.clearPaint();
            runtime.render(canvas, 2, 2);
            assertTrue(canvas.fills.isEmpty());
            assertEquals(List.of(foreground), canvas.textColors);
        }
    }

    @Test
    void absoluteDescendantPaintsAndReceivesInputAtItsContainingBlockPosition() {
        AtomicInteger clicks = new AtomicInteger();
        Button button = Ui.button("open").onClick(clicks::incrementAndGet)
            .style(style -> style.absolute().left(12).top(8).size(25, 18));
        UiNode wrapper = Ui.column(button).style(style -> style.size(40, 25));
        UiNode root = Ui.column(wrapper).style(style -> style.relative().padding(30).size(100, 100));
        try (UiRuntime runtime = new UiRuntime(scope -> root, new RecordingHost(), 100, 100)) {
            runtime.render(new RecordingCanvas(), -1, -1);
            assertEquals(new UiRect(30, 30, 70, 55), wrapper.bounds());
            assertEquals(new UiRect(12, 8, 37, 26), button.visibleBounds());
            assertTrue(runtime.mouseDown(13, 9, 0));
            assertTrue(runtime.mouseUp(13, 9, 0));
            assertEquals(1, clicks.get());
        }
    }

    @Test
    void overlaysPaintOutsideAnchorClipsAndInterceptPointerBeforeTheMainTree() {
        AtomicInteger baseClicks = new AtomicInteger();
        AtomicInteger overlayClicks = new AtomicInteger();
        Button base = Ui.button("base").onClick(baseClicks::incrementAndGet).style(style -> style.size(60, 30));
        UiNode root = Ui.column(Ui.column(base).style(style -> style.size(60, 30).clip()));
        Button menu = Ui.button("menu").onClick(overlayClicks::incrementAndGet)
            .style(style -> style.size(25, 18).backgroundColor(0xff112233));
        try (UiRuntime runtime = new UiRuntime(scope -> root, new RecordingHost(), 100, 60);
             UiOverlay overlay = runtime.showOverlay(menu, 50, 8)) {
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas, -1, -1);
            assertEquals(new UiRect(50, 8, 75, 26), menu.visibleBounds());
            assertTrue(canvas.fillColors.contains(0xff112233));
            assertEquals(0, canvas.clipDepth);

            assertTrue(runtime.mouseDown(55, 15, 0));
            assertTrue(runtime.mouseUp(55, 15, 0));
            assertEquals(1, overlayClicks.get());
            assertEquals(0, baseClicks.get());
            assertTrue(runtime.mouseDown(10, 15, 0));
            assertTrue(runtime.mouseUp(10, 15, 0));
            assertEquals(1, baseClicks.get());
        }
    }

    @Test
    void modalTrapsFocusAndRestoresItOnClose() {
        Button base = Ui.button("base");
        Button dialog = Ui.button("dialog").style(style -> style.size(40, 20));
        try (UiRuntime runtime = new UiRuntime(scope -> base, new RecordingHost(), 100, 60)) {
            assertTrue(runtime.keyDown(UiKey.TAB, 0));
            assertSame(base, runtime.focused());
            try (UiOverlay modal = runtime.showModal(dialog, 30, 30)) {
                assertTrue(runtime.mouseDown(2, 2, 0));
                assertTrue(runtime.mouseUp(2, 2, 0));
                assertTrue(runtime.mouseScroll(2, 2, 0, 1));
                assertTrue(runtime.keyDown(UiKey.TAB, 0));
                assertSame(dialog, runtime.focused());
                assertTrue(runtime.keyDown(UiKey.TAB, KeyModifiers.SHIFT));
                assertSame(dialog, runtime.focused());
                assertTrue(runtime.mouseDown(35, 35, 0));
                assertTrue(runtime.mouseMove(2, 2));
                assertTrue(runtime.mouseDrag(2, 2, 0, -33, -33));
                assertTrue(runtime.mouseUp(2, 2, 0));
            }
            assertSame(base, runtime.focused());
            assertNull(dialog.runtime);
        }
    }

    @Test
    void attachedRuntimeRootsCannotBeReparented() {
        UiNode main = Ui.text("main");
        try (UiRuntime runtime = new UiRuntime(scope -> main, new RecordingHost(), 40, 20)) {
            UiNode detached = Ui.column();
            assertThrows(IllegalArgumentException.class, () -> Ui.column(main));
            assertThrows(IllegalArgumentException.class, () -> Ui.scroll(main));
            assertThrows(IllegalArgumentException.class, () -> detached.add(main));
            assertThrows(IllegalArgumentException.class, () -> detached.replaceChildren(main));
            assertThrows(IllegalArgumentException.class, () -> runtime.showOverlay(main, 0, 0));
            assertNull(main.parent());
            assertNull(main.layout.parent());
            assertSame(runtime, main.runtime);
        }
    }

    @Test
    void remountedOverlayTextUsesCurrentHostMetrics() {
        RecordingHost host = new RecordingHost();
        TextNode tip = Ui.multilineText("abcdefgh").style(style -> style.width(24));
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.column(), host, 100, 80)) {
            RecordingCanvas canvas = new RecordingCanvas();
            try (UiOverlay ignored = runtime.showTooltip(tip, 0, 0)) {
                runtime.render(canvas, -1, -1);
                assertEquals(List.of("abcd", "efgh"), canvas.texts);
            }
            host.characterWidth = 12;
            runtime.invalidateTextMetrics();
            canvas.clearPaint();
            try (UiOverlay ignored = runtime.showTooltip(tip, 0, 0)) {
                runtime.render(canvas, -1, -1);
                assertEquals(List.of("ab", "cd", "ef", "gh"), canvas.texts);
            }
        }
    }

    @Test
    void delayedTooltipIsInputTransparentAndDisappearsWhenPointerLeaves() {
        AtomicInteger clicks = new AtomicInteger();
        Button anchor = Ui.button("base").onClick(clicks::incrementAndGet).style(style -> style.size(40, 18));
        AtomicReference<UiNode> shown = new AtomicReference<>();
        anchor.tooltip(() -> {
            UiNode tip = Ui.text("tip");
            shown.set(tip);
            return tip;
        });
        long[] now = {0L};
        RecordingHost host = new RecordingHost() {
            @Override public long nanoTime() { return now[0]; }
        };
        try (UiRuntime runtime = new UiRuntime(scope -> anchor, host, 60, 40)) {
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas, 3, 3);
            assertFalse(canvas.texts.contains("tip"));
            now[0] = 500_000_000L;
            runtime.render(canvas, 3, 3);
            assertTrue(canvas.texts.contains("tip"));
            assertEquals(new UiRect(11, 15, 29, 23), shown.get().bounds());
            runtime.render(canvas, 5, 5);
            assertEquals(new UiRect(13, 17, 31, 25), shown.get().bounds());

            try (UiOverlay tip = runtime.showTooltip(Ui.button("transparent"), 0, 0)) {
                assertTrue(runtime.mouseDown(3, 3, 0));
                assertTrue(runtime.mouseUp(3, 3, 0));
                assertEquals(1, clicks.get());
            }
            canvas.clearPaint();
            runtime.render(canvas, 59, 39);
            assertFalse(canvas.texts.contains("tip"));
            assertNull(shown.get().runtime);
        }
    }

    @Test
    void containedCustomPaintersOnlyClipWhenRequested() {
        CustomNode widget = Ui.custom().style(style -> style.size(30, 15));
        Button button = Ui.button("fit").style(style -> style.size(30, 15));
        UiNode root = Ui.column(button, widget);
        RecordingHost host = new RecordingHost() {
            @Override public UiTheme theme() {
                return UiTheme.builder().surfacePainter("button", context -> { }).build();
            }
        };
        try (UiRuntime runtime = new UiRuntime(scope -> root, host, 60, 40)) {
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas, -1, -1);
            UiRect surface = button.visibleBounds();
            Clip buttonClip = new Clip(surface.left(), surface.top(), surface.right(), surface.bottom());
            assertEquals(List.of(buttonClip), canvas.clips);
            assertEquals(0, canvas.clipDepth);

            canvas.clearPaint();
            widget.painter(context -> context.canvas().fillRect(-10, -10, 70, 50, 0xff112233));
            runtime.render(canvas, -1, -1);
            assertEquals(List.of(buttonClip), canvas.clips, "custom content adds no implicit clip");
            assertEquals(0, canvas.clipDepth);

            canvas.clearPaint();
            widget.painter(CustomPainter.clipped(context -> context.canvas().fillRect(-10, -10, 70, 50, 0xff112233)));
            runtime.render(canvas, -1, -1);
            UiRect bounds = widget.visibleBounds();
            assertEquals(List.of(buttonClip, new Clip(bounds.left(), bounds.top(), bounds.right(), bounds.bottom())),
                canvas.clips);
            assertEquals(0, canvas.clipDepth);
        }
    }

    @Test
    void escapeDismissesTopModalAndBackdropDismissalConsumesRelease() {
        Button base = Ui.button("base");
        try (UiRuntime runtime = new UiRuntime(scope -> base, new RecordingHost(), 100, 60)) {
            assertTrue(runtime.keyDown(UiKey.TAB, 0));
            UiOverlay lower = runtime.showModal(Ui.button("lower"), 20, 20).dismissOnBackdropClick(true);
            UiOverlay upper = runtime.showModal(Ui.button("upper"), 10, 10).dismissOnEscape(false);
            assertTrue(runtime.capturesKeyboard());
            assertTrue(runtime.keyDown(UiKey.ESCAPE, 0));
            assertFalse(upper.closed);
            upper.dismissOnEscape(true);
            assertTrue(runtime.keyDown(UiKey.ESCAPE, 0));
            assertTrue(upper.closed);
            assertFalse(lower.closed);
            assertTrue(runtime.mouseDown(0, 0, 0));
            assertTrue(lower.closed);
            assertFalse(runtime.capturesKeyboard());
            assertTrue(runtime.mouseDrag(1, 1, 0, 1, 1));
            assertTrue(runtime.mouseUp(1, 1, 0));
            assertSame(base, runtime.focused());
        }
    }

    @Test
    void inputDisabledModalContentStillDistinguishesContentFromBackdrop() {
        Button base = Ui.button().style(style -> style.size(100, 60));
        UiNode dialog = Ui.button().style(style -> style.size(40, 20)).inputEnabled(false);
        try (UiRuntime runtime = new UiRuntime(scope -> base, new RecordingHost(), 100, 60)) {
            UiOverlay modal = runtime.showModal(dialog, 30, 30).dismissOnBackdropClick(true);
            assertSame(base, runtime.hitTest(35, 35));
            assertTrue(runtime.mouseDown(35, 35, 0));
            assertTrue(runtime.mouseUp(35, 35, 0));
            assertFalse(modal.isClosed());
            assertTrue(runtime.keyDown(UiKey.TAB, 0));
            assertNull(runtime.focused());

            assertTrue(runtime.mouseDown(5, 5, 0));
            assertTrue(runtime.mouseUp(5, 5, 0));
            assertTrue(modal.isClosed());
        }
    }

    @Test
    void rejectedPressBubblesAndCapturedReleaseReportsWhetherItWasInside() {
        AtomicReference<Boolean> inside = new AtomicReference<>();
        AtomicInteger presses = new AtomicInteger();
        CustomNode parent = Ui.custom().onInput(new CustomInputHandler() {
            @Override public boolean onMouseDown(UiNode node, double x, double y, int button) {
                presses.incrementAndGet();
                return button == 1;
            }

            @Override public boolean onMouseUp(UiNode node, double x, double y, int button, boolean inBounds) {
                inside.set(inBounds);
                return true;
            }
        }).style(style -> style.size(60, 25));
        parent.add(Ui.button("child"));
        try (UiRuntime runtime = new UiRuntime(scope -> parent, new RecordingHost(), 100, 60)) {
            assertTrue(runtime.mouseDown(5, 5, 1));
            assertEquals(1, presses.get());
            assertTrue(runtime.mouseUp(80, 50, 1));
            assertEquals(false, inside.get());
        }
    }

    @Test
    void translucentOutlinesCoverEachVisibleEdgePixelExactlyOnce() {
        for (int w = 1; w <= 5; w++) {
            for (int h = 1; h <= 5; h++) {
                UiRect bounds = new UiRect(0, 0, w, h);
                for (UiRect clip : List.of(bounds, bounds.intersect(new UiRect(1, 1, 4, 4)))) {
                    RecordingCanvas canvas = new RecordingCanvas();
                    UiNode.drawOutline(canvas, bounds, clip, 0x80123456);
                    int[][] hits = new int[h][w];
                    for (Clip fill : canvas.fills) {
                        for (int y = fill.top(); y < fill.bottom(); y++) {
                            for (int x = fill.left(); x < fill.right(); x++) hits[y][x]++;
                        }
                    }
                    for (int y = 0; y < h; y++) {
                        for (int x = 0; x < w; x++) {
                            boolean edge = x == 0 || y == 0 || x == w - 1 || y == h - 1;
                            assertEquals(edge && clip.contains(x, y) ? 1 : 0, hits[y][x]);
                        }
                    }
                }
            }
        }
    }

    @Test
    void aClippedFocusOutlineDoesNotDrawAFakeEdge() {
        Button button = Ui.button("focus").style(style -> style.size(60, 20).focusOutlineColor(0xff12abcd));
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.column(button).style(style -> style.size(30, 20).clip()),
            new RecordingHost(), 100, 40)) {
            assertTrue(runtime.keyDown(UiKey.TAB, 0));
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas, -1, -1);
            for (int i = 0; i < canvas.fills.size(); i++) {
                assertFalse(canvas.fillColors.get(i) == 0xff12abcd && canvas.fills.get(i).left() == 29);
            }
            assertTrue(canvas.fillColors.contains(0xff12abcd));
        }
    }

    @Test
    void customInputsReceiveModifiersAndSupplementaryCodePoints() {
        AtomicInteger modifiers = new AtomicInteger();
        AtomicInteger codePoint = new AtomicInteger();
        CustomNode target = Ui.custom().focusable(true).style(style -> style.size(20, 10))
            .onInput(new CustomInputHandler() {
                @Override public boolean onKeyDown(UiNode node, UiKeyEvent event) {
                    modifiers.set(event.modifiers());
                    return true;
                }

                @Override public boolean onCharTyped(UiNode node, int value) {
                    codePoint.set(value);
                    return true;
                }
            });
        try (UiRuntime runtime = new UiRuntime(scope -> target, new RecordingHost(), 40, 20)) {
            assertTrue(runtime.keyDown(UiKey.TAB));
            assertTrue(runtime.keyDown(UiKey.A, KeyModifiers.CONTROL | KeyModifiers.SHIFT));
            assertEquals(KeyModifiers.CONTROL | KeyModifiers.SHIFT, modifiers.get());
            assertTrue(runtime.keyDown(UiKey.A, 0));
            assertEquals(0, modifiers.get());
            assertTrue(runtime.keyDown(UiKey.A, KeyModifiers.SHIFT));
            assertEquals(KeyModifiers.SHIFT, modifiers.get());
            assertTrue(runtime.keyDown(UiKey.A));
            assertEquals(0, modifiers.get());
            assertTrue(runtime.charTyped(0x1f642));
            assertEquals(0x1f642, codePoint.get());
            assertFalse(runtime.charTyped(Character.MIN_HIGH_SURROGATE));
        }
    }

    @Test
    void matchingRulesReachLayoutAndCustomPainting() {
        GcssProperty<Integer> fillColor = GcssProperty.builder("fill-color", GcssParser::parseColor)
            .initial(0).affects(GcssProperty.Impact.PAINT).build();
        GcssStyleSheet sheet = new GcssParser().register(fillColor).parse("""
            .health-bar { width: 80px; height: 6px; background-color: #333; fill-color: #8c4; }
            .health-bar.low { fill-color: #d44; }
            """);
        CustomNode bar = Ui.custom(context -> {
            UiRect bounds = context.bounds();
            int fill = context.node().style().property("fill-color", Integer.class);
            context.canvas().fillRect(bounds.left(), bounds.top(), bounds.left() + bounds.width() / 2,
                bounds.bottom(), fill);
        }).addClass("health-bar", "low").styleSheet(sheet);

        try (UiRuntime runtime = new UiRuntime(scope -> bar, new RecordingHost(), 100, 20)) {
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas, -1, -1);

            assertEquals(new UiRect(0, 0, 80, 6), bar.bounds());
            assertEquals(List.of(new Clip(0, 0, 80, 6), new Clip(0, 0, 40, 6)), canvas.fills);
            assertEquals(List.of(0xff333333, 0xffdd4444), canvas.fillColors);
        }
    }

    @Test
    void stateTextRetainsLayoutAndOnlyRecomputesWhenTextChanges() {
        RecordingHost host = new RecordingHost();
        AtomicReference<State<Integer>> count = new AtomicReference<>();
        UiRuntime runtime = new UiRuntime(scope -> {
            State<Integer> value = scope.state(9);
            count.set(value);
            return Ui.text(value, current -> "Count: " + current);
        }, host, 100, 30);

        int initialMeasures = host.measurements.get();
        RecordingCanvas canvas = new RecordingCanvas();
        runtime.render(canvas, 0, 0);
        assertEquals(initialMeasures, host.measurements.get(), "mount performed initial layout");
        runtime.render(canvas, 0, 0);
        assertEquals(initialMeasures, host.measurements.get(), "unchanged frame reused cached layout");

        count.get().set(10);
        runtime.render(canvas, 0, 0);
        int changedMeasures = host.measurements.get();
        assertTrue(changedMeasures > initialMeasures);
        assertEquals("Count: 10", canvas.texts.get(canvas.texts.size() - 1));
        runtime.render(canvas, 0, 0);
        assertEquals(changedMeasures, host.measurements.get(), "unchanged state did not invalidate layout");
        runtime.close();
    }

    @Test
    void primaryPointerCaptureCancelsOutsideAndFocusTraversesLogically() {
        RecordingHost host = new RecordingHost();
        AtomicInteger firstClicks = new AtomicInteger();
        AtomicInteger secondClicks = new AtomicInteger();
        UiRuntime runtime = new UiRuntime(scope -> Ui.row(
            Ui.button("First").style(s -> s.backgroundColor(0xff112233)).onClick(firstClicks::incrementAndGet),
            Ui.button("Second").style(s -> s.backgroundColor(0xff445566)).onClick(secondClicks::incrementAndGet)
        ).style(style -> style.gap(2)), host, 100, 30);
        RecordingCanvas canvas = new RecordingCanvas();
        runtime.render(canvas, 0, 0);
        assertEquals(2, canvas.fills.size());
        assertTrue(canvas.fills.get(1).left > canvas.fills.get(0).right,
            "style edits preserve the row's flex direction and gap");

        assertTrue(runtime.mouseDown(2, 2, 0));
        assertTrue(runtime.mouseUp(90, 25, 0));
        assertEquals(0, firstClicks.get(), "release outside cancels activation");

        assertTrue(runtime.mouseDown(2, 2, 0));
        assertTrue(runtime.mouseUp(2, 2, 0));
        assertEquals(1, firstClicks.get());

        assertTrue(runtime.keyDown(UiKey.TAB, 0));
        assertTrue(runtime.keyDown(UiKey.ENTER, 0));
        assertEquals(1, secondClicks.get());
        assertTrue(runtime.keyDown(UiKey.TAB, KeyModifiers.SHIFT));
        assertTrue(runtime.keyDown(UiKey.SPACE, 0));
        assertEquals(2, firstClicks.get());
        assertEquals(0, canvas.clipDepth);
        runtime.close();
    }

    @Test
    void clippingAndHitTestingUseHalfOpenIntegerEdges() {
        AtomicInteger clicks = new AtomicInteger();
        UiRuntime runtime = new UiRuntime(scope -> Ui.column(
            Ui.button("x").onClick(clicks::incrementAndGet)
                .style(style -> style.width(12).height(12))
        ).style(style -> style.width(5).height(12).clip()), new RecordingHost(), 20, 20);
        RecordingCanvas canvas = new RecordingCanvas();
        runtime.render(canvas, 0, 0);

        assertTrue(canvas.clips.stream().anyMatch(clip -> clip.equals(new Clip(0, 0, 5, 12))));
        assertTrue(runtime.mouseDown(4.99, 2, 0));
        assertTrue(runtime.mouseUp(4.99, 2, 0));
        assertEquals(1, clicks.get());
        assertFalse(runtime.mouseDown(5, 2, 0), "right edge is excluded by the half-open clip");
        assertEquals(0, canvas.clipDepth);
        runtime.close();
    }

    @Test
    void unclippedOverflowRemainsPaintedAndHittableButClipSuppressesIt() {
        AtomicInteger clicks = new AtomicInteger();
        Button overflowing = Ui.button("overflow").onClick(clicks::incrementAndGet)
            .style(style -> style.layout(layout -> layout.absolute().left(20).top(0)).size(20, 18).backgroundColor(0xff112233));
        UiNode inputParent = Ui.custom().onInput(new CustomInputHandler() {})
            .style(style -> style.size(10, 20)).add(overflowing);
        UiRuntime unclipped = new UiRuntime(scope -> inputParent, new RecordingHost(), 60, 30);
        RecordingCanvas canvas = new RecordingCanvas();
        unclipped.render(canvas, 0, 0);
        assertTrue(canvas.fills.stream().anyMatch(rect -> rect.left == 20));
        assertTrue(unclipped.mouseDown(21, 2, 0));
        assertTrue(unclipped.mouseUp(21, 2, 0));
        assertEquals(1, clicks.get());
        unclipped.close();

        Button clippedButton = Ui.button("overflow").onClick(clicks::incrementAndGet)
            .style(style -> style.layout(layout -> layout.absolute().left(20).top(0)).size(20, 18).backgroundColor(0xff112233));
        UiRuntime clipped = new UiRuntime(scope -> Ui.column(clippedButton)
            .style(style -> style.size(10, 20).clip()), new RecordingHost(), 60, 30);
        RecordingCanvas clippedCanvas = new RecordingCanvas();
        clipped.render(clippedCanvas, 0, 0);
        assertFalse(clippedCanvas.fills.stream().anyMatch(rect -> rect.left >= 20));
        assertFalse(clipped.mouseDown(21, 2, 0));
        assertFalse(clipped.keyDown(UiKey.TAB, 0), "fully clipped controls are not focusable");
        clipped.close();
    }

    @Test
    void hiddenOverflowClipsPaintingVisibleBoundsAndPointerHits() {
        AtomicInteger clicks = new AtomicInteger();
        Button button = Ui.button("wide").onClick(clicks::incrementAndGet)
            .style(style -> style.width(150).height(20).flexShrink(0).backgroundColor(0xff112233));
        UiNode row = Ui.row(button).style(style -> style.width(80).height(30).overflow(Overflow.HIDDEN));
        try (UiRuntime runtime = new UiRuntime(scope -> row, new RecordingHost(), 250, 60)) {
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas, -1, -1);

            assertEquals(new UiRect(0, 0, 80, 30), row.visibleBounds(),
                "a clipped element is not clipped by its own overflow");
            assertEquals(new UiRect(0, 0, 80, 20), button.visibleBounds());
            assertTrue(canvas.fills.contains(new Clip(0, 0, 80, 20)));
            assertFalse(canvas.fills.stream().anyMatch(rect -> rect.right() > 80),
                "descendants paint only inside the overflow clip");

            assertTrue(runtime.mouseDown(79, 5, 0));
            assertTrue(runtime.mouseUp(79, 5, 0));
            assertEquals(1, clicks.get());

            assertFalse(runtime.mouseDown(100, 5, 0), "pointer hits outside overflow:hidden are rejected");
            assertFalse(runtime.mouseUp(100, 5, 0));
            assertEquals(1, clicks.get());
        }
    }

    @Test
    void hiddenOverflowClipsToThePaddingBoxAndAcrossAxes() {
        UiNode padded = Ui.row(Ui.button("child").style(style -> style.size(20, 10)))
            .style(style -> style.size(40, 20).border(2).padding(5).clip().overflow(Overflow.HIDDEN));
        try (UiRuntime runtime = new UiRuntime(scope -> padded, new RecordingHost(), 60, 30)) {
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas, -1, -1);
            assertTrue(canvas.clips.contains(new Clip(2, 2, 38, 18)),
                "overflow clips at the padding edge, inside the border");
        }

        AtomicInteger clicks = new AtomicInteger();
        Button button = Ui.button("tall").onClick(clicks::incrementAndGet)
            .style(style -> style.width(20).height(40).flexShrink(0));
        UiNode mixed = Ui.row(button).style(style -> style.width(40).height(20)
            .overflowX(Overflow.HIDDEN).overflowY(Overflow.VISIBLE));
        try (UiRuntime runtime = new UiRuntime(scope -> mixed, new RecordingHost(), 80, 60)) {
            assertFalse(runtime.mouseDown(5, 30, 0),
                "a visible axis paired with a hidden one still clips, matching CSS overflow resolution");
            assertEquals(0, clicks.get());
        }
    }

    @Test
    void clipOverflowPreservesTheVisibleAxisForPaintingAndPointerHits() {
        for (boolean clipX : new boolean[]{true, false}) {
            AtomicInteger clicks = new AtomicInteger();
            Button button = Ui.button("overflow").onClick(clicks::incrementAndGet)
                .style(style -> style.size(40, 40).flexShrink(0).backgroundColor(0xff112233));
            UiNode container = Ui.row(button).style(style -> style.size(20, 20).border(2)
                .overflow(clipX ? Overflow.CLIP : Overflow.VISIBLE, clipX ? Overflow.VISIBLE : Overflow.CLIP));

            try (UiRuntime runtime = new UiRuntime(scope -> container, new RecordingHost(), 60, 60)) {
                RecordingCanvas canvas = new RecordingCanvas();
                runtime.render(canvas, -1, -1);

                UiRect painted = clipX ? new UiRect(2, 2, 18, 42) : new UiRect(2, 2, 42, 18);
                assertEquals(painted, button.visibleBounds());
                assertTrue(canvas.fills.contains(new Clip(painted.left(), painted.top(), painted.right(), painted.bottom())));
                assertTrue(canvas.clips.contains(clipX ? new Clip(2, 0, 18, 60) : new Clip(0, 2, 60, 18)));

                int visibleX = clipX ? 5 : 30;
                int visibleY = clipX ? 30 : 5;
                assertSame(button, runtime.hitTest(visibleX, visibleY));
                assertTrue(runtime.mouseDown(visibleX, visibleY, 0));
                assertTrue(runtime.mouseUp(visibleX, visibleY, 0));
                assertEquals(1, clicks.get());

                assertNull(runtime.hitTest(visibleY, visibleX));
                assertFalse(runtime.mouseDown(visibleY, visibleX, 0));
            }
        }
    }

    @Test
    void focusHoverPressedAndDisabledAppearancesAreIndependentAndVisible() {
        Button button = Ui.button("focus me");
        UiRuntime runtime = new UiRuntime(scope -> button, new RecordingHost(), 80, 24);
        UiTheme theme = UiTheme.builder().buttonBackground(0xff112233).buttonHoverBackground(0xff223344)
            .buttonPressedBackground(0xff334455).buttonDisabledBackground(0xff445566)
            .focusOutlineColor(0xff556677).disabledTextColor(0xff667788).build();
        runtime.theme(theme);
        RecordingCanvas canvas = new RecordingCanvas();

        runtime.render(canvas, 100, 100);
        assertEquals(theme.buttonBackground(), canvas.fillColors.get(0));
        assertTrue(runtime.keyDown(UiKey.TAB, 0));

        canvas.clearPaint();
        runtime.render(canvas, 1, 1);
        assertEquals(theme.buttonHoverBackground(), canvas.fillColors.get(0));
        assertTrue(canvas.fillColors.contains(theme.focusOutlineColor()), "focus remains visible while hovered");

        assertTrue(runtime.mouseDown(1, 1, 0));
        canvas.clearPaint();
        runtime.render(canvas, 1, 1);
        assertEquals(theme.buttonPressedBackground(), canvas.fillColors.get(0));
        assertTrue(canvas.fillColors.contains(theme.focusOutlineColor()), "focus remains visible while pressed");
        runtime.mouseUp(1, 1, 0);

        button.disabled(true);
        canvas.clearPaint();
        runtime.render(canvas, 1, 1);
        assertEquals(theme.buttonDisabledBackground(), canvas.fillColors.get(0));
        assertEquals(theme.disabledTextColor(), canvas.textColors.get(0));
        runtime.close();
    }

    @Test
    void explicitButtonColorsWinOverInteractiveThemeFallbacks() {
        int foreground = 0xff123456, background = 0xffabcdef;
        Button button = Ui.button("Styled").style(s -> s.size(80, 24).textColor(foreground).backgroundColor(background));
        try (UiRuntime runtime = new UiRuntime(scope -> button, new RecordingHost(), 80, 24)) {
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas, 1, 1);
            assertEquals(background, canvas.fillColors.get(0));
            assertTrue(runtime.mouseDown(1, 1, 0));
            canvas.clearPaint();
            runtime.render(canvas, 1, 1);
            assertEquals(background, canvas.fillColors.get(0));
            runtime.mouseUp(1, 1, 0);
            button.disabled(true);
            canvas.clearPaint();
            runtime.render(canvas, 1, 1);
            assertEquals(background, canvas.fillColors.get(0));
            assertEquals(foreground, canvas.textColors.get(0));
        }
    }

    @Test
    void tabSkipsDisplayNoneAndFocusIsClearedWhenStyleHidesButton() {
        Button hidden = Ui.button("hidden").style(style -> style.layout(layout -> layout.display(Display.NONE)));
        AtomicInteger clicks = new AtomicInteger();
        Button visible = Ui.button("visible").onClick(clicks::incrementAndGet);
        UiRuntime runtime = new UiRuntime(scope -> Ui.column(hidden, visible), new RecordingHost(), 100, 40);
        RecordingCanvas canvas = new RecordingCanvas();
        runtime.render(canvas, 0, 0);
        assertTrue(runtime.keyDown(UiKey.TAB, 0));
        assertTrue(runtime.keyDown(UiKey.ENTER, 0));
        assertEquals(1, clicks.get());

        visible.style(style -> style.layout(layout -> layout.display(Display.NONE)));
        runtime.render(canvas, 0, 0);
        assertFalse(runtime.keyDown(UiKey.TAB, 0));
        assertFalse(runtime.keyDown(UiKey.ENTER, 0), "a retained hidden focus is discarded after layout");
        runtime.close();
    }

    @Test
    void resizeClearsFocusWhenPreviouslyVisibleButtonLeavesTheViewport() {
        AtomicInteger clicks = new AtomicInteger();
        UiRuntime runtime = new UiRuntime(scope -> Ui.button("go").onClick(clicks::incrementAndGet),
            new RecordingHost(), 60, 24);
        RecordingCanvas canvas = new RecordingCanvas();
        runtime.render(canvas, 0, 0);
        assertTrue(runtime.keyDown(UiKey.TAB, 0));

        runtime.resize(0, 0);
        runtime.render(canvas, 0, 0);
        assertFalse(runtime.keyDown(UiKey.ENTER, 0));
        assertFalse(runtime.keyDown(UiKey.TAB, 0));
        assertEquals(0, clicks.get());
        runtime.close();
    }

    @Test
    void textStateFromAnotherRuntimeIsRejectedBeforeObserverRegistration() {
        AtomicReference<State<Integer>> foreignState = new AtomicReference<>();
        UiRuntime owner = new UiRuntime(scope -> {
            foreignState.set(scope.state(1));
            return Ui.text("owner");
        }, new RecordingHost(), 40, 20);
        assertThrows(IllegalArgumentException.class, () -> new UiRuntime(
            scope -> Ui.text(foreignState.get(), Object::toString), new RecordingHost(), 40, 20));
        owner.close();
    }

    @Test
    void resizeClearFocusAndCloseRespectCaptureAndCleanupLifecycle() {
        AtomicInteger clicks = new AtomicInteger();
        AtomicInteger cleanups = new AtomicInteger();
        UiRuntime runtime = new UiRuntime(scope -> {
            scope.onDispose(cleanups::incrementAndGet);
            return Ui.button("go").onClick(clicks::incrementAndGet);
        }, new RecordingHost(), 40, 20);
        RecordingCanvas canvas = new RecordingCanvas();
        runtime.render(canvas, 0, 0);
        assertTrue(runtime.mouseDown(1, 1, 0));
        runtime.clearFocus();
        assertFalse(runtime.mouseUp(1, 1, 0), "clearFocus also clears pointer capture");

        runtime.render(canvas, 0, 0);
        assertTrue(runtime.mouseDown(1, 1, 0));
        runtime.resize(50, 20);
        assertFalse(runtime.mouseUp(1, 1, 0), "resize cancels capture on stale bounds");
        assertTrue(runtime.mouseDown(1, 1, 0), "input immediately uses updated resized layout without waiting for render");
        assertTrue(runtime.mouseUp(1, 1, 0));
        assertEquals(1, clicks.get());

        runtime.close();
        runtime.close();
        assertEquals(1, cleanups.get());
        assertFalse(runtime.mouseDown(1, 1, 0));
        assertFalse(runtime.keyDown(UiKey.ENTER, 0));
    }

    @Test
    void detachingDuringInitialBindingStopsTheRestOfTheMount() {
        var source = new AtomicReference<State<Integer>>();
        try (var runtime = new UiRuntime(scope -> {
            source.set(scope.state(0));
            return Ui.column();
        }, new RecordingHost(), 60, 20)) {
            var parent = runtime.root();
            var calls = new ArrayList<Integer>();
            var child = Ui.column(Ui.text("nested").bind(source.get(), calls::add));
            child.bind(source.get(), value -> parent.remove(child)).bind(source.get(), calls::add);

            assertThrows(IllegalStateException.class, () -> parent.mount(scope -> child));
            source.get().set(1);
            assertTrue(calls.isEmpty());
            assertTrue(parent.children().isEmpty());
            assertNull(child.children().get(0).runtime);
        }
    }

    @Test
    void rollbackLeavesANewerMountOfTheSameNodeAlone() {
        var source = new AtomicReference<State<Integer>>();
        var disposed = new ArrayList<String>();
        try (var runtime = new UiRuntime(scope -> {
            source.set(scope.state(0));
            return Ui.column();
        }, new RecordingHost(), 60, 20)) {
            var parent = runtime.root();
            var child = Ui.column();
            child.bind(source.get(), ignored -> {
                if (!disposed.isEmpty()) return;
                parent.remove(child);
                parent.mount(scope -> {
                    scope.onDispose(() -> disposed.add("new"));
                    return child;
                });
            });
            assertThrows(IllegalStateException.class, () -> parent.mount(scope -> {
                scope.onDispose(() -> disposed.add("old"));
                return child;
            }));
            assertEquals(List.of(child), parent.children());
            assertEquals(List.of("old"), disposed);
        }
        assertEquals(List.of("old", "new"), disposed);
    }

    @Test
    void cleanupCannotMountNewChildrenIntoADetachingParent() {
        try (var runtime = new UiRuntime(scope -> Ui.column(), new RecordingHost(), 60, 20)) {
            var parent = runtime.root().mount(scope -> Ui.column());
            parent.mount(scope -> {
                scope.onDispose(() -> assertThrows(IllegalStateException.class,
                    () -> parent.mount(ignored -> Ui.text("late"))));
                return Ui.text("first");
            });
            runtime.root().remove(parent);
            assertEquals(1, parent.children().size());
        }
    }

    @Test
    void detachesTheRootTreeOnCloseAndAfterPartialMountFailure() {
        UiNode root = Ui.column(Ui.text("mounted"));
        UiRuntime runtime = new UiRuntime(scope -> root, new RecordingHost(), 60, 20);
        runtime.close();
        assertNull(root.runtime);
        assertNull(root.children().get(0).runtime);

        UiNode child = Ui.text("already mounted");
        IllegalStateException failure = assertThrows(IllegalStateException.class, () -> new UiRuntime(scope ->
            Ui.column(child, Ui.custom().bind(scope.state(false), value -> {
                throw new IllegalStateException("binding failed");
            })), new RecordingHost(), 60, 20));
        assertEquals("binding failed", failure.getMessage());
        assertNull(child.runtime);
    }

    @Test
    void disabledControlsAndFailedPaintNeverConsumeStaleInput() {
        AtomicInteger clicks = new AtomicInteger();
        Button disabled = Ui.button("off").disabled(true).onClick(clicks::incrementAndGet)
            .style(s -> s.backgroundColor(0xff112233));
        UiRuntime runtime = new UiRuntime(scope -> disabled, new RecordingHost(), 40, 20);
        RecordingCanvas canvas = new RecordingCanvas();
        runtime.render(canvas, 0, 0);
        assertFalse(runtime.mouseDown(1, 1, 0));
        assertFalse(runtime.keyDown(UiKey.TAB, 0));
        assertFalse(runtime.keyDown(UiKey.ENTER, 0));

        assertThrows(IllegalStateException.class, () -> runtime.render(new RecordingCanvas() {
            @Override public void fillRect(int l, int t, int r, int b, int color) {
                throw new IllegalStateException("synthetic paint failure");
            }
        }, 0, 0));
        assertFalse(runtime.mouseDown(1, 1, 0), "failed paint invalidates hit-test snapshot");
        assertEquals(0, clicks.get());
        assertEquals(0, canvas.clipDepth);
        runtime.close();
    }

    @Test
    void textMetricInvalidationAndThreadConfinementAreExplicit() throws Exception {
        RecordingHost host = new RecordingHost();
        UiRuntime runtime = new UiRuntime(scope -> Ui.text("size"), host, 80, 20);
        RecordingCanvas canvas = new RecordingCanvas();
        runtime.render(canvas, 0, 0);
        int measures = host.measurements.get();
        host.characterWidth = 9;
        runtime.invalidateTextMetrics();
        runtime.render(canvas, 0, 0);
        assertTrue(host.measurements.get() > measures);

        AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread otherThread = new Thread(() -> {
            try {
                runtime.keyDown(UiKey.TAB, 0);
            } catch (Throwable ex) {
                failure.set(ex);
            }
        });
        otherThread.start();
        otherThread.join();
        assertInstanceOf(IllegalStateException.class, failure.get());
        runtime.close();
    }

    @Test
    void firstFrameInputWorksWithoutPriorRender() {
        AtomicInteger clicks = new AtomicInteger();
        UiRuntime runtime = new UiRuntime(
            scope -> Ui.button("Immediate").onClick(clicks::incrementAndGet),
            new RecordingHost(),
            80,
            24
        );
        assertTrue(runtime.mouseDown(4, 4, 0));
        assertTrue(runtime.mouseUp(4, 4, 0));
        assertEquals(1, clicks.get());
        runtime.close();
    }

    @Test
    void customNodeSupportsMeasurePaintLayoutBridgeAndInput() {
        AtomicReference<UiRect> syncedWidgetBounds = new AtomicReference<>();
        AtomicInteger customPaints = new AtomicInteger();
        AtomicInteger customDrags = new AtomicInteger();
        AtomicInteger typedCodePoint = new AtomicInteger();

        CustomNode widgetHost = Ui.custom(
                input -> new Size(input.resolvedWidthOr(40), 22),
                ctx -> {
                    customPaints.incrementAndGet();
                    ctx.canvas().fillRect(ctx.bounds().left(), ctx.bounds().top(),
                        ctx.bounds().right(), ctx.bounds().bottom(), 0xFF112233);
                }
            )
            .focusable(true)
            .onLayout(node -> syncedWidgetBounds.set(node.bounds()))
            .onInput(new CustomInputHandler() {
                @Override public boolean onMouseDown(UiNode node, double x, double y, int button) {
                    return button == 1;
                }
                @Override public boolean onMouseDrag(UiNode node, double x, double y, int button, double dx, double dy) {
                    customDrags.incrementAndGet();
                    return true;
                }
                @Override public boolean onCharTyped(UiNode node, int codePoint) {
                    typedCodePoint.set(codePoint);
                    return true;
                }
            });

        UiRuntime runtime = new UiRuntime(
            scope -> Ui.column(widgetHost).style(s -> s.padding(10).fillWidth()),
            new RecordingHost(),
            120,
            60
        );
        assertEquals(new UiRect(10, 10, 110, 32), syncedWidgetBounds.get());
        assertEquals(syncedWidgetBounds.get(), widgetHost.bounds());

        RecordingCanvas canvas = new RecordingCanvas();
        runtime.render(canvas, 0, 0);
        assertEquals(1, customPaints.get());
        assertTrue(canvas.fillColors.contains(0xFF112233));

        assertTrue(runtime.mouseDown(15, 15, 1));
        assertTrue(runtime.mouseDrag(20, 15, 1, 5, 0));
        assertEquals(1, customDrags.get());
        assertTrue(runtime.mouseUp(20, 15, 1));
        assertTrue(runtime.charTyped('z'));
        assertEquals('z', typedCodePoint.get());
        runtime.close();
    }

    @Test
    void themeCustomButtonPainterAndUiStylePassthroughWork() {
        AtomicInteger themedPaints = new AtomicInteger();
        UiTheme customTheme = UiTheme.builder()
            .buttonBackground(0xFF101010)
            .buttonHoverBackground(0xFF202020)
            .focusOutlineColor(0xFFABCDEF)
            .surfacePainter("button", ctx -> {
                themedPaints.incrementAndGet();
                ctx.canvas().fillRect(ctx.visibleBounds().left(), ctx.visibleBounds().top(),
                    ctx.visibleBounds().right(), ctx.visibleBounds().bottom(),
                    ctx.hovered() ? ctx.theme().buttonHoverBackground() : ctx.theme().buttonBackground());
            })
            .build();
        RecordingHost host = new RecordingHost() {
            @Override public UiTheme theme() { return customTheme; }
        };

        Button btn = Ui.button("Styled").style(s -> s.grow(1).margin(4));
        UiRuntime runtime = new UiRuntime(
            scope -> Ui.row(btn).style(s -> s.fill().alignItems(Align.CENTER).justifyContent(Justify.CENTER)),
            host,
            100,
            40
        );
        assertEquals(92, btn.bounds().width());
        RecordingCanvas canvas = new RecordingCanvas();
        runtime.render(canvas, 50, 20);
        assertEquals(1, themedPaints.get());
        assertEquals(0xFF202020, canvas.fillColors.get(0));

        canvas.clearPaint();
        assertTrue(runtime.keyDown(UiKey.TAB));
        runtime.render(canvas, -1, -1);
        assertEquals(2, themedPaints.get());
        assertEquals(0xFF101010, canvas.fillColors.get(0));
        assertTrue(canvas.fillColors.contains(customTheme.focusOutlineColor()));
        assertEquals(List.of("Styled"), canvas.texts);
        runtime.close();
    }

    @Test
    void multilineAndRichTextWrapAndRenderSpans() {
        RecordingHost host = new RecordingHost(); // 6px per char, 8px height
        TextNode wrapped = Ui.multilineText("hello world again");
        RichText rich = RichText.builder()
            .append("Red", 0xFFFF0000)
            .append("Blue", 0xFF0000FF)
            .build();
        TextNode richNode = Ui.richText(rich);

        UiRuntime runtime = new UiRuntime(
            scope -> Ui.column(wrapped, richNode).style(s -> s.width(42)),
            host,
            42,
            100
        );
        // "hello" (30px), "world" (30px), "again" (30px) -> 3 lines * 8px = 24px
        assertEquals(24, wrapped.bounds().height());
        RecordingCanvas canvas = new RecordingCanvas();
        runtime.render(canvas, 0, 0);
        assertTrue(canvas.texts.containsAll(List.of("hello", "world", "again", "Red", "Blue")));
        assertTrue(canvas.textColors.contains(0xFFFF0000));
        assertTrue(canvas.textColors.contains(0xFF0000FF));
        runtime.close();
    }

    @Test
    void dynamicTreeAndReactiveBindingsCleanUpObservers() {
        AtomicReference<State<List<String>>> itemsRef = new AtomicReference<>();
        AtomicReference<State<Boolean>> visibleRef = new AtomicReference<>();
        AtomicReference<State<Boolean>> disabledRef = new AtomicReference<>();
        AtomicInteger detachedObserverCalls = new AtomicInteger();
        AtomicReference<State<Integer>> counterRef = new AtomicReference<>();
        AtomicReference<Button> actionRef = new AtomicReference<>();

        UiRuntime runtime = new UiRuntime(scope -> {
            State<List<String>> items = scope.state(List.of("A", "B"));
            State<Boolean> shown = scope.state(true);
            State<Boolean> off = scope.state(false);
            State<Integer> counter = scope.state(0);
            itemsRef.set(items);
            visibleRef.set(shown);
            disabledRef.set(off);
            counterRef.set(counter);

            Button action = Ui.button("Run").disabled(off).visible(shown);
            actionRef.set(action);

            return Ui.column(
                action,
                Ui.list(items, item -> Ui.text(item).bind(counter, v -> detachedObserverCalls.incrementAndGet()))
            );
        }, new RecordingHost(), 120, 100);

        assertEquals(2, detachedObserverCalls.get(), "initial mount attached 2 item observers");
        counterRef.get().set(1);
        assertEquals(4, detachedObserverCalls.get());

        // Replace list with 1 item: old 2 items must unbind so counter updates only fire once
        itemsRef.get().set(List.of("Only"));
        int before = detachedObserverCalls.get();
        counterRef.get().set(2);
        assertEquals(before + 1, detachedObserverCalls.get(), "detached children unsubscribed observers");

        // Reactive disabled & visible bindings
        disabledRef.get().set(true);
        assertTrue(actionRef.get().disabled());
        visibleRef.get().set(false);
        assertFalse(actionRef.get().visible());
        RecordingCanvas canvas = new RecordingCanvas();
        runtime.render(canvas, 0, 0);
        assertTrue(actionRef.get().visibleBounds().isEmpty());
        visibleRef.get().set(true);
        runtime.render(canvas, 0, 0);
        assertFalse(actionRef.get().visibleBounds().isEmpty());
        runtime.close();
    }

    @Test
    void scrollViewScrollsWithoutSquishingOrRelayoutAndUpdatesHitTesting() {
        RecordingHost host = new RecordingHost();
        AtomicInteger clickedItem = new AtomicInteger(-1);
        AtomicReference<ScrollView> scrollRef = new AtomicReference<>();

        UiRuntime runtime = new UiRuntime(scope -> {
            UiNode[] items = new UiNode[6];
            for (int i = 0; i < 6; i++) {
                int idx = i;
                items[i] = Ui.button("Item " + i)
                    .onClick(() -> clickedItem.set(idx))
                    .style(s -> s.height(20));
            }
            ScrollView scroll = Ui.scroll(items).style(s -> s.size(100, 40));
            scrollRef.set(scroll);
            return scroll;
        }, host, 100, 40);

        ScrollView scroll = scrollRef.get();
        assertEquals(120, scroll.contentHeight(), "children keep full 6*20=120px height without squishing");
        assertEquals(80f, scroll.maxScrollY());
        int measuresBeforeScroll = host.measurements.get();

        // Scroll down by 2 wheel ticks (40px -> reveals Item 2 at top)
        assertTrue(runtime.mouseScroll(10, 10, 0, -2.0));
        assertEquals(40f, scroll.scrollY());

        RecordingCanvas canvas = new RecordingCanvas();
        runtime.render(canvas, 10, 10);
        assertEquals(measuresBeforeScroll, host.measurements.get(), "scrolling did not recompute layout");

        assertTrue(runtime.mouseDown(10, 5, 0));
        assertTrue(runtime.mouseUp(10, 5, 0));
        assertEquals(2, clickedItem.get(), "hit testing reflects scrolled item bounds");
        runtime.close();
    }

    @Test
    void checkboxSliderAndTextFieldHandleEventsAndTwoWayState() {
        AtomicReference<State<Boolean>> checkedState = new AtomicReference<>();
        AtomicReference<State<Double>> sliderState = new AtomicReference<>();
        AtomicReference<State<String>> textState = new AtomicReference<>();
        AtomicReference<String> submitted = new AtomicReference<>();
        AtomicReference<Checkbox> cbRef = new AtomicReference<>();
        AtomicReference<Slider> sliderRef = new AtomicReference<>();
        AtomicReference<TextField> fieldRef = new AtomicReference<>();

        UiRuntime runtime = new UiRuntime(scope -> {
            State<Boolean> cbVal = scope.state(false);
            State<Double> sVal = scope.state(0.0);
            State<String> tVal = scope.state("");
            checkedState.set(cbVal);
            sliderState.set(sVal);
            textState.set(tVal);

            Checkbox cb = Ui.checkbox("Enable", cbVal);
            Slider slider = Ui.slider(0, 100, sVal).step(10).style(s -> s.width(108));
            TextField field = Ui.textField(tVal).placeholder("Name").maxLength(10).onSubmit(submitted::set);
            cbRef.set(cb);
            sliderRef.set(slider);
            fieldRef.set(field);

            return Ui.column(cb, slider, field).style(s -> s.gap(4));
        }, new RecordingHost(), 160, 100);

        // Checkbox click
        UiRect cbBounds = cbRef.get().bounds();
        assertTrue(runtime.mouseDown(cbBounds.left() + 4, cbBounds.top() + 4, 0));
        assertTrue(runtime.mouseUp(cbBounds.left() + 4, cbBounds.top() + 4, 0));
        assertTrue(checkedState.get().get());

        // Slider click + drag + keyboard
        UiRect slBounds = sliderRef.get().bounds();
        assertTrue(runtime.mouseDown(slBounds.left() + 54, slBounds.top() + 5, 0));
        assertEquals(50.0, sliderState.get().get());
        assertTrue(runtime.mouseDrag(slBounds.left() + 104, slBounds.top() + 5, 0, 50, 0));
        assertEquals(100.0, sliderState.get().get());
        assertTrue(runtime.mouseUp(slBounds.left() + 104, slBounds.top() + 5, 0));
        assertTrue(runtime.keyDown(UiKey.LEFT, 0));
        assertEquals(90.0, sliderState.get().get());

        // TextField typing, backspace, cursor, submit
        UiRect tfBounds = fieldRef.get().bounds();
        assertTrue(runtime.mouseDown(tfBounds.left() + 4, tfBounds.top() + 4, 0));
        assertTrue(runtime.mouseUp(tfBounds.left() + 4, tfBounds.top() + 4, 0));
        assertTrue(runtime.charTyped('H'));
        assertTrue(runtime.charTyped('i'));
        assertTrue(runtime.charTyped('!'));
        assertEquals("Hi!", textState.get().get());
        assertTrue(runtime.keyDown(UiKey.BACKSPACE, 0));
        assertEquals("Hi", textState.get().get());
        assertTrue(runtime.keyDown(UiKey.ENTER, 0));
        assertEquals("Hi", submitted.get());

        RecordingCanvas canvas = new RecordingCanvas();
        runtime.render(canvas, 0, 0);
        assertTrue(canvas.texts.contains("Hi"));
        assertEquals(0, canvas.clipDepth);
        runtime.close();
    }

    private static class RecordingHost implements UiHost {
        final AtomicInteger measurements = new AtomicInteger();
        int characterWidth = 6;

        @Override public TextMeasurer textMeasurer() {
            return text -> {
                measurements.incrementAndGet();
                return new Size(text.length() * characterWidth, 8);
            };
        }
    }

    private static class RecordingCanvas implements PaintCanvas {
        final List<String> texts = new ArrayList<>();
        final List<Clip> clips = new ArrayList<>();
        final List<Clip> fills = new ArrayList<>();
        final List<Integer> fillColors = new ArrayList<>();
        final List<Integer> textColors = new ArrayList<>();
        int clipDepth;

        @Override public void fillRect(int left, int top, int right, int bottom, int argb) {
            fills.add(new Clip(left, top, right, bottom));
            fillColors.add(argb);
        }
        @Override public void drawText(String text, int x, int y, int argb, boolean shadow) {
            texts.add(text);
            textColors.add(argb);
        }
        @Override public void pushClip(int left, int top, int right, int bottom) {
            clips.add(new Clip(left, top, right, bottom));
            clipDepth++;
        }
        @Override public void popClip() { clipDepth--; }

        void clearPaint() {
            texts.clear();
            clips.clear();
            fills.clear();
            fillColors.clear();
            textColors.clear();
        }
    }

    private record Clip(int left, int top, int right, int bottom) { }
}
