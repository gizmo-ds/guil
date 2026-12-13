package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class RuntimeHostApiTest {
    private static final UiHost HOST = () -> text -> new Size(text.length() * 6, 8);

    @Test
    void mountedTracksRuntimeOwnershipRegardlessOfVisibilityOrInputEligibility() {
        Button disabled = Ui.button("disabled").disabled(true);
        UiNode hidden = Ui.text("hidden");
        hidden.visible(false);
        UiNode root = Ui.column(disabled, hidden);
        UiRuntime runtime = new UiRuntime(scope -> root, HOST, 300, 200);
        try (runtime; UiRuntime other = new UiRuntime(scope -> Ui.text("other"), HOST, 300, 200)) {
            assertFalse(runtime.isMounted(null));
            assertFalse(other.isMounted(root));
            assertTrue(runtime.isMounted(disabled));
            assertTrue(runtime.isMounted(hidden));

            UiNode tip = Ui.text("tip");
            assertFalse(runtime.isMounted(tip));
            try (UiOverlay tooltip = runtime.showTooltip(tip, 10, 10)) {
                assertTrue(runtime.isMounted(tip));
            }
            assertFalse(runtime.isMounted(tip));
            Button action = Ui.button("action");
            try (UiOverlay modal = runtime.showModal(Ui.column(action), 20, 20)) {
                assertTrue(runtime.isMounted(root));
                assertTrue(runtime.isMounted(modal.root()));
                assertTrue(runtime.isMounted(action));
            }
            assertFalse(runtime.isMounted(action));
        }
        assertFalse(runtime.isMounted(root));
        assertFalse(runtime.isMounted(hidden));
    }

    @Test
    void viewportTranslationMovesDrawingAndInputWithoutRelayout() {
        AtomicInteger measurements = new AtomicInteger();
        AtomicInteger clicks = new AtomicInteger();
        AtomicReference<UiRect> painted = new AtomicReference<>();
        CustomNode marker = Ui.custom(context -> painted.set(context.bounds())).style(s -> s.size(20, 10));
        Button button = Ui.button("action").style(s -> s.size(50, 20)).onClick(clicks::incrementAndGet);
        UiHost host = () -> text -> {
            measurements.incrementAndGet();
            return new Size(text.length() * 6, 8);
        };
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.column(button, marker), host, 10, 20, 300, 200)) {
            Canvas canvas = new Canvas();
            runtime.render(canvas);
            int before = measurements.get();
            assertTrue(runtime.mouseDown(12, 22, 0));

            runtime.setViewport(100, 50, 300, 200);
            runtime.render(canvas);
            assertEquals(new UiRect(100, 50, 400, 250), runtime.viewport());
            assertEquals(new UiRect(100, 70, 120, 80), painted.get());
            assertEquals(before, measurements.get());
            assertEquals(0, canvas.clips);
            assertFalse(runtime.capturesPointerAt(12, 22));
            assertTrue(runtime.mouseUp(102, 52, 0));
            assertEquals(1, clicks.get());

            assertTrue(runtime.mouseDown(102, 52, 0));
            runtime.resize(280, 200);
            assertFalse(runtime.mouseUp(102, 52, 0));
            assertEquals(new UiRect(100, 50, 380, 250), runtime.viewport());
        }
    }

    @Test
    void aimQueriesDistinguishGeometricHitsFromPointerCapture() {
        TextField field = Ui.textField();
        UiNode root = Ui.column(field).style(s -> s.size(200, 100));
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 100, 50, 300, 200)) {
            assertSame(root, runtime.hitTest(190, 130));
            assertFalse(runtime.capturesPointerAt(190, 130));
            assertTrue(runtime.capturesPointerAt(110, 55));
            assertTrue(runtime.focus(field));
            assertSame(field, runtime.focused());
            assertFalse(runtime.focus(root));
            assertFalse(runtime.focus(Ui.textField()));

            UiNode tip = Ui.text("tip");
            try (UiOverlay overlay = runtime.showTooltip(tip, 90, 80)) {
                assertSame(tip, runtime.hitTest(191, 131));
                assertFalse(runtime.capturesPointerAt(191, 131));
            }
            try (UiOverlay overlay = runtime.showModal(Ui.button("modal"), 20, 50)) {
                assertTrue(runtime.capturesPointerAt(190, 130));
                assertFalse(runtime.focus(field));
                assertTrue(runtime.focus(overlay.root()));
            }
            assertSame(field, runtime.focused());
            assertTrue(runtime.mouseDown(110, 55, 0));
            assertTrue(runtime.focus(null));
            assertNull(runtime.focused());
            assertTrue(runtime.mouseUp(110, 55, 0), "clearing focus does not cancel capture");
        }
    }

    @Test
    void textInputCaptureFollowsFocusedEditorsIndependentlyOfModalKeyboardCapture() {
        TextField field = Ui.textField();
        TextArea area = Ui.textArea();
        UiNode root = Ui.column(field, area);
        UiRuntime runtime = new UiRuntime(scope -> root, HOST, 300, 200);
        try (runtime) {
            assertFalse(runtime.capturesTextInput());
            assertTrue(runtime.focus(field));
            assertTrue(runtime.capturesTextInput());
            assertFalse(runtime.capturesKeyboard());
            try (UiOverlay modal = runtime.showModal(Ui.button("modal"), 20, 50)) {
                assertTrue(runtime.focus(modal.root()));
                assertTrue(runtime.capturesKeyboard());
                assertFalse(runtime.capturesTextInput());
            }
            assertTrue(runtime.capturesTextInput());
            field.disabled(true);
            assertFalse(runtime.capturesTextInput());

            assertTrue(runtime.focus(area));
            assertTrue(runtime.capturesTextInput());
            assertTrue(runtime.focus(null));
            assertFalse(runtime.capturesTextInput());
            assertTrue(runtime.focus(area));
            root.remove(area);
            assertFalse(runtime.capturesTextInput());
            field.disabled(false);
            assertTrue(runtime.focus(field));
            assertTrue(runtime.capturesTextInput());
        }
        assertFalse(runtime.capturesTextInput());
    }

    @Test
    void customTextInputCaptureRequiresExplicitOptInAndNeverDispatchesCharacters() {
        boolean[] editing = {false};
        class Handler implements CustomInputHandler {
            @Override public boolean onCharTyped(UiNode node, int codePoint) {
                return fail("capture queries must not dispatch characters");
            }
        }
        CustomNode plain = Ui.custom().focusable(true).style(s -> s.size(100, 20)).onInput(new Handler());
        CustomNode editor = Ui.custom().focusable(true).style(s -> s.size(100, 20)).onInput(new Handler() {
            @Override public boolean capturesTextInput(UiNode node) {
                return editing[0];
            }
        });
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.column(plain, editor), HOST, 300, 200)) {
            assertTrue(runtime.focus(editor));
            assertFalse(runtime.capturesTextInput());
            editing[0] = true;
            assertTrue(runtime.capturesTextInput());
            assertTrue(runtime.focus(plain));
            assertFalse(runtime.capturesTextInput());
        }
    }

    @Test
    void translatedTooltipFlipsAtTheViewportEdgeAndCursorlessRenderRemovesIt() {
        long[] clock = {0};
        UiHost host = new UiHost() {
            public TextMeasurer textMeasurer() { return HOST.textMeasurer(); }
            public long nanoTime() { return clock[0]; }
        };
        AtomicReference<UiNode> tooltip = new AtomicReference<>();
        Button button = Ui.button("hover").style(s -> s.size(60, 25));
        button.tooltip(() -> {
            UiNode tip = Ui.text("tip");
            tooltip.set(tip);
            return tip;
        });
        try (UiRuntime runtime = new UiRuntime(scope -> button, host, 100, 50, 60, 25)) {
            Canvas canvas = new Canvas();
            runtime.render(canvas);
            assertNull(tooltip.get());
            runtime.render(canvas, 157, 73);
            clock[0] = 500_000_000L;
            runtime.render(canvas, 157, 73);
            assertEquals(new UiRect(142, 53, 160, 61), tooltip.get().bounds());
            runtime.render(canvas);
            assertNull(tooltip.get().runtime);
        }
    }

    @Test
    void everyOverlayCloseRouteNotifiesExactlyOnceAfterDetach() {
        AtomicInteger callbacks = new AtomicInteger();
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.column(), HOST, 100, 60)) {
            UiOverlay manual = observed(runtime.showOverlay(Ui.text("manual"), 5, 5), callbacks);
            manual.close();
            manual.close();
            assertEquals(1, callbacks.get());

            observed(runtime.showModal(Ui.text("escape"), 5, 5), callbacks);
            assertTrue(runtime.keyDown(UiKey.ESCAPE, 0));
            assertEquals(2, callbacks.get());

            observed(runtime.showModal(Ui.text("backdrop"), 5, 5).dismissOnBackdropClick(true), callbacks);
            assertTrue(runtime.mouseDown(90, 50, 0));
            assertEquals(3, callbacks.get());

            observed(runtime.showTooltip(Ui.text("runtime"), 5, 5), callbacks);
            runtime.close();
            assertEquals(4, callbacks.get());
        }
    }

    @Test
    void allPaintersReceiveTheSameFrameTime() {
        AtomicInteger ticks = new AtomicInteger();
        AtomicReference<Long> first = new AtomicReference<>();
        AtomicReference<Long> second = new AtomicReference<>();
        UiHost host = new UiHost() {
            public TextMeasurer textMeasurer() { return HOST.textMeasurer(); }
            public long nanoTime() { return ticks.incrementAndGet(); }
        };
        UiNode root = Ui.row(
            Ui.custom(context -> first.set(context.nanoTime())).style(s -> s.size(10, 10)),
            Ui.custom(context -> second.set(context.nanoTime())).style(s -> s.size(10, 10)));
        try (UiRuntime runtime = new UiRuntime(scope -> root, host, 50, 30)) {
            Canvas canvas = new Canvas();
            runtime.render(canvas);
            assertEquals(1L, first.get());
            assertEquals(first.get(), second.get());
            runtime.render(canvas);
            assertEquals(2L, first.get());
            assertEquals(first.get(), second.get());
        }
    }

    @Test
    void shadowsReachPlainTextRichSpansAndTextFieldsWithStyleInheritance() {
        UiHost host = new UiHost() {
            public TextMeasurer textMeasurer() { return HOST.textMeasurer(); }
            public UiTheme theme() { return UiTheme.builder().textShadow(true).build(); }
        };
        UiNode root = Ui.column(Ui.text("plain"), Ui.column(
            Ui.richText(RichText.builder().append(TextSpan.of("rich").withBold(true)).build()),
            Ui.textField().text("field"),
            Ui.text("override").style(style -> style.textShadow(true))
        ).style(style -> style.textShadow(false)));
        List<String> drawn = new ArrayList<>();
        Canvas canvas = new Canvas() {
            @Override public void drawText(String text, int x, int y, int argb, boolean shadow) {
                drawn.add(text + ":" + shadow);
            }

            @Override public void drawSpan(TextSpan span, int x, int y, int argb, boolean shadow) {
                drawn.add(span.text() + ":" + shadow);
            }
        };
        try (UiRuntime runtime = new UiRuntime(scope -> root, host, 120, 80)) {
            runtime.render(canvas);
            assertEquals(List.of("plain:true", "rich:false", "field:false", "override:true"), drawn);
        }
    }

    @Test
    void drawingShortcutsCallTheHostPaintersWithoutShadow() {
        TextSpan bold = TextSpan.of("bold").withBold(true);
        List<String> drawn = new ArrayList<>();
        PaintCanvas canvas = new Canvas() {
            @Override public void drawText(String text, int x, int y, int argb, boolean shadow) {
                assertFalse(shadow);
                drawn.add(text);
            }

            @Override public void drawSpan(TextSpan span, int x, int y, int fallbackArgb, boolean shadow) {
                assertFalse(shadow);
                assertSame(bold, span);
                drawn.add(span.text());
            }
        };
        canvas.drawText("plain", 1, 2, 0xFFFFFFFF);
        canvas.drawSpan(bold, 3, 4, 0xFFFFFFFF);
        assertEquals(List.of("plain", "bold"), drawn);
    }

    @Test
    void defaultSpanPainterForwardsShadowAndResolvesColors() {
        List<Integer> colors = new ArrayList<>();
        List<Boolean> shadows = new ArrayList<>();
        Canvas canvas = new Canvas() {
            @Override public void drawText(String text, int x, int y, int argb, boolean shadow) {
                colors.add(argb);
                shadows.add(shadow);
            }
        };
        canvas.drawSpan(TextSpan.colored("colored", 0xFF123456), 0, 0, 0xFFABCDEF, true);
        canvas.drawSpan(TextSpan.of("inherited"), 0, 0, 0xFFABCDEF);
        assertEquals(List.of(0xFF123456, 0xFFABCDEF), colors);
        assertEquals(List.of(true, false), shadows);
    }

    private static UiOverlay observed(UiOverlay overlay, AtomicInteger callbacks) {
        assertFalse(overlay.isClosed());
        return overlay.onClose(() -> {
            assertTrue(overlay.isClosed());
            assertNull(overlay.root().runtime);
            callbacks.incrementAndGet();
        });
    }

    private static class Canvas implements PaintCanvas {
        int clips;
        public void fillRect(int left, int top, int right, int bottom, int argb) { }
        public void drawText(String text, int x, int y, int argb, boolean shadow) { }
        public void pushClip(int left, int top, int right, int bottom) { clips++; }
        public void popClip() { }
    }
}
