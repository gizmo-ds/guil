package dev.aika.guil.ui;

import java.util.Objects;

final class CssSource {
    private final String text;
    private int offset;
    private int line = 1;
    private int lineStart;

    CssSource(String text) {
        this.text = Objects.requireNonNull(text, "CSS source must not be null");
        if (text.startsWith("\uFEFF")) offset = lineStart = 1;
    }

    boolean atEnd() { return offset == text.length(); }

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
        StringBuilder token = new StringBuilder();
        char quote = 0;
        int parentheses = 0;
        while (!atEnd()) {
            char next = text.charAt(offset);
            if (quote == 0) {
                if (parentheses == 0 && delimiters.indexOf(next) >= 0) break;
                if (text.startsWith("/*", offset)) {
                    skipComment();
                    token.append(' ');
                    continue;
                }
            }
            token.append(advance());
            if (next == '\\') {
                if (atEnd()) throw error("Incomplete escape");
                token.append(advance());
            } else if (quote != 0) {
                if (next == quote) quote = 0;
            } else if (next == '"' || next == '\'') {
                quote = next;
            } else if (next == '(') {
                parentheses++;
            } else if (next == ')') {
                if (parentheses == 0) throw error("Unexpected ')'");
                parentheses--;
            }
        }
        if (quote != 0) throw error("Unclosed string");
        if (parentheses != 0) throw error("Unclosed function");
        return token.toString().strip();
    }

    String location() { return " at line " + line + ", column " + (offset - lineStart + 1); }

    IllegalArgumentException error(String message) {
        return new IllegalArgumentException(message + location());
    }

    private void skipComment() {
        int end = text.indexOf("*/", offset + 2);
        if (end < 0) throw error("Unclosed comment");
        while (offset < end + 2) advance();
    }

    private char advance() {
        char next = text.charAt(offset++);
        if (next == '\r' || next == '\n') {
            if (next == '\r' || offset < 2 || text.charAt(offset - 2) != '\r') line++;
            lineStart = offset;
        }
        return next;
    }
}
