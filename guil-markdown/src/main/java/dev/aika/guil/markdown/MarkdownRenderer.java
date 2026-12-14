package dev.aika.guil.markdown;

import dev.aika.guil.ui.RichText;
import dev.aika.guil.ui.TextSpan;
import dev.aika.guil.ui.Ui;
import dev.aika.guil.ui.UiNode;

import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;

import static dev.aika.guil.markdown.MarkdownBlock.*;
import static dev.aika.guil.markdown.MarkdownInline.*;

/** Builds a fresh node tree on each render. Links are styled and images display their alt text. */
public class MarkdownRenderer {
    public static final MarkdownRenderer DEFAULT = new MarkdownRenderer(MarkdownTheme.DEFAULT);
    private final MarkdownTheme theme;

    public MarkdownRenderer(MarkdownTheme theme) { this.theme = Objects.requireNonNull(theme); }

    public UiNode render(String source) { return render(Markdown.parse(source)); }

    public UiNode render(MarkdownDocument document) {
        UiNode[] children = document.blocks().stream().map(this::renderBlock).toArray(UiNode[]::new);
        return Ui.column(children).style(s -> s.gap(theme.blockGap()).minWidth(0).fillWidth());
    }

    /** Override to supply host-specific blocks, including resource images. */
    protected UiNode renderBlock(MarkdownBlock block) {
        if (block instanceof Paragraph p) return renderText(p.content(), 0);
        if (block instanceof Heading h) {
            return renderText(h.content(), h.level()).style(s -> s.paddingTop(6 - h.level()));
        }
        if (block instanceof Divider) return Ui.divider();
        if (block instanceof Image image) return Ui.multilineText(image.alt());
        if (block instanceof Quote quote) {
            return render(quote.body()).style(s -> s.border(0, 0, 0, 2).borderColor(theme.quoteBarColor()).paddingLeft(5));
        }
        if (block instanceof CodeBlock code) {
            String[] lines = code.code().split("\n", -1);
            UiNode[] rows = new UiNode[lines.length];
            for (int i = 0; i < lines.length; i++) rows[i] = Ui.text(lines[i]);
            UiNode body = Ui.column(rows).style(s -> s.flexShrink(0).padding(5).textColor(theme.codeColor()));
            return Ui.scrollHorizontal(body).style(s -> s.minWidth(0).backgroundColor(theme.codeBackground()));
        }
        ListBlock list = (ListBlock) block;
        UiNode[] rows = new UiNode[list.items().size()];
        for (int i = 0; i < rows.length; i++) {
            String marker = list.start() == null ? "•" : (list.start() + i) + ".";
            UiNode label = Ui.text(marker).style(s -> s.flexShrink(0));
            UiNode body = render(list.items().get(i)).style(s -> s.flexGrow(1).flexBasis(0));
            rows[i] = Ui.row(label, body).style(s -> s.gap(4).minWidth(0));
        }
        return Ui.column(rows).style(s -> s.gap(theme.blockGap() / 2).minWidth(0));
    }

    /** Heading level zero denotes an ordinary paragraph. */
    protected UiNode renderText(List<MarkdownInline> content, int headingLevel) {
        RichText.Builder text = RichText.builder();
        forEachSpan(content, headingLevel, (span, target) -> text.append(span));
        return Ui.richText(text.build()).wrap(true).scale(textScale(headingLevel));
    }

    protected final double textScale(int headingLevel) {
        return headingLevel == 0 ? 1 : 1 + (theme.headingScale() - 1) * ((6 - headingLevel) / 5.0);
    }

    /** Visits styled runs in reading order. The target is null outside a link. */
    protected final void forEachSpan(List<MarkdownInline> content, int headingLevel, BiConsumer<TextSpan, String> out) {
        TextSpan base = TextSpan.of("");
        if (headingLevel > 0) base = base.withBold(true).withColor(theme.headingColor());
        append(out, content, base, null);
    }

    private void append(BiConsumer<TextSpan, String> out, List<MarkdownInline> content, TextSpan style, String target) {
        for (MarkdownInline inline : content) {
            if (inline instanceof Styled styled) {
                append(out, styled.content(), switch (styled.style()) {
                    case STRONG -> style.withBold(true);
                    case EMPHASIS -> style.withItalic(true);
                    case STRIKETHROUGH -> style.withStrikethrough(true);
                }, target);
            } else if (inline instanceof Link link) {
                append(out, link.label(), style.withUnderline(true).withColor(theme.linkColor()), link.target());
            } else {
                String value = inline instanceof Code code ? code.text() : ((Text) inline).text();
                Integer color = inline instanceof Code ? Integer.valueOf(theme.codeColor()) : style.color();
                out.accept(new TextSpan(value, color, style.bold(), style.italic(), style.underline(), style.strikethrough()), target);
            }
        }
    }
}
