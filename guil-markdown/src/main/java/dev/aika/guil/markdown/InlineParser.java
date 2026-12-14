package dev.aika.guil.markdown;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

import static dev.aika.guil.markdown.MarkdownInline.*;

/** Unmatched openers become literal text. */
final class InlineParser {
    private static final int MAX_DEPTH = 32;

    private static final class Frame {
        final String opener;
        final List<MarkdownInline> content = new ArrayList<>();
        final StringBuilder text = new StringBuilder();
        boolean containsLink;

        Frame(String opener) { this.opener = opener; }

        boolean closesStyle(String source, int index) {
            return !opener.isEmpty() && !opener.equals("[") && source.startsWith(opener, index)
                && !Character.isWhitespace(source.charAt(index - 1)) && (!content.isEmpty() || !text.isEmpty());
        }

        void flush() {
            if (text.isEmpty()) return;
            content.add(new Text(text.toString()));
            text.setLength(0);
        }

        void add(MarkdownInline inline) {
            flush();
            content.add(inline);
        }

        void appendUnmatched(Frame child) {
            text.append(child.opener);
            for (MarkdownInline inline : child.content) {
                if (inline instanceof Text literal) text.append(literal.text());
                else add(inline);
            }
            text.append(child.text);
        }
    }

    static List<MarkdownInline> parse(String source) {
        if (source.isEmpty()) return List.of();
        for (int i = 0; i < source.length(); i++) {
            switch (source.charAt(i)) {
                case '\\', '`', '[', '*', '~' -> { return parseMarkup(source, i); }
            }
        }
        return List.of(new Text(source));
    }

    private static List<MarkdownInline> parseMarkup(String source, int start) {
        var parents = new ArrayDeque<Frame>();
        Frame frame = new Frame("");
        frame.text.append(source, 0, start);
        for (int i = start; i < source.length();) {
            char c = source.charAt(i);
            if (c == '\\' && i + 1 < source.length() && isPunctuation(source.charAt(i + 1))) {
                frame.text.append(source.charAt(i + 1));
                i += 2;
                continue;
            }
            if (c == '`') {
                CodeSpan span = codeSpan(source, i);
                if (span.contentEnd() < 0) frame.text.append(source, i, span.next());
                else frame.add(span.code(source));
                i = span.next();
                continue;
            }
            if (c == ']' && frame.opener.equals("[")) {
                int end = !frame.containsLink && source.startsWith("](", i) ? targetEnd(source, i + 2) : -1;
                Frame parent = parents.peek();
                if (end >= 0) {
                    // An inner link invalidates every enclosing label, even across style frames.
                    for (Frame ancestor : parents) ancestor.containsLink = true;
                    frame.flush();
                    parent.add(new Link(frame.content, source.substring(i + 2, end)));
                    i = end + 1;
                } else {
                    parent.appendUnmatched(frame);
                    parent.text.append(c);
                    i++;
                }
                frame = parents.pop();
                continue;
            }
            if (frame.closesStyle(source, i)) {
                // Two stars can close the surrounding strong span. Three can close both.
                if (frame.opener.equals("*") && parents.peek().opener.equals("**")
                        && source.startsWith("**", i) && !source.startsWith("***", i)) {
                    Frame strong = parents.pop();
                    strong.appendUnmatched(frame);
                    frame = strong;
                }
                frame.flush();
                Style style = switch (frame.opener) {
                    case "**" -> Style.STRONG;
                    case "*" -> Style.EMPHASIS;
                    default -> Style.STRIKETHROUGH;
                };
                i += frame.opener.length();
                Styled styled = new Styled(style, frame.content);
                frame = parents.pop();
                frame.add(styled);
                continue;
            }
            String opener = switch (c) {
                case '[' -> "[";
                case '*' -> source.startsWith("**", i) ? "**" : "*";
                case '~' -> source.startsWith("~~", i) ? "~~" : null;
                default -> null;
            };
            if (opener != null) {
                int next = i + opener.length();
                if (parents.size() < MAX_DEPTH && next < source.length() && !Character.isWhitespace(source.charAt(next))) {
                    parents.push(frame);
                    frame = new Frame(opener);
                } else {
                    frame.text.append(opener);
                }
                i = next;
            } else {
                frame.text.append(c);
                i++;
            }
        }
        while (!parents.isEmpty()) {
            Frame parent = parents.pop();
            parent.appendUnmatched(frame);
            frame = parent;
        }
        frame.flush();
        return frame.content;
    }

    /** An unmatched opener has no content and advances only past its own run. */
    record CodeSpan(int contentStart, int contentEnd, int next) {
        Code code(String source) {
            if (source.charAt(contentStart) == ' ' && source.charAt(contentEnd - 1) == ' ') {
                for (int i = contentStart + 1; i < contentEnd - 1; i++) {
                    if (source.charAt(i) != ' ') return new Code(source.substring(contentStart + 1, contentEnd - 1));
                }
            }
            return new Code(source.substring(contentStart, contentEnd));
        }
    }

    static CodeSpan codeSpan(String source, int start) {
        int content = backtickRunEnd(source, start);
        int length = content - start;
        int pos = source.indexOf('`', content);
        while (pos >= 0) {
            int end = backtickRunEnd(source, pos);
            if (end - pos == length) return new CodeSpan(content, pos, end);
            pos = source.indexOf('`', end);
        }
        return new CodeSpan(content, -1, content);
    }

    private static int backtickRunEnd(String source, int start) {
        int end = start + 1;
        while (end < source.length() && source.charAt(end) == '`') end++;
        return end;
    }

    /** Accept balanced parentheses in targets, but no whitespace or link titles. */
    private static int targetEnd(String source, int start) {
        int depth = 0;
        for (int i = start; i < source.length(); i++) {
            char c = source.charAt(i);
            if (Character.isWhitespace(c) || c == '[') return -1;
            if (c == '(') depth++;
            if (c == ')' && depth-- == 0) return i;
        }
        return -1;
    }

    private static boolean isPunctuation(char c) {
        return c >= '!' && c <= '~' && !Character.isLetterOrDigit(c);
    }
}
