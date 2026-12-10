package dev.aika.guil.examples.fabric;

import dev.aika.guil.Size;
import dev.aika.guil.ui.HostText;
import dev.aika.guil.ui.PaintContext;
import dev.aika.guil.ui.TextHorizontalAlign;
import dev.aika.guil.ui.UiRect;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;
import java.util.Objects;

record MinecraftText(Font font, Component component) implements HostText {
    MinecraftText {
        Objects.requireNonNull(font, "font must not be null");
        Objects.requireNonNull(component, "component must not be null");
    }

    @Override
    public Size measure(float maxWidth, boolean wrap) {
        if (!wrap || !Float.isFinite(maxWidth)) return new Size(font.width(component), font.lineHeight);
        List<FormattedCharSequence> lines = font.split(component, Math.max(1, (int) maxWidth));
        int width = 0;
        for (FormattedCharSequence line : lines) width = Math.max(width, font.width(line));
        return new Size(width, Math.max(1, lines.size()) * font.lineHeight);
    }

    @Override
    public void paint(PaintContext context, UiRect content, boolean wrap, TextHorizontalAlign align) {
        DemoScreen.MinecraftCanvas canvas = context.canvas().unwrap(DemoScreen.MinecraftCanvas.class);
        if (canvas == null) return;
        List<FormattedCharSequence> lines = wrap ? font.split(component, content.width())
            : List.of(component.getVisualOrderText());
        context.canvas().pushClip(content.left(), content.top(), content.right(), content.bottom());
        try {
            int y = content.top();
            for (FormattedCharSequence line : lines) {
                if (y >= content.bottom()) break;
                int extraWidth = content.width() - font.width(line);
                int x = content.left() + switch (align) {
                    case START -> 0;
                    case CENTER -> extraWidth / 2;
                    case END -> extraWidth;
                };
                canvas.drawText(line, x, y, context.textColor(), context.textShadow());
                y += font.lineHeight;
            }
        } finally {
            context.canvas().popClip();
        }
    }
}
