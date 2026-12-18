package dev.aika.guil.examples.web;

import dev.aika.guil.Size;
import dev.aika.guil.ui.PaintCanvas;
import dev.aika.guil.ui.TextMeasurer;
import dev.aika.guil.ui.TextSpan;
import org.teavm.jso.JSBody;
import org.teavm.jso.browser.Window;
import org.teavm.jso.canvas.CanvasRenderingContext2D;
import org.teavm.jso.canvas.TextMetrics;
import org.teavm.jso.dom.html.HTMLCanvasElement;

final class CanvasSurface implements PaintCanvas, TextMeasurer {
    private static final String FONT = "13px system-ui, sans-serif";

    private final HTMLCanvasElement canvas;
    private final CanvasRenderingContext2D context;
    private final double ascent;
    private final float lineHeight;
    private double viewportScaleX;
    private double viewportScaleY;

    CanvasSurface(HTMLCanvasElement canvas) {
        this.canvas = canvas;
        context = (CanvasRenderingContext2D) canvas.getContext("2d");
        if (context == null) throw new IllegalStateException("Canvas 2D is unavailable");
        context.setFont(FONT);
        TextMetrics metrics = context.measureText("Ag");
        ascent = metrics.getFontBoundingBoxAscent();
        lineHeight = (float) Math.ceil(ascent + metrics.getFontBoundingBoxDescent());
    }

    void prepareFrame(int width, int height) {
        double ratio = Window.current().getDevicePixelRatio();
        int pixelsWide = Math.max(1, (int) Math.round(width * ratio));
        int pixelsHigh = Math.max(1, (int) Math.round(height * ratio));
        if (canvas.getWidth() != pixelsWide) canvas.setWidth(pixelsWide);
        if (canvas.getHeight() != pixelsHigh) canvas.setHeight(pixelsHigh);
        viewportScaleX = (double) pixelsWide / width;
        viewportScaleY = (double) pixelsHigh / height;
        context.setTransform(viewportScaleX, 0, 0, viewportScaleY, 0, 0);
        context.clearRect(0, 0, width, height);
        context.setFont(FONT);
    }

    @Override
    public Size measure(String text) {
        return new Size((float) context.measureText(text).getWidth(), lineHeight);
    }

    @Override public float lineHeight() { return lineHeight; }

    @Override
    public Size measure(TextSpan span) {
        if (!styledFont(span)) return measure(span.text());
        context.setFont(font(span));
        try {
            TextMetrics metrics = context.measureText(span.text());
            return new Size((float) metrics.getWidth(),
                (float) Math.ceil(metrics.getFontBoundingBoxAscent() + metrics.getFontBoundingBoxDescent()));
        } finally {
            context.setFont(FONT);
        }
    }

    private static boolean styledFont(TextSpan span) {
        return span.italic() || span.fontWeight() != 400 || span.fontFamily() != null;
    }

    private static String font(TextSpan span) {
        return (span.italic() ? "italic " : "") + span.fontWeight() + " "
            + (span.fontFamily() == null ? FONT : "13px " + span.fontFamily());
    }

    @Override
    public void fillRect(int left, int top, int right, int bottom, int argb) {
        context.setFillStyle(cssColor(argb));
        context.fillRect(left, top, right - left, bottom - top);
    }

    @Override
    public void drawText(String text, int x, int y, int argb, boolean shadow) {
        paintText(text, x, y + ascent, argb, shadow);
    }

    @Override
    public void drawSpan(TextSpan span, int x, int y, int fallbackArgb, boolean shadow) {
        int argb = span.color() != null ? span.color() : fallbackArgb;
        boolean styled = styledFont(span);
        if (!styled && !span.underline() && !span.strikethrough()) {
            drawText(span.text(), x, y, argb, shadow);
            return;
        }
        if (styled) context.setFont(font(span));
        try {
            var metrics = context.measureText(span.text());
            double baseline = y + metrics.getFontBoundingBoxAscent();
            paintText(span.text(), x, baseline, argb, shadow);
            if (span.underline()) context.fillRect(x, baseline + 1, metrics.getWidth(), 1);
            if (span.strikethrough()) context.fillRect(x, (y + baseline) / 2, metrics.getWidth(), 1);
        } finally {
            if (styled) context.setFont(FONT);
        }
    }

    private void paintText(String text, int x, double baseline, int argb, boolean shadow) {
        if (shadow) {
            context.setFillStyle(cssColor(argb & 0xFF000000));
            context.fillText(text, x + 1, baseline + 1);
        }
        context.setFillStyle(cssColor(argb));
        context.fillText(text, x, baseline);
    }

    @Override public boolean supportsTransforms() { return true; }

    @Override
    public void pushTransform(double translateX, double translateY, double scale, double opacity) {
        context.save();
        context.translate(translateX, translateY);
        context.scale(scale, scale);
        context.setGlobalAlpha(context.getGlobalAlpha() * opacity);
    }

    @Override public void popTransform() { context.restore(); }

    @Override
    public void pushClip(int left, int top, int right, int bottom) {
        context.save();
        viewportClip(context, viewportScaleX, viewportScaleY, left, top, right - left, bottom - top);
    }

    @JSBody(params = {"ctx", "sx", "sy", "x", "y", "w", "h"}, script = """
        const local = ctx.getTransform();
        ctx.setTransform(sx, 0, 0, sy, 0, 0);
        ctx.beginPath();
        ctx.rect(x, y, w, h);
        ctx.clip();
        ctx.setTransform(local);
        """)
    private static native void viewportClip(CanvasRenderingContext2D context, double sx, double sy,
                                            int x, int y, int w, int h);

    @Override
    public void popClip() {
        context.restore();
    }

    private static String cssColor(int argb) {
        long rgba = (Integer.toUnsignedLong(argb) & 0xFFFFFF) << 8 | (argb >>> 24);
        return "#" + Long.toHexString(0x100000000L | rgba).substring(1);
    }
}
