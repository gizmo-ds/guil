package dev.aika.guil.markdown;

import dev.aika.guil.ui.InlineContent;
import dev.aika.guil.ui.TextSpan;

import java.util.ArrayList;
import java.util.List;

import static dev.aika.guil.markdown.MarkdownInline.*;

/** Source runs and link destinations for a single paragraph, heading or table cell. */
public final class MarkdownText {
    private final InlineContent content;
    private final int headingLevel;
    private final double scale;
    private final String[] targets;

    MarkdownText(List<MarkdownInline> source, int level, MarkdownTheme theme) {
        headingLevel = level;
        scale = level == 0 ? 1 : theme.headingScale(level);
        var builder = InlineContent.builder();
        var links = new ArrayList<String>(source.size());
        append(builder, links, source, theme, null, true);
        content = builder.build();
        targets = links.toArray(String[]::new);
    }

    public InlineContent content() { return content; }
    /** Zero outside headings. */
    public int headingLevel() { return headingLevel; }
    public double scale() { return scale; }
    /** Null outside links. Image resources and links embedded in alt text never become targets. */
    public String linkTarget(int runIndex) { return targets[runIndex]; }

    private static void append(InlineContent.Builder out, List<String> links, List<MarkdownInline> source,
                               MarkdownTheme theme, String target, boolean allowLinks) {
        for (MarkdownInline inline : source) {
            if (inline instanceof Styled styled) {
                out.open(switch (styled.style()) {
                    case STRONG -> "strong";
                    case EMPHASIS -> "em";
                    case STRIKETHROUGH -> "del";
                });
                append(out, links, styled.content(), theme, target, allowLinks);
                out.close();
            } else if (inline instanceof Link link) {
                if (allowLinks) out.open("a");
                append(out, links, link.label(), theme, allowLinks ? link.target() : target, allowLinks);
                if (allowLinks) out.close();
            } else if (inline instanceof InlineImage image) {
                append(out, links, image.alt(), theme, target, false);
            } else {
                Integer color = target == null ? null : theme.linkColor();
                if (inline instanceof Code code) {
                    if (theme.codeColor() != null) color = theme.codeColor();
                    out.open("code").append(new TextSpan(code.text(), color, false, false, false, false)).close();
                } else {
                    out.append(new TextSpan(((Text) inline).text(), color, false, false, false, false));
                }
                links.add(target);
            }
        }
    }
}
