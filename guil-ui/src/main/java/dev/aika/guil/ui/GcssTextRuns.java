package dev.aika.guil.ui;

import dev.aika.guil.Size;

import java.util.ArrayList;
import java.util.List;

/** Maps layout fragments back to their original rich-text runs, including after whitespace folding. */
final class GcssTextRuns {
    private final TextNode node;
    private final TextMeasurer measurer;
    private final float scale;
    private final List<TextSpan> spans;

    GcssTextRuns(TextNode node, List<TextSpan> source, TextMeasurer measurer, float scale) {
        this.node = node;
        this.measurer = measurer;
        this.scale = scale;
        ResolvedText resolved = node.resolvedText();
        if (source == null) {
            if (resolved.runCount() == 1) spans = List.of(layoutSpan(resolved, 0));
            else {
                spans = new ArrayList<>(resolved.runCount());
                for (int i = 0; i < resolved.runCount(); i++) spans.add(layoutSpan(resolved, i));
            }
            return;
        }
        List<TextSpan> changed = null;
        boolean wordStart = true;
        for (int i = 0; i < source.size(); i++) {
            TextSpan original = source.get(i);
            TextSpan span;
            if (resolved == null) {
                String text = original.text();
                span = GcssTypography.span(node.style(), original).withText(GcssTypography.transform(node.style(), text, wordStart));
                if (!text.isEmpty()) wordStart = !Character.isLetterOrDigit(text.codePointBefore(text.length()));
            } else span = layoutSpan(resolved, i);
            if (span != original) {
                if (changed == null) changed = new ArrayList<>(source);
                changed.set(i, span);
            }
        }
        spans = changed == null ? source : changed;
    }

    private static TextSpan layoutSpan(ResolvedText resolved, int index) {
        // Keep GCSS paint data out of cached fragments. GcssTextPaint draws the current decorations.
        TextSpan original = resolved.content().runs().get(index).span();
        TextSpan run = resolved.run(index).span();
        return run.color() == null && run.underline() == original.underline() && run.strikethrough() == original.strikethrough()
            ? run : new TextSpan(run.text(), null, run.fontWeight(), run.italic(), original.underline(),
                original.strikethrough(), run.fontFamily());
    }

    UiStyle style(int index) {
        ResolvedText text = node.resolvedText();
        return text == null ? node.style() : text.run(index).style().values();
    }

    float ratio(int index) {
        ResolvedText text = node.resolvedText();
        return text == null ? 1 : text.run(index).relativeScale();
    }

    int color(int index, int fallback) {
        ResolvedText text = node.resolvedText();
        Integer color = text == null ? null : text.run(index).span().color();
        return color == null ? fallback : color;
    }

    Size measure(TextSpan span, int index) {
        float ratio = ratio(index);
        return ratio == 0 ? Size.ZERO : TextScale.size(GcssTypography.measure(measurer, style(index), span, scale * ratio), ratio);
    }

    List<List<TextSpan>> lines(boolean wrap, float maxWidth, List<int[]> indices) {
        UiStyle base = node.style();
        String space = base.property("white-space", String.class);
        String overflow = base.property("overflow-wrap", String.class);
        boolean ellipsis = "ellipsis".equals(base.property("text-overflow", String.class)) && Float.isFinite(maxWidth);
        if (spans.size() == 1 && spans.get(0).text().isEmpty()) return List.of(spans);
        if (space == null && !ellipsis) {
            if (!wrap) return List.of(spans);
            if (spans.size() == 1 && overflow == null && GcssTypography.spacing(style(0)) == 0 && ratio(0) == 1) {
                TextSpan span = spans.get(0);
                List<String> lines = measurer.wrapLines(span, maxWidth);
                List<List<TextSpan>> result = new ArrayList<>(lines.size());
                for (String line : lines) result.add(List.of(span.withText(line)));
                return result;
            }
        }
        boolean collapse = "normal".equals(space) || "nowrap".equals(space) || "pre-line".equals(space);
        boolean newlines = !"normal".equals(space) && !"nowrap".equals(space);
        boolean breakWord = overflow == null ? space == null : !overflow.equals("normal");
        boolean trim = collapse || space == null;
        Text text = new Text(collapse, newlines);
        List<List<TextSpan>> result = new ArrayList<>();
        int start = 0;
        while (true) {
            int newline = text.value.indexOf('\n', start);
            int end = newline < 0 ? text.value.length() : newline;
            do {
                int cut = end, next = end;
                if (wrap && Float.isFinite(maxWidth) && maxWidth > 0 && start < end) {
                    cut = text.fit(start, end, maxWidth);
                    if (cut != end) {
                        // A separator just beyond the fitting prefix still ends a fully fitting word.
                        int at = TextNode.lastWhitespace(text.value, start, cut + 1);
                        // Unstyled rich text keeps spaces outside the fitted line on the next line.
                        boolean skipSpaces = collapse || space == null && at > start && at < cut;
                        if (at > start) {
                            cut = trim ? at : Math.min(cut, at + 1);
                        } else if (!breakWord) {
                            while (cut < end && !Character.isWhitespace(text.value.charAt(cut))) cut++;
                        }
                        if (cut == start) cut = text.value.offsetByCodePoints(start, 1);
                        next = cut;
                        if (skipSpaces) {
                            while (next < end && Character.isWhitespace(text.value.charAt(next))) next++;
                        }
                    }
                }
                text.addLine(start, cut, ellipsis ? maxWidth : Float.POSITIVE_INFINITY, result, indices);
                start = next;
            } while (start < end);
            if (newline < 0) break;
            start = newline + 1;
        }
        return result;
    }

    /** Break opportunities are found across run boundaries; styling never creates a word boundary. */
    private final class Text {
        final String value;
        final int[] ends = new int[spans.size()];

        Text(boolean collapse, boolean newlines) {
            StringBuilder out = new StringBuilder();
            int spaceRun = -1;
            boolean cr = false;
            for (int i = 0; i < spans.size(); i++) {
                String s = spans.get(i).text();
                for (int j = 0; j < s.length(); j++) {
                    char c = s.charAt(j);
                    boolean skip = cr && c == '\n';
                    cr = c == '\r';
                    if (skip) continue;
                    if (cr || c == '\f') c = '\n';
                    if (newlines && c == '\n') {
                        spaceRun = -1;
                        out.append(c);
                    } else if (collapse && (c == ' ' || c == '\t' || c == '\n')) {
                        if (spaceRun < 0 && !out.isEmpty() && out.charAt(out.length() - 1) != '\n') spaceRun = i;
                    } else {
                        if (spaceRun >= 0) {
                            out.append(' ');
                            for (int k = spaceRun; k < i; k++) ends[k] = out.length();
                            spaceRun = -1;
                        }
                        out.append(c);
                    }
                }
                ends[i] = out.length();
            }
            value = out.toString();
        }

        int index(int offset) {
            int low = 0, high = ends.length - 1;
            while (low < high) {
                int mid = (low + high) >>> 1;
                if (ends[mid] <= offset) low = mid + 1;
                else high = mid;
            }
            return low;
        }

        int fit(int start, int end, float width) {
            return TextNode.fitRange(value, start, end, width, limit -> width(start, limit));
        }

        float width(int start, int end) {
            float total = 0;
            for (int i = index(start); start < end; i++) {
                int next = Math.min(ends[i], end);
                if (next > start) total += measure(spans.get(i).withText(value.substring(start, next)), i).width();
                start = next;
            }
            return total;
        }

        void addLine(int start, int end, float maxWidth, List<List<TextSpan>> result, List<int[]> indices) {
            boolean ellipsis = Float.isFinite(maxWidth) && width(start, end) > maxWidth;
            int first = index(start);
            int last = end == start ? first : index(end - 1);
            if (ellipsis) {
                // Measure the marker in the style of the actual final visible run.
                int candidate = start;
                last = first;
                for (int i = first; candidate < end; i++) {
                    int limit = Math.min(end, ends[i]);
                    if (limit == candidate) continue;
                    float marker = measure(spans.get(i).withText("…"), i).width();
                    if (maxWidth < marker) {
                        if (candidate == start) ellipsis = false;
                        break;
                    }
                    int fit = fit(candidate, limit, maxWidth - marker);
                    if (fit > candidate) last = i;
                    if (fit < limit) {
                        candidate = fit;
                        break;
                    }
                    maxWidth -= width(candidate, limit);
                    candidate = limit;
                }
                end = candidate;
            }
            List<TextSpan> line = new ArrayList<>(last - first + 1);
            int[] map = indices == null ? null : new int[last - first + 1];
            for (int i = first; i <= last; i++) {
                int next = Math.min(end, ends[i]);
                String s = value.substring(start, next);
                if (ellipsis && i == last) s += "…";
                line.add(spans.get(i).withText(s));
                if (map != null) map[i - first] = i;
                start = next;
            }
            result.add(line);
            if (indices != null) indices.add(map);
        }
    }
}
