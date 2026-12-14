package dev.aika.guil.markdown;

import dev.aika.guil.ui.UiNode;

/** Entry points for the GUIL Markdown subset. */
public final class Markdown {
    private Markdown() { }

    public static MarkdownDocument parse(String source) {
        return BlockParser.parse(source.lines().toList());
    }

    public static UiNode render(String source) { return render(parse(source)); }

    /** Creates a fresh, detached column for this document. */
    public static UiNode render(MarkdownDocument document) {
        return MarkdownRenderer.DEFAULT.render(document);
    }
}
