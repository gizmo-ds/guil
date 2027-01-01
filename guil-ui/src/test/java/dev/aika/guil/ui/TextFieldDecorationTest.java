package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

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

    private static final class Canvas implements PaintCanvas {
        final Map<String, Integer> x = new HashMap<>();
        @Override public void drawText(String text, int x, int y, int argb, boolean shadow) { this.x.put(text, x); }
        @Override public void fillRect(int left, int top, int right, int bottom, int argb) { }
        @Override public void pushClip(int left, int top, int right, int bottom) { }
        @Override public void popClip() { }
    }
}
