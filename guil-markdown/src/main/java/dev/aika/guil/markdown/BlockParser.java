package dev.aika.guil.markdown;

import dev.aika.guil.markdown.MarkdownBlock.Table.Alignment;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import static dev.aika.guil.markdown.MarkdownBlock.*;

final class BlockParser {
    private static final int MAX_DEPTH = 16;
    private static final Pattern TABLE_SEPARATOR = Pattern.compile(":?-+:?");
    // Bound expansion when a wide header is followed by many nearly empty rows.
    private static final int MAX_IMPLICIT_CELLS = 4096;
    private static final Paragraph EMPTY_CELL = new Paragraph(List.of());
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
            if (line.isEmpty()) {
                flush();
                cursor++;
                continue;
            }
            MarkdownBlock block = block(raw, line);
            if (block == null) {
                appendLine(line);
                cursor++;
            } else {
                flush();
                blocks.add(block);
            }
        }
        flush();
        return new MarkdownDocument(blocks);
    }

    /** Consume one block, leaving the cursor in place for ordinary paragraph lines. */
    private MarkdownBlock block(String raw, String line) {
        int fence = openingFenceLength(line);
        if (fence > 0) return code(line, fence, run(raw, ' '));
        int level = headingLevel(line);
        if (level > 0) {
            cursor++;
            String title = line.substring(level).stripTrailing();
            int end = title.length();
            while (end > 0 && title.charAt(end - 1) == '#') end--;
            if (end > 0 && Character.isWhitespace(title.charAt(end - 1))) title = title.substring(0, end);
            return new Heading(level, InlineParser.parse(title.strip()));
        }
        if (divider(line, 0)) {
            cursor++;
            return new Divider();
        }
        if (depth < MAX_DEPTH) {
            if (line.startsWith(">")) return quote();
            Marker marker = marker(raw);
            if (marker != null) return list(marker);
        }
        Image image = image(line);
        if (image == null) return table(line);
        cursor++;
        return image;
    }

    private static int headingLevel(String line) {
        int level = run(line, '#');
        return level > 0 && level <= 6 && spaceOrEnd(line, level) ? level : 0;
    }

    private static int openingFenceLength(String line) {
        if (line.startsWith("~~~")) return run(line, '~');
        int ticks = run(line, '`');
        return ticks >= 3 && line.indexOf('`', ticks) < 0 ? ticks : 0;
    }

    private Quote quote() {
        List<String> body = new ArrayList<>();
        while (cursor < lines.size()) {
            String line = lines.get(cursor).stripLeading();
            if (!line.startsWith(">")) break;
            body.add(line.substring(line.startsWith("> ") ? 2 : 1));
            cursor++;
        }
        return new Quote(new BlockParser(body, depth + 1).document());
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

    private Table table(String line) {
        if (cursor + 1 >= lines.size() || !line.contains("|")) return null;
        String delimiter = lines.get(cursor + 1);
        if (!delimiter.contains("|") || !delimiter.contains("-")) return null;
        List<String> separators = cells(delimiter.strip(), Integer.MAX_VALUE);
        if (separators.isEmpty()) return null;
        int width = separators.size();
        List<Alignment> alignments = new ArrayList<>(width);
        for (String separator : separators) {
            if (!TABLE_SEPARATOR.matcher(separator).matches()) return null;
            boolean left = separator.startsWith(":");
            if (separator.endsWith(":")) alignments.add(left ? Alignment.CENTER : Alignment.RIGHT);
            else alignments.add(left ? Alignment.LEFT : Alignment.NONE);
        }
        List<String> header = cells(line.stripTrailing(), width + 1);
        if (header.size() != width) return null;
        List<List<Paragraph>> rows = new ArrayList<>();
        rows.add(tableRow(header, width));
        cursor += 2;
        int remaining = MAX_IMPLICIT_CELLS;
        while (cursor < lines.size()) {
            String raw = lines.get(cursor);
            String next = raw.strip();
            if (!next.contains("|") || next.startsWith(">") || marker(raw) != null || openingFenceLength(next) > 0
                || headingLevel(next) > 0 || image(next) != null) break;
            List<String> row = cells(next, width);
            remaining -= width - row.size();
            if (row.isEmpty() || remaining < 0) break;
            rows.add(tableRow(row, width));
            cursor++;
        }
        return new Table(alignments, rows);
    }

    private static List<Paragraph> tableRow(List<String> cells, int width) {
        List<Paragraph> row = new ArrayList<>(width);
        for (String cell : cells) {
            if (cell.isEmpty()) row.add(EMPTY_CELL);
            else if (image(cell) != null) row.add(new Paragraph(List.of(new MarkdownInline.Text(cell))));
            else row.add(new Paragraph(InlineParser.parse(cell)));
        }
        while (row.size() < width) row.add(EMPTY_CELL);
        return row;
    }

    /** A row needs at least one structural pipe. Outer pipes are optional. */
    private static List<String> cells(String line, int limit) {
        List<String> cells = new ArrayList<>();
        int start = line.startsWith("|") ? 1 : 0;
        for (int i = start; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '\\') {
                i++;
            } else if (c == '`') {
                i = InlineParser.codeSpan(line, i).next() - 1;
            } else if (c == '|') {
                cells.add(line.substring(start, i).strip());
                if (cells.size() == limit) return cells;
                start = i + 1;
            }
        }
        if (start == 0) return List.of();
        if (start < line.length()) cells.add(line.substring(start).strip());
        return cells;
    }

    private CodeBlock code(String opening, int length, int indent) {
        StringBuilder code = new StringBuilder();
        int start = ++cursor;
        while (cursor < lines.size()) {
            String raw = lines.get(cursor);
            String line = raw.strip();
            if (line.length() >= length && run(line, opening.charAt(0)) == line.length()) break;
            if (cursor > start) code.append('\n');
            int skip = indent == 0 ? 0 : Math.min(indent, run(raw, ' '));
            code.append(raw, skip, raw.length());
            cursor++;
        }
        if (cursor < lines.size()) cursor++;
        return new CodeBlock(opening.substring(length).strip(), code.toString());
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
            number = Integer.parseInt(raw, indent, pos, 10);
        }
        pos++;
        if (!spaceOrEnd(raw, pos) || divider(raw, indent)) return null;
        return new Marker(indent, Math.min(pos + 1, raw.length()), number);
    }

    private static boolean divider(String line, int start) {
        char mark = line.charAt(start);
        if (mark != '-' && mark != '*' && mark != '_') return false;
        int count = 0;
        for (int i = start; i < line.length(); i++) {
            if (line.charAt(i) == mark) count++;
            else if (!Character.isWhitespace(line.charAt(i))) return false;
        }
        return count >= 3;
    }

    private static Image image(String line) {
        if (!line.startsWith("![")) return null;
        line = line.stripTrailing();
        if (!line.endsWith(")")) return null;
        // Match the final parenthesis backwards: both the alt text and the target can contain ](.
        int depth = 0;
        for (int i = line.length() - 2; i >= 3; i--) {
            char c = line.charAt(i);
            if (Character.isWhitespace(c) || c == '[') return null;
            if (c == ')') depth++;
            if (c == '(' && depth-- == 0) {
                if (line.charAt(i - 1) != ']') return null;
                String alt = imageAlt(line, i - 1);
                return alt == null ? null : new Image(alt, line.substring(i + 1, line.length() - 1));
            }
        }
        return null;
    }

    private static String imageAlt(String line, int end) {
        if (line.indexOf('[', 2) < 0 && line.indexOf('\\', 2) < 0) return line.substring(2, end);
        StringBuilder alt = new StringBuilder(end - 2);
        int depth = 0;
        for (int i = 2; i < end; i++) {
            char c = line.charAt(i);
            if (c == '\\' && "[]\\".indexOf(line.charAt(i + 1)) >= 0) {
                if (++i == end) return null;
                c = line.charAt(i);
            } else if (c == '[') depth++;
            else if (c == ']' && depth > 0) depth--;
            alt.append(c);
        }
        // An open bracket here means the final target belongs to a later link or image.
        return depth == 0 ? alt.toString() : null;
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
