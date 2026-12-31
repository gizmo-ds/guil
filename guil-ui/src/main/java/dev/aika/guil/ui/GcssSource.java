package dev.aika.guil.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Shared scanner for selectors, declarations and balanced component values. */
final class GcssSource {
    private final String text;
    private int offset;
    private int line = 1;
    private int lineStart;

    GcssSource(String text) {
        this.text = Objects.requireNonNull(text, "GCSS source must not be null");
        if (text.startsWith("\uFEFF")) offset = lineStart = 1;
    }

    boolean atEnd() { return offset == text.length(); }

    record Mark(int offset, int line, int lineStart) {
        int column() { return offset - lineStart + 1; }
        String location() { return " at line " + line + ", column " + column(); }
    }

    Mark mark() { return new Mark(offset, line, lineStart); }

    // Rewind to the offending item: a failed decoder may have consumed just the prelude,
    // or stopped inside a function, quoted string or nested rule. Never expose its contents
    // as siblings. Leave an enclosing block's terminator for its own reader.
    void recover(Mark start, boolean nested) {
        offset = start.offset;
        line = start.line;
        lineStart = start.lineStart;
        int braces = 0;
        int parentheses = 0;
        int brackets = 0;
        while (!atEnd()) {
            char c = text.charAt(offset);
            if (c == '}' && braces == 0) {
                if (!nested) advance();
                return;
            }
            if (text.startsWith("/*", offset)) {
                int end = text.indexOf("*/", offset + 2);
                int stop = end < 0 ? text.length() : end + 2;
                while (offset < stop) advance();
                continue;
            }
            advance();
            switch (c) {
                case '\\' -> { if (!atEnd()) advance(); }
                case '\'', '"' -> {
                    while (!atEnd()) {
                        char ch = advance();
                        if (ch == c || newline(ch)) break;
                        if (ch == '\\' && !atEnd()) skipEscape();
                    }
                }
                case '{' -> braces++;
                case '}' -> { if (--braces == 0 && parentheses == 0 && brackets == 0) return; }
                case '(' -> parentheses++;
                case ')' -> { if (parentheses > 0) parentheses--; }
                case '[' -> brackets++;
                case ']' -> { if (brackets > 0) brackets--; }
                case ';' -> { if (braces == 0 && parentheses == 0 && brackets == 0) return; }
            }
        }
    }

    boolean take(char expected) {
        if (atEnd() || text.charAt(offset) != expected) return false;
        advance();
        return true;
    }

    void skipTrivia() {
        while (!atEnd()) {
            if (Character.isWhitespace(text.charAt(offset))) advance();
            else if (text.startsWith("/*", offset)) skipComment();
            else break;
        }
    }

    String readUntil(String delimiters) {
        return scan(delimiters, null, 0).strip();
    }

    GcssDeclaration.Expression readValue(boolean variable) {
        return expression(variable ? "!;}" : "!;{}", 0);
    }

    private GcssDeclaration.Expression expression(String delimiters, int depth) {
        if (depth > 128) throw error("Too many nested var() fallbacks");
        List<GcssDeclaration.Reference> references = new ArrayList<>();
        String tail = scan(delimiters, references, depth);
        return new GcssDeclaration.Expression(List.copyOf(references), references.isEmpty() ? tail.strip() : tail);
    }

    private String scan(String delimiters, List<GcssDeclaration.Reference> references, int depth) {
        int start = offset;
        StringBuilder literal = null;
        StringBuilder closers = null;
        while (!atEnd()) {
            char next = text.charAt(offset);
            if ((closers == null || closers.isEmpty()) && delimiters.indexOf(next) >= 0) break;
            if (text.startsWith("/*", offset)) {
                if ((closers == null || closers.isEmpty()) && delimiters.indexOf(' ') >= 0) break;
                if (literal == null) literal = new StringBuilder();
                literal.append(text, start, offset).append(' ');
                skipComment();
                start = offset;
            } else if (references != null && (next == 'v' || next == 'V') && isVarFunction()) {
                String prefix = literal == null ? text.substring(start, offset) : literal.append(text, start, offset).toString();
                offset += 4;
                String name = readUntil(",)");
                if (!GcssParser.isVariable(name)) throw error("Expected a variable name in var()");
                var fallback = take(',') ? expression(")", depth + 1) : null;
                if (!take(')')) throw error("Unclosed var()");
                references.add(new GcssDeclaration.Reference(prefix, name, fallback));
                start = offset;
                literal = null;
            } else if (next == '"' || next == '\'') {
                advance();
                while (!take(next)) {
                    if (atEnd() || newline(text.charAt(offset))) throw error("Unclosed string");
                    advanceEscaped();
                }
            } else {
                int open = "([{".indexOf(next);
                if (open >= 0) {
                    if (closers == null) closers = new StringBuilder();
                    closers.append(")]}".charAt(open));
                } else if (")]}".indexOf(next) >= 0) {
                    if (closers == null || closers.isEmpty() || next != closers.charAt(closers.length() - 1)) {
                        throw error("Unexpected '" + next + "'");
                    }
                    closers.setLength(closers.length() - 1);
                }
                advanceEscaped();
            }
        }
        if (closers != null && !closers.isEmpty()) throw error("Expected '" + closers.charAt(closers.length() - 1) + "'");
        return literal == null ? text.substring(start, offset) : literal.append(text, start, offset).toString();
    }

    private boolean isVarFunction() {
        if (!text.regionMatches(true, offset, "var(", 0, 4)) return false;
        if (offset == 0) return true;
        char previous = text.charAt(offset - 1);
        return previous < 128 && !Character.isLetterOrDigit(previous) && "_-#@".indexOf(previous) < 0;
    }

    String location() { return mark().location(); }

    IllegalArgumentException error(String message) {
        return new IllegalArgumentException(message + location());
    }

    private void skipComment() {
        int end = text.indexOf("*/", offset + 2);
        if (end < 0) throw error("Unclosed comment");
        while (offset < end + 2) advance();
    }

    private void advanceEscaped() {
        if (advance() == '\\') {
            if (atEnd()) throw error("Incomplete escape");
            skipEscape();
        }
    }

    private void skipEscape() {
        if (advance() == '\r') take('\n');
    }

    private static boolean newline(char c) { return c == '\r' || c == '\n' || c == '\f'; }

    private char advance() {
        char next = text.charAt(offset++);
        if (newline(next)) {
            if (next != '\n' || offset < 2 || text.charAt(offset - 2) != '\r') line++;
            lineStart = offset;
        }
        return next;
    }
}
