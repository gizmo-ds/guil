package dev.aika.guil.ui;

import dev.aika.guil.Direction;
import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static dev.aika.guil.ui.KeyModifiers.CONTROL;
import static org.junit.jupiter.api.Assertions.*;

class TextFieldDecorationTest {
    private static final UiHost HOST = () -> text -> new Size(text.length() * 6, 10);

    @Test
    void affixesStayFixedWhileOnlyTheValueIsSelectedCopiedAndScrolled() {
        Canvas canvas = new Canvas();
        TextField field = Ui.textField().prefix(RichText.plain("USD")).suffix("kg")
            .placeholder("Amount").style(s -> s.size(96, 20));
        try (UiRuntime runtime = new UiRuntime(scope -> field, HOST, 96, 20)) {
            runtime.render(canvas, 0, 0);
            int start = canvas.x.get("Amount");
            int end = canvas.x.get("kg");
            assertTrue(canvas.x.get("USD") + 18 <= start);
            assertTrue(start + 36 <= end);
            field.text("12345");
            runtime.render(canvas, 0, 0);
            assertEquals(start, canvas.x.get("12345"));
            runtime.mouseDown(start + 12, 5, 0);
            runtime.mouseUp(start + 12, 5, 0);
            assertEquals(2, field.cursor());
            runtime.keyDown(UiKey.A, CONTROL);
            runtime.keyDown(UiKey.C, CONTROL);
            assertEquals("12345", runtime.clipboardText());

            field.text("12345678901234567890");
            runtime.keyDown(UiKey.END);
            canvas.x.clear();
            runtime.render(canvas, 0, 0);
            assertEquals(0, canvas.x.get("USD"));
            assertEquals(end, canvas.x.get("kg"));
            runtime.mouseDown(end - 1, 5, 0);
            assertEquals(field.text().length(), field.cursor());
        }
    }

    @Test
    void naturalWidthTracksHostContentAndClearSlotWithoutAddingLayoutChildren() {
        Canvas canvas = new Canvas();
        var painted = new AtomicReference<UiRect>();
        HostText unit = new HostText() {
            @Override public Size measure(float maxWidth, boolean wrap) { return new Size(20, 10); }
            @Override public void paint(PaintContext context, UiRect bounds, boolean wrap, TextHorizontalAlign align) {
                painted.set(bounds);
            }
        };
        TextField field = Ui.textField().text("123").styleSheet(GcssStyleSheet.parse(
            "input::part(clear) { width: 16px; height: 12px; }"));
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.row(field), HOST, 240, 24)) {
            int plain = field.bounds().width();
            field.prefix("$").suffix(unit).clearable(true);
            runtime.render(canvas, 0, 0);
            assertTrue(field.children().isEmpty());
            assertTrue(field.bounds().width() >= plain + 6 + 20 + 16);
            assertEquals(20, painted.get().width());
            field.prefix("").suffix("").clearable(false);
            runtime.layout();
            assertEquals(plain, field.bounds().width());
        }
    }

    @Test
    void iconOnlyPrefixMirrorsWithSuffixAndClearInRtl() {
        Canvas canvas = new Canvas();
        for (Direction direction : List.of(Direction.LTR, Direction.RTL)) {
            var prefix = new AtomicReference<UiRect>();
            var clear = new AtomicReference<UiRect>();
            TextField field = Ui.textField().text("x").suffix("!").clearable(true)
                .style(s -> s.size(100, 20).direction(direction))
                .styleSheet(GcssStyleSheet.parse("input::part(prefix) { width: 12px; height: 8px; }"))
                .partPainter("prefix", ctx -> prefix.set(ctx.bounds()))
                .partPainter("clear", ctx -> clear.set(ctx.bounds()));
            try (UiRuntime runtime = new UiRuntime(scope -> field, HOST, 100, 20)) {
                runtime.render(canvas, 0, 0);
                assertEquals(12, prefix.get().width());
                assertEquals(8, prefix.get().height());
                if (direction == Direction.LTR) {
                    assertTrue(prefix.get().right() <= canvas.x.get("x"));
                    assertTrue(clear.get().right() <= canvas.x.get("!"));
                } else {
                    assertTrue(prefix.get().left() >= canvas.x.get("x") + 6);
                    assertTrue(clear.get().left() >= canvas.x.get("!") + 6);
                }
                int x = clear.get().left() + 1;
                runtime.mouseDown(x, 10, 0);
                runtime.mouseUp(x, 10, 0);
                assertEquals("", field.text());
            }
        }
    }

    @Test
    void clearIsOneUndoableEditAndOnlyInteractiveForEditableNonemptyText() {
        var state = new AtomicReference<State<String>>();
        var changes = new ArrayList<String>();
        var clear = new AtomicReference<UiRect>();
        Canvas canvas = new Canvas();
        TextField field = Ui.textField().clearable(true).validator(s -> !s.isEmpty()).onChange(changes::add)
            .style(s -> s.size(100, 20)).partPainter("clear", ctx -> clear.set(ctx.bounds()));
        try (UiRuntime runtime = new UiRuntime(scope -> {
            state.set(scope.state(" "));
            return field.text(state.get());
        }, HOST, 100, 20)) {
            runtime.render(canvas, 0, 0);
            int x = clear.get().left() + 1;
            assertEquals(CursorShape.POINTER, runtime.cursorAt(x, 10));
            runtime.mouseMove(x, 10);
            assertTrue(field.partHandle("clear").hovered());
            runtime.mouseDown(x, 10, 0);
            assertEquals(" ", field.text());
            runtime.mouseUp(x, 10, 0);
            assertSame(field, runtime.focused());
            assertEquals("", state.get().get());
            assertFalse(field.valid());
            clear.set(null);
            runtime.render(canvas, x, 10);
            assertNull(clear.get());
            assertEquals(CursorShape.TEXT, runtime.cursorAt(x, 10));
            runtime.keyDown(UiKey.Z, CONTROL);
            assertEquals(" ", state.get().get());
            assertTrue(field.valid());
            runtime.keyDown(UiKey.Y, CONTROL);
            assertEquals(List.of("", " ", ""), changes);

            state.get().set("keep");
            field.readOnly(true);
            runtime.render(canvas, x, 10);
            assertNull(clear.get());
            runtime.mouseDown(x, 10, 0);
            runtime.mouseUp(x, 10, 0);
            assertEquals("keep", field.text());
            field.readOnly(false).disabled(true);
            runtime.render(canvas, x, 10);
            assertNull(clear.get());
            field.disabled(false);
            runtime.render(canvas, x, 10);
            assertNotNull(clear.get());
        }
    }

    @Test
    void onlyClearPressesConsumeTheFieldsRegularClick() {
        var clicks = new ArrayList<String>();
        var clear = new AtomicReference<UiRect>();
        TextField field = Ui.textField().text("value").style(s -> s.size(100, 20));
        field.onClick(() -> clicks.add(field.text()));
        try (UiRuntime runtime = new UiRuntime(scope -> field, HOST, 100, 20)) {
            runtime.mouseDown(5, 10, 0);
            runtime.mouseUp(5, 10, 0);
            field.clearable(true).partPainter("clear", ctx -> clear.set(ctx.bounds()));
            runtime.render(new Canvas(), 0, 0);
            runtime.mouseDown(5, 10, 0);
            runtime.mouseUp(5, 10, 0);
            int x = clear.get().left() + 1;
            runtime.mouseDown(x, 10, 0);
            runtime.mouseUp(x, 10, 0);
            assertEquals("", field.text());
            assertEquals(List.of("value", "value"), clicks);
        }
    }

    @Test
    void crossingClearDuringSelectionOrCancellingItsPressNeverClears() {
        var clear = new AtomicReference<UiRect>();
        TextField field = Ui.textField().text("abc").clearable(true).style(s -> s.size(100, 20))
            .partPainter("clear", ctx -> clear.set(ctx.bounds()));
        try (UiRuntime runtime = new UiRuntime(scope -> field, HOST, 100, 20)) {
            runtime.render(new Canvas(), 0, 0);
            int x = clear.get().left() + 1;
            runtime.mouseDown(0, 10, 0);
            runtime.mouseDrag(x, 10, 0, x, 0);
            runtime.mouseUp(x, 10, 0);
            runtime.keyDown(UiKey.C, CONTROL);
            assertEquals("abc", runtime.clipboardText());
            runtime.mouseDown(x, 10, 0);
            runtime.mouseDrag(1, 10, 0, 1 - x, 0);
            runtime.mouseUp(1, 10, 0);
            assertEquals(3, field.cursor());
            runtime.mouseDown(x, 10, 0);
            runtime.cancelPointerCapture();
            runtime.mouseUp(x, 10, 0);
            assertEquals("abc", field.text());
        }
    }

    private static final class Canvas implements PaintCanvas {
        final Map<String, Integer> x = new HashMap<>();
        @Override public void drawText(String text, int x, int y, int argb, boolean shadow) { this.x.put(text, x); }
        @Override public void fillRect(int left, int top, int right, int bottom, int argb) { }
        @Override public void pushClip(int left, int top, int right, int bottom) { }
        @Override public void popClip() { }
    }
}
