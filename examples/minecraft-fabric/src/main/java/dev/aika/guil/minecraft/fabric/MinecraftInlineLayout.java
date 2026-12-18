package dev.aika.guil.minecraft.fabric;

import dev.aika.guil.Size;
import dev.aika.guil.ui.HostTextLayout;
import dev.aika.guil.ui.HostTextLayoutEngine;
import dev.aika.guil.ui.PaintContext;
import dev.aika.guil.ui.ResolvedText;
import dev.aika.guil.ui.TextLayoutRequest;
import dev.aika.guil.ui.UiRect;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

/** Native demo: a single vanilla font size, vanilla wrapping and visual ordering. */
public record MinecraftInlineLayout(Font font) implements HostTextLayoutEngine {
    @Override
    public HostTextLayout layout(ResolvedText text, TextLayoutRequest request) {
        var component = Component.empty();
        for (int i = 0; i < text.runCount(); i++) {
            var run = text.run(i);
            // Use an inert style field to preserve source identity through vanilla splitting and bidi.
            var style = Style.EMPTY.withBold(run.span().bold()).withItalic(run.span().italic())
                .withInsertion(Integer.toString(run.sourceIndex()));
            component.append(Component.literal(run.text()).withStyle(style));
        }
        var lines = request.wrap() ? font.split(component, Math.max(1, (int) request.maxWidth()))
            : List.of(component.getVisualOrderText());
        List<Fragment> fragments = new ArrayList<>();
        int width = 0, y = 0;
        for (var line : lines) {
            int advance = font.width(line);
            width = Math.max(width, advance);
            int spare = Float.isFinite(request.maxWidth()) ? (int) request.maxWidth() - advance : 0;
            int x = switch (request.align()) {
                case CENTER -> Math.max(0, spare) / 2;
                case END, RIGHT -> spare;
                default -> 0;
            };
            var collector = new Collector(fragments, x, y);
            line.accept(collector::accept);
            collector.flush();
            y += font.lineHeight;
        }
        return new Layout(new Size(width, Math.max(font.lineHeight, y)), fragments);
    }

    private final class Collector {
        private final List<Fragment> fragments;
        private final int y;
        private final StringBuilder glyphs = new StringBuilder();
        private int x;
        private Style style;

        Collector(List<Fragment> fragments, int x, int y) {
            this.fragments = fragments;
            this.x = x;
            this.y = y;
        }

        boolean accept(int offset, Style next, int codePoint) {
            if (style != next) flush();
            style = next;
            glyphs.appendCodePoint(codePoint);
            return true;
        }

        void flush() {
            if (glyphs.isEmpty()) return;
            String value = glyphs.toString();
            int right = x + font.width(FormattedCharSequence.forward(value, style));
            fragments.add(new Fragment(Integer.parseInt(style.getInsertion()), value, style,
                new UiRect(x, y, right, y + font.lineHeight)));
            x = right;
            glyphs.setLength(0);
        }
    }

    private record Fragment(int index, String glyphs, Style style, UiRect bounds) { }

    private record Layout(Size size, List<Fragment> fragments) implements HostTextLayout {
        @Override
        public void paint(PaintContext context, UiRect bounds, ResolvedText text) {
            MinecraftCanvas canvas = context.canvas().unwrap(MinecraftCanvas.class);
            for (var fragment : fragments) {
                var span = text.run(fragment.index).span();
                var style = fragment.style.withUnderlined(span.underline()).withStrikethrough(span.strikethrough());
                int color = span.color() == null ? context.textColor() : span.color();
                canvas.drawText(FormattedCharSequence.forward(fragment.glyphs, style),
                    bounds.left() + fragment.bounds.left(), bounds.top() + fragment.bounds.top(), color, context.textShadow());
            }
        }

        @Override
        public int runIndexAt(float x, float y) {
            for (var fragment : fragments) if (fragment.bounds.contains(x, y)) return fragment.index;
            return -1;
        }
    }
}
