package dev.aika.guil.ui;

/** Maps painter clips to viewport coordinates and applies opacity on primitive-only backends. */
final class TransformedPaintCanvas implements PaintCanvas {
    private final PaintCanvas backend;
    private final VisualGeometry geometry;
    private final double opacity;

    TransformedPaintCanvas(PaintCanvas backend, VisualGeometry geometry) {
        this(backend, geometry, 1.0);
    }

    TransformedPaintCanvas(PaintCanvas backend, VisualGeometry geometry, double opacity) {
        this.backend = backend;
        this.geometry = geometry;
        this.opacity = opacity;
    }

    private int color(int argb) {
        if (opacity == 1.0) return argb;
        return (int) Math.round((argb >>> 24) * opacity) << 24 | (argb & 0xffffff);
    }

    @Override
    public <T> T unwrap(Class<T> type) { return type.isInstance(this) ? type.cast(this) : backend.unwrap(type); }

    @Override
    public void fillRect(int left, int top, int right, int bottom, int argb) {
        backend.fillRect(left, top, right, bottom, color(argb));
    }

    @Override
    public void fillCheckerboard(UiRect bounds, int tileSize, int baseArgb, int tileArgb) {
        backend.fillCheckerboard(bounds, tileSize, color(baseArgb), color(tileArgb));
    }

    @Override
    public void fillGradientRect(int left, int top, int right, int bottom,
                                 int startColor, int endColor, boolean horizontal) {
        if (opacity == 1.0) {
            backend.fillGradientRect(left, top, right, bottom, startColor, endColor, horizontal);
        } else {
            // Apply opacity after interpolation: rounding the endpoint alphas first changes the gradient.
            PaintCanvas.super.fillGradientRect(left, top, right, bottom, startColor, endColor, horizontal);
        }
    }

    @Override
    public void fillLinearGradient(UiRect clip, LinearGradient gradient) {
        if (opacity == 1.0) backend.fillLinearGradient(clip, gradient);
        else PaintCanvas.super.fillLinearGradient(clip, gradient);
    }

    @Override
    public void fillBoxShadow(UiRect clip, BoxShadow shadow) {
        if (opacity == 1.0) backend.fillBoxShadow(clip, shadow);
        else PaintCanvas.super.fillBoxShadow(clip, shadow);
    }

    @Override
    public void fillCircle(double cx, double cy, double radius, int argb) {
        backend.fillCircle(cx, cy, radius, color(argb));
    }

    @Override
    public void fillRing(double cx, double cy, double innerRadius, double outerRadius, int argb) {
        backend.fillRing(cx, cy, innerRadius, outerRadius, color(argb));
    }

    @Override
    public void fillRoundedRect(int left, int top, int right, int bottom, double radius, int argb) {
        backend.fillRoundedRect(left, top, right, bottom, radius, color(argb));
    }

    @Override
    public void strokeRoundedRect(int left, int top, int right, int bottom, double radius, double width, int argb) {
        backend.strokeRoundedRect(left, top, right, bottom, radius, width, color(argb));
    }

    @Override
    public void strokePolyline(double[] xy, int pointCount, double width, int argb) {
        backend.strokePolyline(xy, pointCount, width, color(argb));
    }

    @Override
    public void drawText(String text, int x, int y, int argb, boolean shadow) {
        backend.drawText(text, x, y, color(argb), shadow);
    }

    @Override
    public void drawSpan(TextSpan span, int x, int y, int argb, boolean shadow) {
        if (opacity != 1.0 && span.color() != null) span = span.withColor(color(span.color()));
        backend.drawSpan(span, x, y, color(argb), shadow);
    }

    @Override
    public void pushClip(int left, int top, int right, int bottom) {
        if (geometry == VisualGeometry.IDENTITY) {
            backend.pushClip(left, top, right, bottom);
            return;
        }
        UiRect screen = geometry.screenRect(new UiRect(left, top, right, bottom));
        backend.pushClip(screen.left(), screen.top(), screen.right(), screen.bottom());
    }

    @Override
    public void popClip() { backend.popClip(); }

    static PaintCanvas backend(PaintCanvas canvas) {
        while (canvas instanceof TransformedPaintCanvas transformed) canvas = transformed.backend;
        return canvas;
    }
}
