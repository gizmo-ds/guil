package dev.aika.guil.ui;

import java.util.List;

/** A single, non-wrapping line painted inside a switch's virtual track. */
final class SwitchLabel {
    final TextContent content;
    private List<TextSpan> spans;
    private int[] widths;
    private int[] rtlOffsets;
    private int width;
    private int height;
    private float scale;

    SwitchLabel(TextContent content) { this.content = content; }

    int width() { return Math.round(width * scale); }
    int height() { return Math.round(height * scale); }

    void measure(TextMeasurer measurer, UiStyle style) {
        scale = GcssTypography.scale(style, measurer);
        if (content instanceof HostText host) {
            var size = UiNode.validateSize(host.measure(Float.POSITIVE_INFINITY, false, style), "HostText.measure");
            width = Math.round(size.width());
            height = Math.round(size.height());
            return;
        }
        List<TextSpan> source = ((RichText) content).spans();
        if (widths == null) widths = new int[source.size()];
        rtlOffsets = null;
        width = height = 0;
        spans = source;
        boolean wordStart = true;
        for (int i = 0; i < source.size(); i++) {
            TextSpan original = source.get(i);
            String text = original.text();
            TextSpan span = GcssTypography.span(style, original).withText(GcssTypography.transform(style, text, wordStart));
            if (!text.isEmpty()) wordStart = !Character.isLetterOrDigit(text.codePointBefore(text.length()));
            if (span != original) {
                if (spans == source) spans = new java.util.ArrayList<>(source);
                spans.set(i, span);
            }
            var size = GcssTypography.measure(measurer, style, span, scale);
            widths[i] = Math.round(size.width());
            width += widths[i];
            height = Math.max(height, Math.round(size.height()));
        }
    }

    void paint(PaintContext context, UiStyle style, UiRect area, UiRect clip) {
        if (scale == 0) return;
        int left = area.left() + (area.width() - width()) / 2;
        int top = area.top() + (area.height() - height()) / 2;
        int color = style.textColor() != null ? style.textColor() : context.textColor();
        boolean shadow = style.textShadow() != null ? style.textShadow() : context.textShadow();
        PaintCanvas canvas = context.canvas();
        PaintCanvas backend = scale == 1 ? null : TextScale.requireTransforms(canvas);
        canvas.pushClip(clip.left(), clip.top(), clip.right(), clip.bottom());
        try {
            if (backend != null) backend.pushTransform(TextScale.translate(left, scale), TextScale.translate(top, scale), scale, 1);
            try {
                if (content instanceof HostText host) {
                    UiRect box = new UiRect(left, top, left + width, top + height);
                    VisualGeometry local = backend == null ? VisualGeometry.IDENTITY
                        : new VisualGeometry(TextScale.translate(left, scale), TextScale.translate(top, scale), scale);
                    PaintCanvas target = backend == null ? canvas : new TransformedPaintCanvas(backend, context.node().geometry.append(local));
                    var label = new PaintContext(target, context.node(), box, local.localClip(clip).intersect(box),
                        context.hovered(), context.focused(), context.pressed(), context.disabled(), local.localX(context.mouseX()),
                        local.localY(context.mouseY()), color, shadow, context.nanoTime(), context.theme(), context.opacity(), context.focusVisible());
                    host.paint(label, box, false, TextHorizontalAlign.CENTER);
                } else {
                    boolean rtl = spans.size() > 1 && context.node().isRtl();
                    if (rtl && rtlOffsets == null) rtlOffsets = TextNode.rtlOffsets(spans, widths, width);
                    int x = left;
                    for (int i = 0; i < spans.size(); i++) {
                        if (rtl) x = left + rtlOffsets[i];
                        GcssTypography.draw(canvas, style, spans.get(i), x, top, widths[i], height,
                            color, shadow, scale, context.node().runtime.textMeasurer());
                        x += widths[i];
                    }
                }
            } finally {
                if (backend != null) backend.popTransform();
            }
        } finally {
            canvas.popClip();
        }
    }
}
