package dev.aika.guil.ui;

import dev.aika.guil.ui.animation.Visual;

final class VisualGeometry {
    static final VisualGeometry IDENTITY = new VisualGeometry(0, 0, 1);

    final double x;
    final double y;
    final double scale;

    VisualGeometry(double x, double y, double scale) {
        this.x = x;
        this.y = y;
        this.scale = scale;
    }

    static VisualGeometry local(UiRect bounds, Visual visual) {
        if (visual.x() == 0 && visual.y() == 0 && visual.zoom() == 1) return IDENTITY;
        double centerX = bounds.left() + bounds.width() * 0.5;
        double centerY = bounds.top() + bounds.height() * 0.5;
        double offset = 1 - visual.zoom();
        return new VisualGeometry(visual.x() + centerX * offset, visual.y() + centerY * offset, visual.zoom());
    }

    VisualGeometry append(VisualGeometry local) {
        if (local == IDENTITY) return this;
        if (this == IDENTITY) return local;
        return new VisualGeometry(x + scale * local.x, y + scale * local.y, scale * local.scale);
    }

    double localX(double screenX) { return (screenX - x) / scale; }
    double localY(double screenY) { return (screenY - y) / scale; }

    UiRect localClip(UiRect screen) {
        if (this == IDENTITY || screen.isEmpty()) return screen;
        return new UiRect((int) Math.floor(localX(screen.left())), (int) Math.floor(localY(screen.top())),
            (int) Math.ceil(localX(screen.right())), (int) Math.ceil(localY(screen.bottom())));
    }

    UiRect screenRect(UiRect local) {
        if (this == IDENTITY || local.isEmpty()) return local;
        return new UiRect((int) Math.floor(x + scale * local.left()), (int) Math.floor(y + scale * local.top()),
            (int) Math.ceil(x + scale * local.right()), (int) Math.ceil(y + scale * local.bottom()));
    }
}
