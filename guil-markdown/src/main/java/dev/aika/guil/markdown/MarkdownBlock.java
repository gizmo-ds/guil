package dev.aika.guil.markdown;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/** One block of a document. Quotes and list items contain their own blocks. */
public sealed interface MarkdownBlock {
    record Heading(int level, List<MarkdownInline> content) implements MarkdownBlock {
        public Heading {
            if (level < 1 || level > 6) throw new IllegalArgumentException("Heading level must be 1 to 6");
            content = List.copyOf(content);
        }
    }

    record Paragraph(List<MarkdownInline> content) implements MarkdownBlock {
        public Paragraph { content = List.copyOf(content); }
    }

    record Divider() implements MarkdownBlock { }

    /** The first row is the header. All rows share the same column count and alignments. */
    record Table(List<Table.Alignment> alignments, List<List<Paragraph>> rows) implements MarkdownBlock {
        /** Column alignment declared by the separator. NONE means neither end has a colon. */
        public enum Alignment { NONE, LEFT, CENTER, RIGHT }

        public Table {
            alignments = List.copyOf(alignments);
            rows = rows.stream().map(List::copyOf).toList();
            if (alignments.isEmpty() || rows.isEmpty()) throw new IllegalArgumentException("Missing table header");
            for (var row : rows) {
                if (row.size() != alignments.size()) throw new IllegalArgumentException("Wrong table row width");
            }
        }
    }

    record Quote(MarkdownDocument body) implements MarkdownBlock {
        public Quote { Objects.requireNonNull(body); }
    }

    /** A null start denotes a bullet list. Tasks map zero-based item indices to checked states. */
    record ListBlock(Integer start, List<MarkdownDocument> items, Map<Integer, Boolean> tasks) implements MarkdownBlock {
        public ListBlock(Integer start, List<MarkdownDocument> items) { this(start, items, Map.of()); }

        public ListBlock {
            items = List.copyOf(items);
            tasks = Map.copyOf(tasks);
            for (int index : tasks.keySet()) Objects.checkIndex(index, items.size());
        }
    }

    /** The info string follows the opening fence. Code uses LF line separators. */
    record CodeBlock(String info, String code) implements MarkdownBlock {
        public CodeBlock {
            Objects.requireNonNull(info);
            Objects.requireNonNull(code);
        }
    }

    record Image(String alt, String target) implements MarkdownBlock {
        public Image {
            Objects.requireNonNull(alt);
            Objects.requireNonNull(target);
        }
    }
}
