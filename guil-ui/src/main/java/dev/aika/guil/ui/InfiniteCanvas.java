package dev.aika.guil.ui;

/**
 * Clipped viewport with an unbounded world. Drag the background to pan; the wheel zooms
 * around the pointer. Requires a transform-capable host. As with other visuals, render
 * before hit testing a changed camera. Create one instance per view via {@link Ui#infiniteCanvas()}.
 */
public final class InfiniteCanvas extends CustomNode {
    private final UiNode world;
    private double panX, panY, zoom = 1;
    private double originX, originY;

    InfiniteCanvas(UiNode world) {
        this.world = world.styleType("canvas-world").defaultStyle(s -> s.absolute().inset(0)).transformOrigin(0, 0);
        styleType("infinite-canvas").defaultStyle(s -> s.relative().fill().clip());
        add(world);
        onDrag(0, (x, y, dx, dy) -> panBy(dx, dy));
    }

    /** The transformed layer. Add fixed overlays to the canvas itself, after this layer. */
    public UiNode world() { return world; }
    public double panX() { return panX; }
    public double panY() { return panY; }
    public double zoom() { return zoom; }

    /** World coordinate of the local layout origin. Zero for non-virtual canvases. */
    public double originX() { return originX; }
    public double originY() { return originY; }

    /** Inverse projection from host coordinates, including transforms outside this viewport. */
    public double worldX(double hostX) { return world.localX(hostX) - world.bounds.left() + originX; }
    public double worldY(double hostY) { return world.localY(hostY) - world.bounds.top() + originY; }
    public double hostFromWorldX(double x) { return world.hostX(world.bounds.left() + (x - originX)); }
    public double hostFromWorldY(double y) { return world.hostY(world.bounds.top() + (y - originY)); }

    /** Project a world child's untransformed layout coordinate for a painter on the viewport. */
    public double projectX(double layoutX) { return panX + zoom * originX + (1 - zoom) * world.bounds.left() + zoom * layoutX; }
    public double projectY(double layoutY) { return panY + zoom * originY + (1 - zoom) * world.bounds.top() + zoom * layoutY; }

    /** Translate in viewport pixels, independent of zoom. */
    public void panBy(double dx, double dy) { camera(panX + dx, panY + dy, zoom); }

    /** Set the absolute translation and scale (0.001 to 1024). Only virtual worlds rebase near the camera. */
    public void camera(double x, double y, double scale) {
        checkMutation();
        // Reject scales the visual would clamp: the camera and the rendered projection must agree.
        if (!Double.isFinite(x) || !Double.isFinite(y) || !(scale >= VisualMotion.MIN_SCALE && scale <= VisualMotion.MAX_SCALE)) {
            throw new IllegalArgumentException("Camera requires finite coordinates and a scale in ["
                + VisualMotion.MIN_SCALE + ", " + VisualMotion.MAX_SCALE + "]");
        }
        double ox = originX, oy = originY;
        if (world instanceof CanvasWindow<?>) {
            // Keep pixel precision in float layout without rewriting positions on every pan.
            if (Math.abs(-x / scale - ox) > 0x1p20) ox = Math.rint(-x / scale);
            if (Math.abs(-y / scale - oy) > 0x1p20) oy = Math.rint(-y / scale);
        }
        double tx = x + ox * scale, ty = y + oy * scale;
        world.visual(v -> v.translateX(tx).translateY(ty).scale(scale));
        panX = x;
        panY = y;
        zoom = scale;
        if (world instanceof CanvasWindow<?> && runtime != null) {
            // A query and hit test may run between pointer events, before the next paint.
            world.visuals.resolve(world, runtime.themeFor(world), false, false, false, runtime.nanoTime());
            if (world.visuals.publish()) runtime.markBoundsDirty();
        }
        if (ox != originX || oy != originY) {
            originX = ox;
            originY = oy;
            invalidateItems(); // A jump may leave the local visual transform unchanged.
        }
    }

    /** Apply the default wheel gesture at a host position. Returns false for horizontal-only scrolling. */
    public boolean zoomOnScroll(double hostX, double hostY, double dy) {
        if (dy == 0) return false;
        double next = Math.max(0.25, Math.min(3, zoom * Math.pow(1.2, dy)));
        double factor = 1 - next / zoom;
        double px = localX(hostX) - world.bounds.left();
        double py = localY(hostY) - world.bounds.top();
        camera(panX + (px - panX) * factor, panY + (py - panY) * factor, next);
        return true;
    }

    /** Request a new query before the next layout, paint or hit test after a source change. */
    public void invalidateItems() {
        checkMutation();
        if (!(world instanceof CanvasWindow<?> window)) throw new IllegalStateException("No canvas item source");
        window.invalidate();
    }

    /** Reconcile a source change immediately against the last queried window, if mounted. */
    public void refreshItems() {
        checkMutation();
        if (!(world instanceof CanvasWindow<?> window)) throw new IllegalStateException("No canvas item source");
        window.refresh(this);
    }

    @Override boolean isScrollable() { return true; }

    @Override boolean onMouseScroll(double x, double y, double dx, double dy) {
        return super.onMouseScroll(x, y, dx, dy) || zoomOnScroll(hostX(x), hostY(y), dy);
    }
}
