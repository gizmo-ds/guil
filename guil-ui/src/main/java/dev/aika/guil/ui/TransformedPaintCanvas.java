package dev.aika.guil.ui;

/** Keeps painter-supplied clips in the same coordinate system as drawing primitives. */
final class TransformedPaintCanvas implements PaintCanvas {
    private final PaintCanvas backend;
    private final VisualGeometry geometry;

    TransformedPaintCanvas(PaintCanvas backend, VisualGeometry geometry) {
        this.backend = backend;
        this.geometry = geometry;
    }

    @Override
    public <T> T unwrap(Class<T> type) { return type.isInstance(this) ? type.cast(this) : backend.unwrap(type); }

    @Override
    public void fillRect(int left, int top, int right, int bottom, int argb) {
        backend.fillRect(left, top, right, bottom, argb);
    }

    @Override
    public void strokePolyline(double[] xy, int pointCount, double width, int argb) {
        backend.strokePolyline(xy, pointCount, width, argb);
    }

    @Override
    public void drawText(String text, int x, int y, int argb) {
        backend.drawText(text, x, y, argb);
    }

    @Override
    public void drawText(String text, int x, int y, int argb, boolean shadow) {
        backend.drawText(text, x, y, argb, shadow);
    }

    @Override
    public void drawSpan(TextSpan span, int x, int y, int argb) {
        backend.drawSpan(span, x, y, argb);
    }

    @Override
    public void drawSpan(TextSpan span, int x, int y, int argb, boolean shadow) {
        backend.drawSpan(span, x, y, argb, shadow);
    }

    @Override
    public void pushClip(int left, int top, int right, int bottom) {
        UiRect screen = geometry.screenRect(new UiRect(left, top, right, bottom));
        backend.pushClip(screen.left(), screen.top(), screen.right(), screen.bottom());
    }

    @Override
    public void popClip() { backend.popClip(); }

    static PaintCanvas backend(PaintCanvas canvas) {
        return canvas instanceof TransformedPaintCanvas transformed ? transformed.backend : canvas;
    }
}
