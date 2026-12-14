package dev.aika.guil.markdown;

import java.util.List;

/** Immutable parsed content, reusable across themes and UI trees. */
public record MarkdownDocument(List<MarkdownBlock> blocks) {
    public MarkdownDocument { blocks = List.copyOf(blocks); }
}
