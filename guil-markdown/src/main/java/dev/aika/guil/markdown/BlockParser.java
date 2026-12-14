package dev.aika.guil.markdown;

import dev.aika.guil.markdown.MarkdownBlock.Table.Alignment;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
            int indent = run(raw, ' ');
            int start = skipSpaces(raw, indent);
            String line = raw.substring(start);
            if (line.isEmpty()) {
                flush();
                cursor++;
                continue;
            }
            MarkdownBlock block = isBlockIndent(indent, start) ? block(raw, line, indent) : null;
            if (block == null) {
                // Only the inline parser knows which line breaks fall inside code or a target.
                if (paragraph.isEmpty()) paragraph.append(line);
                else paragraph.append('\n').append(raw);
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
    private MarkdownBlock block(String raw, String line, int indent) {
        int fence = openingFenceLength(line);
        if (fence > 0) return code(line, fence, indent);
        int level = headingLevel(line);
        if (level > 0) {
            cursor++;
            String title = trimEnd(line.substring(level));
            int end = title.length();
            while (end > 0 && title.charAt(end - 1) == '#') end--;
            if (end > 0 && space(title.charAt(end - 1))) title = title.substring(0, end);
            return new Heading(level, InlineParser.parse(trim(title)));
        }
        if (divider(line, 0)) {
            cursor++;
            return new Divider();
        }
        if (depth < MAX_DEPTH) {
            if (line.startsWith(">")) return quote();
            Marker marker = marker(raw);
            if (marker != null && (paragraph.isEmpty() || marker.start < raw.length())) {
                return list(marker);
            }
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
            String raw = lines.get(cursor);
            int indent = run(raw, ' ');
            if (indent > 3 || !raw.startsWith(">", indent)) break;
            body.add(raw.substring(indent + (raw.startsWith("> ", indent) ? 2 : 1)));
            cursor++;
        }
        return new Quote(new BlockParser(body, depth + 1).document());
    }

    private void flush() {
        if (paragraph.isEmpty()) return;
        while (space(paragraph.charAt(paragraph.length() - 1))) paragraph.setLength(paragraph.length() - 1);
        blocks.add(new Paragraph(InlineParser.parse(paragraph.toString())));
        paragraph.setLength(0);
    }

    private Table table(String line) {
        if (cursor + 1 >= lines.size() || !line.contains("|")) return null;
        String delimiter = lines.get(cursor + 1);
        if (!delimiter.contains("|") || !delimiter.contains("-")) return null;
        int spaces = run(delimiter, ' ');
        if (!isBlockIndent(spaces, skipSpaces(delimiter, spaces))) return null;
        List<String> separators = cells(trimEnd(delimiter.substring(spaces)), Integer.MAX_VALUE);
        if (separators.isEmpty()) return null;
        int width = separators.size();
        List<Alignment> alignments = new ArrayList<>(width);
        for (String separator : separators) {
            if (!TABLE_SEPARATOR.matcher(separator).matches()) return null;
            boolean left = separator.startsWith(":");
            if (separator.endsWith(":")) alignments.add(left ? Alignment.CENTER : Alignment.RIGHT);
            else alignments.add(left ? Alignment.LEFT : Alignment.NONE);
        }
        List<String> header = cells(trimEnd(line), width + 1);
        if (header.size() != width) return null;
        List<List<Paragraph>> rows = new ArrayList<>();
        rows.add(tableRow(header, width));
        cursor += 2;
        int remaining = MAX_IMPLICIT_CELLS;
        while (cursor < lines.size()) {
            String raw = lines.get(cursor);
            if (!raw.contains("|")) break;
            int indent = run(raw, ' ');
            int start = skipSpaces(raw, indent);
            String next = trimEnd(raw.substring(start));
            if (isBlockIndent(indent, start) && (next.startsWith(">") || marker(next) != null
                || openingFenceLength(next) > 0 || headingLevel(next) > 0 || image(next) != null)) break;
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
            row.add(cell.isEmpty() ? EMPTY_CELL : new Paragraph(InlineParser.parse(cell, true)));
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
                cells.add(trim(line.substring(start, i)));
                if (cells.size() == limit) return cells;
                start = i + 1;
            }
        }
        if (start == 0) return List.of();
        if (start < line.length()) cells.add(trim(line.substring(start)));
        return cells;
    }

    private CodeBlock code(String opening, int length, int indent) {
        StringBuilder code = new StringBuilder();
        int start = ++cursor;
        while (cursor < lines.size()) {
            String raw = lines.get(cursor);
            int spaces = run(raw, ' ');
            if (spaces <= 3 && raw.regionMatches(spaces, opening, 0, length)) {
                int end = spaces + length;
                while (end < raw.length() && raw.charAt(end) == opening.charAt(0)) end++;
                if (skipSpaces(raw, end) == raw.length()) break;
            }
            if (cursor > start) code.append('\n');
            code.append(raw, Math.min(indent, spaces), raw.length());
            cursor++;
        }
        if (cursor < lines.size()) cursor++;
        return new CodeBlock(trim(opening.substring(length)), code.toString());
    }

    private ListBlock list(Marker first) {
        List<MarkdownDocument> items = new ArrayList<>();
        Map<Integer, Boolean> tasks = null;
        Marker current = first;
        while (current != null && (current.number == null) == (first.number == null)) {
            List<String> item = new ArrayList<>();
            String raw = lines.get(cursor++);
            int start = current.start;
            if (raw.startsWith("[", start) && raw.startsWith("]", start + 2) && spaceOrEnd(raw, start + 3)) {
                char mark = raw.charAt(start + 1);
                if (mark == ' ' || mark == 'x' || mark == 'X') {
                    if (tasks == null) tasks = new HashMap<>();
                    tasks.put(items.size(), mark != ' ');
                    start = skipSpaces(raw, start + 3);
                }
            }
            item.add(raw.substring(start));
            while (cursor < lines.size()) {
                String next = lines.get(cursor);
                String continuation = continuation(next, current.column);
                if (continuation == null) break;
                item.add(continuation);
                cursor++;
            }
            items.add(new BlockParser(item, depth + 1).document());
            current = cursor < lines.size() ? marker(lines.get(cursor)) : null;
        }
        return new ListBlock(first.number, items, tasks == null ? Map.of() : tasks);
    }

    private static int advance(int column, char space) {
        return space == '\t' ? column + 4 - column % 4 : column + 1;
    }

    private static String continuation(String line, int required) {
        int pos = 0, column = 0;
        while (column < required && pos < line.length() && space(line.charAt(pos))) {
            column = advance(column, line.charAt(pos++));
        }
        if (pos == line.length()) return "";
        if (column < required) return null;
        // A tab may straddle the item's left edge. Preserve the remaining indentation.
        if (column > required) return " ".repeat(column - required) + line.substring(pos);
        return line.substring(pos);
    }

    private record Marker(int start, int column, Integer number) { }

    private static Marker marker(String raw) {
        int indent = run(raw, ' ');
        if (indent > 3 || indent == raw.length()) return null;
        int pos = indent;
        Integer number = null;
        if ("-*+".indexOf(raw.charAt(pos)) < 0) {
            while (pos < raw.length() && raw.charAt(pos) >= '0' && raw.charAt(pos) <= '9') pos++;
            if (pos == indent || pos - indent > 9 || !raw.startsWith(".", pos)) return null;
            number = Integer.parseInt(raw, indent, pos, 10);
        }
        pos++;
        if (!spaceOrEnd(raw, pos) || divider(raw, indent)) return null;
        int start = pos, column = pos;
        while (start < raw.length() && space(raw.charAt(start))) {
            column = advance(column, raw.charAt(start++));
        }
        if (start == raw.length()) return new Marker(start, pos + 1, number);
        if (column - pos > 4) return new Marker(pos + 1, pos + 1, number);
        return new Marker(start, column, number);
    }

    private static boolean divider(String line, int start) {
        char mark = line.charAt(start);
        if (mark != '-' && mark != '*' && mark != '_') return false;
        int count = 0;
        for (int i = start; i < line.length(); i++) {
            if (line.charAt(i) == mark) count++;
            else if (!space(line.charAt(i))) return false;
        }
        return count >= 3;
    }

    private static Image image(String line) {
        if (!line.startsWith("![")) return null;
        line = trimEnd(line);
        if (!line.endsWith(")")) return null;
        int split = line.indexOf("](", 2);
        if (split < 0) return null;
        InlineParser.Target target = InlineParser.target(line, split + 2);
        if (target == null || target.next() != line.length()) {
            // A standalone alt may itself contain ](. Find the outer destination without
            // retrying the target parser on every candidate in a malformed line.
            int outer = imageBoundary(line);
            if (outer <= split) return null;
            split = outer;
            target = InlineParser.target(line, split + 2);
            if (target == null || target.next() != line.length()) return null;
        }
        String alt = imageAlt(line, split);
        return alt == null ? null : new Image(alt, target.value());
    }

    private static int imageBoundary(String line) {
        int end = line.length() - 2;
        while (end > 1 && space(line.charAt(end))) end--;
        // A trailing '>' can be literal. Keep the bare opening until we find a matching ](<.
        boolean angled = false;
        int bareOpen = -1;
        int depth = 0;
        for (int i = end; i >= 3; i--) {
            char c = line.charAt(i);
            int before = i;
            while (before > 0 && line.charAt(before - 1) == '\\') before--;
            if (((i - before) & 1) != 0) { i = before; continue; }
            if (c == '>') angled = i == end;
            if (angled && c == '<') {
                if (before == i) {
                    while (before > 2 && space(line.charAt(before - 1))) before--;
                    if (line.startsWith("](", before - 2)) return before - 2;
                }
                angled = false;
            }
            if (bareOpen < 0) {
                if (c == ')') depth++;
                else if (c == '(' && depth-- == 0) bareOpen = i;
            }
            if (bareOpen >= 0 && !angled) break;
            i = before;
        }
        return bareOpen >= 0 && line.charAt(bareOpen - 1) == ']' ? bareOpen - 1 : -1;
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

    private static boolean isBlockIndent(int spaces, int start) {
        return spaces <= 3 && spaces == start;
    }

    private static boolean spaceOrEnd(String line, int pos) {
        return pos == line.length() || space(line.charAt(pos));
    }

    private static boolean space(char c) { return c == ' ' || c == '\t'; }

    private static int skipSpaces(String line, int pos) {
        while (pos < line.length() && space(line.charAt(pos))) pos++;
        return pos;
    }

    private static String trimEnd(String line) {
        int end = line.length();
        while (end > 0 && space(line.charAt(end - 1))) end--;
        return line.substring(0, end);
    }

    private static String trim(String line) { return trimEnd(line.substring(skipSpaces(line, 0))); }

    private static int run(String line, char c) {
        int i = 0;
        while (i < line.length() && line.charAt(i) == c) i++;
        return i;
    }
}
