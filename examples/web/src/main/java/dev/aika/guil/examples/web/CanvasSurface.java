package dev.aika.guil.examples.web;

import dev.aika.guil.Size;
import dev.aika.guil.ui.PaintCanvas;
import dev.aika.guil.ui.TextMeasurer;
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
        context.setTransform((double) pixelsWide / width, 0, 0, (double) pixelsHigh / height, 0, 0);
        context.clearRect(0, 0, width, height);
        context.setFont(FONT);
    }

    @Override
    public Size measure(String text) {
        return new Size((float) context.measureText(text).getWidth(), lineHeight);
    }

    @Override
    public void fillRect(int left, int top, int right, int bottom, int argb) {
        context.setFillStyle(cssColor(argb));
        context.fillRect(left, top, right - left, bottom - top);
    }

    @Override
    public void drawText(String text, int x, int y, int argb, boolean shadow) {
        if (shadow) {
            context.setFillStyle(cssColor(argb & 0xFF000000));
            context.fillText(text, x + 1, y + ascent + 1);
        }
        context.setFillStyle(cssColor(argb));
        context.fillText(text, x, y + ascent);
    }

    @Override
    public void pushClip(int left, int top, int right, int bottom) {
        context.save();
        context.beginPath();
        context.rect(left, top, right - left, bottom - top);
        context.clip();
    }

    @Override
    public void popClip() {
        context.restore();
    }

    private static String cssColor(int argb) {
        long rgba = (Integer.toUnsignedLong(argb) & 0xFFFFFF) << 8 | (argb >>> 24);
        return "#" + Long.toHexString(0x100000000L | rgba).substring(1);
    }
}
