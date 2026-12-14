package dev.aika.guil.markdown;

import java.util.ArrayList;
import java.util.List;

import static dev.aika.guil.markdown.MarkdownBlock.*;

final class BlockParser {
    private static final int MAX_DEPTH = 16;
    private final List<String> lines;
    private final int depth;
    private final List<MarkdownBlock> blocks = new ArrayList<>();
    private final StringBuilder paragraph = new StringBuilder();
    private int cursor;

    private BlockParser(List<String> lines, int depth) {
        this.lines = lines;
        this.depth = depth;
    }

    static MarkdownDocument parse(List<String> lines) { return new BlockParser(lines, 0).document(); }

    private MarkdownDocument document() {
        while (cursor < lines.size()) {
            String raw = lines.get(cursor);
            String line = raw.stripLeading();
            int hashes = run(line, '#');
            int fence = Math.max(run(line, '`'), run(line, '~'));
            Marker marker = marker(raw);
            if (line.isEmpty()) {
                flush();
                cursor++;
            } else if (fence >= 3) {
                flush();
                blocks.add(code(line, fence));
            } else if (hashes > 0 && hashes <= 6 && spaceOrEnd(line, hashes)) {
                flush();
                String title = line.substring(hashes).stripTrailing();
                int end = title.length();
                while (end > 0 && title.charAt(end - 1) == '#') end--;
                if (end > 0 && Character.isWhitespace(title.charAt(end - 1))) title = title.substring(0, end);
                blocks.add(new Heading(hashes, InlineParser.parse(title.strip())));
                cursor++;
            } else if (divider(line)) {
                flush();
                blocks.add(new Divider());
                cursor++;
            } else if (depth < MAX_DEPTH && line.startsWith(">")) {
                flush();
                List<String> body = new ArrayList<>();
                while (cursor < lines.size()) {
                    String quoted = lines.get(cursor).stripLeading();
                    if (!quoted.startsWith(">")) break;
                    body.add(quoted.substring(quoted.startsWith("> ") ? 2 : 1));
                    cursor++;
                }
                blocks.add(new Quote(new BlockParser(body, depth + 1).document()));
            } else if (depth < MAX_DEPTH && marker != null) {
                flush();
                blocks.add(list(marker));
            } else {
                Image image = image(line.stripTrailing());
                if (image != null) {
                    flush();
                    blocks.add(image);
                } else {
                    appendLine(line);
                }
                cursor++;
            }
        }
        flush();
        return new MarkdownDocument(blocks);
    }

    private void appendLine(String line) {
        if (!paragraph.isEmpty()) {
            String previous = lines.get(cursor - 1);
            int slash = previous.length();
            while (slash > 0 && previous.charAt(slash - 1) == '\\') slash--;
            if ((previous.length() - slash) % 2 == 1) {
                paragraph.setCharAt(paragraph.length() - 1, '\n');
            } else {
                paragraph.append(previous.endsWith("  ") ? '\n' : ' ');
            }
        }
        paragraph.append(line.stripTrailing());
    }

    private void flush() {
        if (paragraph.isEmpty()) return;
        blocks.add(new Paragraph(InlineParser.parse(paragraph.toString())));
        paragraph.setLength(0);
    }

    private CodeBlock code(String opening, int length) {
        int start = ++cursor;
        while (cursor < lines.size()) {
            String line = lines.get(cursor).strip();
            if (line.length() >= length && run(line, opening.charAt(0)) == line.length()) break;
            cursor++;
        }
        String code = String.join("\n", lines.subList(start, cursor));
        if (cursor < lines.size()) cursor++;
        return new CodeBlock(opening.substring(length).strip(), code);
    }

    private ListBlock list(Marker first) {
        List<MarkdownDocument> items = new ArrayList<>();
        Marker current = first;
        while (current != null && current.indent == first.indent && (current.number == null) == (first.number == null)) {
            List<String> item = new ArrayList<>();
            item.add(lines.get(cursor++).substring(current.content));
            while (cursor < lines.size()) {
                String next = lines.get(cursor);
                if (next.isBlank()) {
                    item.add("");
                } else if (run(next, ' ') >= current.content) {
                    item.add(next.substring(current.content));
                } else {
                    break;
                }
                cursor++;
            }
            items.add(new BlockParser(item, depth + 1).document());
            current = cursor < lines.size() ? marker(lines.get(cursor)) : null;
        }
        return new ListBlock(first.number, items);
    }

    private record Marker(int indent, int content, Integer number) { }

    private static Marker marker(String raw) {
        int indent = run(raw, ' ');
        if (indent == raw.length()) return null;
        int pos = indent;
        Integer number = null;
        if ("-*+".indexOf(raw.charAt(pos)) < 0) {
            while (pos < raw.length() && raw.charAt(pos) >= '0' && raw.charAt(pos) <= '9') pos++;
            if (pos == indent || pos - indent > 9 || !raw.startsWith(".", pos)) return null;
            number = Integer.parseInt(raw.substring(indent, pos));
        }
        if (!spaceOrEnd(raw, ++pos) || divider(raw.substring(indent))) return null;
        return new Marker(indent, Math.min(pos + 1, raw.length()), number);
    }

    private static boolean divider(String line) {
        char mark = line.charAt(0);
        if (mark != '-' && mark != '*') return false;
        int count = 0;
        for (int i = 0; i < line.length(); i++) {
            if (line.charAt(i) == mark) count++;
            else if (!Character.isWhitespace(line.charAt(i))) return false;
        }
        return count >= 3;
    }

    private static Image image(String line) {
        if (!line.startsWith("![") || !line.endsWith(")")) return null;
        int split = line.indexOf("](");
        if (split < 0 || InlineParser.targetEnd(line, split + 2) != line.length() - 1) return null;
        return new Image(line.substring(2, split), line.substring(split + 2, line.length() - 1));
    }

    private static boolean spaceOrEnd(String line, int pos) {
        return pos == line.length() || Character.isWhitespace(line.charAt(pos));
    }

    private static int run(String line, char c) {
        int i = 0;
        while (i < line.length() && line.charAt(i) == c) i++;
        return i;
    }
}
