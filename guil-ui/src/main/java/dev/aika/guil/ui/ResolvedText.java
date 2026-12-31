package dev.aika.guil.ui;

import java.util.List;
import java.util.Objects;

/** Immutable GCSS snapshot. Revisions are local to a text node, not global cache keys. */
public final class ResolvedText {
    private final InlineContent content;
    private final ComputedStyle style;
    private final ResolvedRun[] runs;
    private final long metricsRevision;
    private final long paintRevision;

    private ResolvedText(InlineContent content, ComputedStyle style, ResolvedRun[] runs,
                         long metricsRevision, long paintRevision) {
        this.content = content;
        this.style = style;
        this.runs = runs;
        this.metricsRevision = metricsRevision;
        this.paintRevision = paintRevision;
    }

    public InlineContent content() { return content; }
    public ComputedStyle style() { return style; }
    public int runCount() { return runs.length; }
    public ResolvedRun run(int index) { return runs[index]; }
    public long metricsRevision() { return metricsRevision; }
    public long paintRevision() { return paintRevision; }

    static ResolvedText resolve(UiNode block, InlineContent content, ResolvedText previous, boolean invalidate) {
        ComputedStyle base = block.computedStyle();
        Float baseSize = base.values().property("font-size", Float.class);
        float natural = 0;
        boolean metrics = invalidate || previous == null || previous.content != content || metricsChanged(base, previous.style);
        boolean paint = metrics || !base.sameValues(previous.style);
        List<InlineContent.Element> elements = content.elements();
        UiNode[] nodes = new UiNode[elements.size()];
        boolean[] colored = new boolean[elements.size()];
        for (int i = 0; i < nodes.length; i++) {
            var element = elements.get(i);
            int parent = element.parentIndex();
            nodes[i] = GcssStyleResolver.inline(block, parent < 0 ? block : nodes[parent], element.type());
            colored[i] = parent >= 0 && colored[parent] || nodes[i].computedStyle().specified("color");
        }
        ResolvedRun[] runs = new ResolvedRun[content.runs().size()];
        boolean wordStart = true;
        for (int i = 0; i < runs.length; i++) {
            var run = content.runs().get(i);
            int index = run.elementIndex();
            ComputedStyle computed = index < 0 ? base : nodes[index].computedStyle();
            UiStyle style = computed.values();
            if (!metrics && metricsChanged(computed, previous.run(i).style())) metrics = true;
            if (!paint && !computed.sameValues(previous.run(i).style())) paint = true;
            String text = run.span().text();
            TextSpan span = GcssTypography.span(style, run.span()).withText(GcssTypography.transform(style, text, wordStart));
            if (!text.isEmpty()) wordStart = !Character.isLetterOrDigit(text.codePointBefore(text.length()));
            if (span.color() == null || index >= 0 && colored[index]) {
                if (style.textColor() != null) span = span.withColor(style.textColor());
            }
            Integer lines = style.property("text-decoration-line", Integer.class);
            if (lines != null) {
                if ((lines & 1) != 0) span = span.withUnderline(true);
                if ((lines & 2) != 0) span = span.withStrikethrough(true);
            }
            float ratio = 1;
            Float size = style.property("font-size", Float.class);
            if (index >= 0 && !Objects.equals(size, baseSize)) {
                if (!metrics) {
                    ratio = previous.run(i).relativeScale();
                } else {
                    if ((baseSize == null || size == null) && natural == 0) natural = block.runtime.textMeasurer().lineHeight();
                    float denominator = baseSize == null ? natural : baseSize;
                    if (denominator != 0) ratio = (size == null ? natural : size) / denominator;
                }
            }
            if (!paint && !span.equals(previous.run(i).span())) paint = true;
            runs[i] = new ResolvedRun(i, span, computed, ratio);
        }
        return new ResolvedText(content, base, runs,
            previous == null ? 1 : previous.metricsRevision + (metrics ? 1 : 0),
            previous == null ? 1 : previous.paintRevision + (metrics || paint ? 1 : 0));
    }

    private static boolean metricsChanged(ComputedStyle a, ComputedStyle b) {
        return GcssTypography.changed(a.values(), b.values()) || a.layoutDiffers(b);
    }
}
