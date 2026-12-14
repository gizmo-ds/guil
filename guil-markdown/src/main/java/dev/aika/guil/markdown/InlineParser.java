package dev.aika.guil.markdown;

import java.util.ArrayList;
import java.util.List;

import static dev.aika.guil.markdown.MarkdownInline.*;

/** Unmatched openers become literal text. */
final class InlineParser {
    private static final int MAX_DEPTH = 32;

    private static final class Frame {
        final Frame parent;
        final int depth;
        final String opener;
        final List<MarkdownInline> content = new ArrayList<>();
        final StringBuilder text = new StringBuilder();
        // Propagate through styles and literal delimiters so links can never nest.
        boolean containsLink;

        Frame(Frame parent, String opener) {
            this.parent = parent;
            this.depth = parent == null ? 0 : parent.depth + 1;
            this.opener = opener;
        }

        boolean isLabel() { return opener.equals("[") || opener.equals("!["); }

        Frame openLabel() {
            for (Frame f = this; f != null; f = f.parent) {
                if (f.isLabel()) return f;
            }
            return null;
        }

        Frame matchingStyle(String source, int index) {
            if (parent == null || Character.isWhitespace(source.charAt(index - 1))) return null;
            // The last star of an opening *** run must not close an earlier emphasis.
            if (content.isEmpty() && text.isEmpty() && opener.charAt(0) == source.charAt(index)) return null;
            // Prefer a strong opener for exactly two stars. Three can close both styles inside out.
            boolean pair = source.startsWith("**", index) && !source.startsWith("***", index);
            Frame emphasis = null;
            for (Frame f = this; f.parent != null && !f.isLabel(); f = f.parent) {
                if (!source.startsWith(f.opener, index)) continue;
                if (!pair || !f.opener.equals("*")) return f;
                if (emphasis == null) emphasis = f;
            }
            return emphasis;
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

        Frame closeAsText() {
            parent.containsLink |= containsLink;
            parent.text.append(opener);
            for (MarkdownInline inline : content) {
                if (inline instanceof Text literal) parent.text.append(literal.text());
                else parent.add(inline);
            }
            parent.text.append(text);
            return parent;
        }

        Frame closeStyle() {
            flush();
            Style style = switch (opener) {
                case "**" -> Style.STRONG;
                case "*" -> Style.EMPHASIS;
                default -> Style.STRIKETHROUGH;
            };
            parent.containsLink |= containsLink;
            parent.add(new Styled(style, content));
            return parent;
        }

        Frame closeLabel(String target) {
            flush();
            if (opener.equals("![")) {
                parent.add(new InlineImage(content, target));
            } else {
                parent.containsLink = true;
                parent.add(new Link(content, target));
            }
            return parent;
        }
    }

    static List<MarkdownInline> parse(String source) {
        return parse(source, false);
    }

    static List<MarkdownInline> parse(String source, boolean tableCell) {
        if (source.isEmpty()) return List.of();
        for (int i = 0; i < source.length(); i++) {
            switch (source.charAt(i)) {
                case '[', '\\', '`', '*', '~', '\n' -> {
                    int start = i > 0 && source.startsWith("![", i - 1) ? i - 1 : i;
                    return parseMarkup(source, start, tableCell);
                }
            }
        }
        return List.of(new Text(source));
    }

    private static List<MarkdownInline> parseMarkup(String source, int start, boolean tableCell) {
        Frame frame = new Frame(null, "");
        frame.text.append(source, 0, start);
        for (int i = start; i < source.length();) {
            char c = source.charAt(i);
            if (c == '\n' || (c == '\\' && source.startsWith("\\\n", i))) {
                boolean hard = c == '\\' || (i >= 2 && source.startsWith("  ", i - 2));
                if (c == '\\') i++;
                else {
                    int end = frame.text.length();
                    while (end > 0 && horizontalSpace(frame.text.charAt(end - 1))) end--;
                    frame.text.setLength(end);
                }
                frame.text.append(hard ? '\n' : ' ');
                i = skipPadding(source, i + 1);
                continue;
            }
            if (c == '\\' && i + 1 < source.length() && isPunctuation(source.charAt(i + 1))) {
                frame.text.append(source.charAt(i + 1));
                i += 2;
                continue;
            }
            if (c == '`') {
                CodeSpan span = codeSpan(source, i);
                if (span.contentEnd() < 0) frame.text.append(source, i, span.next());
                else frame.add(span.code(source, tableCell));
                i = span.next();
                continue;
            }
            Frame match = switch (c) {
                case ']' -> frame.openLabel();
                case '*', '~' -> frame.matchingStyle(source, i);
                default -> null;
            };
            if (match != null) {
                while (frame != match) frame = frame.closeAsText();
                if (c != ']') {
                    i += frame.opener.length();
                    frame = frame.closeStyle();
                    continue;
                }
                boolean canLink = !frame.containsLink || frame.opener.equals("![");
                Target target = canLink && source.startsWith("](", i) ? target(source, i + 2) : null;
                if (target != null) {
                    frame = frame.closeLabel(target.value());
                    i = target.next();
                } else {
                    frame = frame.closeAsText();
                    frame.text.append(c);
                    i++;
                }
                continue;
            }
            String opener = switch (c) {
                case '!' -> source.startsWith("![", i) ? "![" : null;
                case '[' -> "[";
                case '*' -> source.startsWith("**", i) ? "**" : "*";
                case '~' -> source.startsWith("~~", i) ? "~~" : null;
                default -> null;
            };
            if (opener == null) {
                frame.text.append(c);
                i++;
                continue;
            }
            i += opener.length();
            if (frame.depth < MAX_DEPTH && i < source.length()
                    && (opener.endsWith("[") || !Character.isWhitespace(source.charAt(i)))) {
                frame = new Frame(frame, opener);
            } else {
                frame.text.append(opener);
            }
        }
        while (frame.parent != null) frame = frame.closeAsText();
        frame.flush();
        return frame.content;
    }

    /** An unmatched opener has no content and advances only past its own run. */
    record CodeSpan(int contentStart, int contentEnd, int next) {
        Code code(String source, boolean tableCell) {
            String text = source.substring(contentStart, contentEnd);
            text = tableCell ? text.replace("\\|", "|") : text.replace('\n', ' ');
            if (text.startsWith(" ") && text.endsWith(" ")) {
                for (int i = 1; i < text.length() - 1; i++) {
                    if (text.charAt(i) != ' ') return new Code(text.substring(1, text.length() - 1));
                }
            }
            return new Code(text);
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

    record Target(String value, int next) { }

    /** Read a bare or angle-delimited destination and the final closing parenthesis. */
    static Target target(String source, int start) {
        start = skipPadding(source, start);
        boolean angled = source.startsWith("<", start);
        if (angled) start++;
        StringBuilder decoded = null;
        int depth = 0;
        for (int i = start; i < source.length(); i++) {
            char c = source.charAt(i);
            if (c == '\\' && i + 1 < source.length() && isPunctuation(source.charAt(i + 1))) {
                if (decoded == null) decoded = new StringBuilder();
                decoded.append(source, start, i).append(source.charAt(++i));
                start = i + 1;
                continue;
            }
            if (angled) {
                if (c == '<' || c == '\n') return null;
                if (c != '>') continue;
            } else {
                if (c == '[') return null;
                if (c == '(') depth++;
                if (c == ')' && depth > 0) { depth--; continue; }
                if (c != ')' && !Character.isWhitespace(c)) continue;
                if (depth != 0) return null;
            }
            int close = skipPadding(source, angled ? i + 1 : i);
            if (!source.startsWith(")", close)) return null;
            String value = decoded == null ? source.substring(start, i) : decoded.append(source, start, i).toString();
            return new Target(value, close + 1);
        }
        return null;
    }

    private static boolean horizontalSpace(char c) { return c == ' ' || c == '\t'; }

    private static int skipPadding(String source, int pos) {
        while (pos < source.length() && (horizontalSpace(source.charAt(pos)) || source.charAt(pos) == '\n')) pos++;
        return pos;
    }

    private static boolean isPunctuation(char c) {
        return c >= '!' && c <= '~' && !Character.isLetterOrDigit(c);
    }
}
