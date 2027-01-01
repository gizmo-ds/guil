package dev.aika.guil.ui;

import dev.aika.guil.Size;

import java.util.List;

/** Non-wrapping, non-editable text for editor labels and switch tracks. */
final class SingleLineLabel {
    final TextContent content;
    private List<TextSpan> spans;
    private int[] widths;
    private int[] rtlOffsets;
    private int width;
    private int height;
    private float scale;
    float measuredWidth;
    private float measuredHeight;

    SingleLineLabel(TextContent content) { this.content = content; }

    int width() { return Math.round(measuredWidth); }
    int height() { return Math.round(measuredHeight); }

    // Editors keep fractional host metrics and use the editor's natural line for rich text.
    SingleLineLabel(TextContent content, TextMeasurer measurer, UiStyle style, float scale, float naturalHeight) {
        this(content);
        this.scale = scale;
        if (content instanceof HostText host) {
            Size size = measureHost(host, style);
            measuredWidth = size.width() * scale;
            measuredHeight = size.height() * scale;
        } else {
            measureSpans(measurer, style);
            height = Math.round(naturalHeight);
            measuredWidth = width * scale;
            measuredHeight = naturalHeight * scale;
        }
    }

    void measureTrack(TextMeasurer measurer, UiStyle style) {
        scale = GcssTypography.scale(style, measurer);
        if (content instanceof HostText host) {
            var size = measureHost(host, style);
            width = Math.round(size.width());
            height = Math.round(size.height());
        } else {
            measureSpans(measurer, style);
        }
        measuredWidth = width * scale;
        measuredHeight = height * scale;
    }

    private static Size measureHost(HostText host, UiStyle style) {
        return UiNode.validateSize(host.measure(Float.POSITIVE_INFINITY, false, style), "HostText.measure");
    }

    private void measureSpans(TextMeasurer measurer, UiStyle style) {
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

    void paintCentered(PaintContext context, UiStyle style, UiRect area, UiRect clip) {
        if (scale == 0) return;
        int left = area.left() + (area.width() - width()) / 2;
        int top = area.top() + (area.height() - height()) / 2;
        int color = style.textColor() != null ? style.textColor() : context.textColor();
        boolean shadow = style.textShadow() != null ? style.textShadow() : context.textShadow();
        paint(context, style, left, top, color, shadow, null, clip);
    }

    void paintEditor(PaintContext context, UiStyle style, UiRect area, int top, int color) {
        if (scale == 0) return;
        paint(context, style, area.left(), top, color, context.textShadow(), area, null);
    }

    // The editor already clips its viewport. Only the track supplies a separate reveal clip.
    private void paint(PaintContext context, UiStyle style, int left, int top, int color, boolean shadow,
                       UiRect editor, UiRect clip) {
        PaintCanvas canvas = context.canvas();
        PaintCanvas backend = scale == 1 ? null : TextScale.requireTransforms(canvas);
        if (clip != null) canvas.pushClip(clip.left(), clip.top(), clip.right(), clip.bottom());
        try {
            if (backend != null) backend.pushTransform(TextScale.translate(left, scale), TextScale.translate(top, scale), scale, 1);
            try {
                TextHorizontalAlign align = editor == null ? TextHorizontalAlign.CENTER
                    : GcssTypography.align(style, TextHorizontalAlign.START);
                int available = editor == null ? width : Math.round(editor.width() / scale);
                if (content instanceof HostText host) {
                    VisualGeometry local = backend == null ? VisualGeometry.IDENTITY
                        : new VisualGeometry(TextScale.translate(left, scale), TextScale.translate(top, scale), scale);
                    PaintCanvas target = backend == null ? canvas : new TransformedPaintCanvas(backend, context.node().geometry.append(local));
                    int h = editor == null ? height : Math.round((editor.bottom() - top) / scale);
                    UiRect box = new UiRect(left, top, left + available, top + h);
                    UiRect bounds = editor == null ? box : local.localClip(context.bounds());
                    UiRect visible = editor == null ? local.localClip(clip).intersect(box) : local.localClip(context.visibleBounds());
                    var label = new PaintContext(target, context.node(), bounds, visible,
                        context.hovered(), context.focused(), context.pressed(), context.disabled(), local.localX(context.mouseX()),
                        local.localY(context.mouseY()), color, shadow, context.nanoTime(), context.theme(), context.opacity(),
                        context.focusVisible(), editor == null ? null : context.part());
                    host.paint(label, box, false, align.physical(context.node().isRtl()));
                } else {
                    if (editor != null) left += align.offset(available - width, context.node().isRtl());
                    boolean rtl = spans.size() > 1 && context.node().isRtl();
                    if (rtl && rtlOffsets == null) {
                        var runs = editor == null ? spans : ((RichText) content).spans();
                        rtlOffsets = TextNode.rtlOffsets(runs, widths, width);
                    }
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
            if (clip != null) canvas.popClip();
        }
    }
}
