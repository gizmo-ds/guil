package dev.aika.guil.ui;

final class VisualGeometry {
    static final VisualGeometry IDENTITY = new VisualGeometry(0, 0, 1);
    // Part visuals already include the GCSS origin offset relative to this pivot.
    static final double PART_PIVOT = .5;

    final double x;
    final double y;
    final double scale;

    VisualGeometry(double x, double y, double scale) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(scale) || scale <= 0) {
            throw new IllegalArgumentException("Visual transform overflowed or lost its positive scale");
        }
        this.x = x;
        this.y = y;
        this.scale = scale;
    }

    static VisualGeometry local(UiRect bounds, NodeVisuals visuals) {
        return local(bounds, visuals.displayed, visuals.originX, visuals.originY);
    }

    static VisualGeometry part(UiRect bounds, Visual effect) {
        return local(bounds, effect, PART_PIVOT, PART_PIVOT);
    }

    static VisualGeometry local(UiRect bounds, Visual visual, double originX, double originY) {
        if (visual.x() == 0 && visual.y() == 0 && visual.zoom() == 1) return IDENTITY;
        double pivotX = bounds.left() + bounds.width() * originX;
        double pivotY = bounds.top() + bounds.height() * originY;
        double offset = 1 - visual.zoom();
        return new VisualGeometry(visual.x() + pivotX * offset, visual.y() + pivotY * offset, visual.zoom());
    }

    VisualGeometry append(VisualGeometry local) {
        if (local == IDENTITY) return this;
        if (this == IDENTITY) return local;
        return new VisualGeometry(x + scale * local.x, y + scale * local.y, scale * local.scale);
    }

    double screenX(double localX) { return x + scale * localX; }
    double screenY(double localY) { return y + scale * localY; }
    double localX(double screenX) { return (screenX - x) / scale; }
    double localY(double screenY) { return (screenY - y) / scale; }

    UiRect localClip(UiRect screen) {
        if (this == IDENTITY || screen.isEmpty()) return screen;
        return new UiRect((int) Math.floor(localX(screen.left())), (int) Math.floor(localY(screen.top())),
            (int) Math.ceil(localX(screen.right())), (int) Math.ceil(localY(screen.bottom())));
    }

    UiRect screenRect(UiRect local) {
        if (this == IDENTITY || local.isEmpty()) return local;
        return new UiRect((int) Math.floor(screenX(local.left())), (int) Math.floor(screenY(local.top())),
            (int) Math.ceil(screenX(local.right())), (int) Math.ceil(screenY(local.bottom())));
    }
}
