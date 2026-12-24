package dev.aika.guil.ui;

import dev.aika.guil.Node;

import java.util.Objects;

/**
 * Clipped viewport with an unbounded world. Drag the background to pan; the wheel zooms
 * around the pointer. Requires a transform-capable host. Camera changes are available to
 * coordinate queries and hit testing before the next paint. Create one instance per view
 * via {@link Ui#infiniteCanvas()}.
 */
public final class InfiniteCanvas extends CustomControl<InfiniteCanvas> {
    @Override
    InfiniteCanvas self() { return this; }

    private final UiNode world;
    private double panX, panY, zoom = 1;
    private double originX, originY;
    private WheelZoom wheelZoom = WheelZoom.DEFAULT;

    /** Wheel-only zoom bounds and multiplier per notch. Programmatic camera moves are independent. */
    public record WheelZoom(double min, double max, double factor) {
        public static final WheelZoom DEFAULT = new WheelZoom(0.25, 3, 1.2);

        public WheelZoom {
            if (!(min >= VisualMotion.MIN_SCALE && min <= max && max <= VisualMotion.MAX_SCALE)) {
                throw new IllegalArgumentException("Wheel zoom requires " + VisualMotion.MIN_SCALE
                    + " <= min <= max <= " + VisualMotion.MAX_SCALE);
            }
            if (!Double.isFinite(factor) || factor <= 1) {
                throw new IllegalArgumentException("Wheel zoom factor must be finite and greater than one");
            }
        }
    }

    InfiniteCanvas(UiNode world) {
        super(Node.leaf(), null);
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

    public WheelZoom wheelZoom() { return wheelZoom; }

    /** Configures subsequent wheel gestures without moving the current camera. */
    public InfiniteCanvas wheelZoom(double min, double max, double factor) {
        return wheelZoom(new WheelZoom(min, max, factor));
    }

    public InfiniteCanvas wheelZoom(WheelZoom settings) {
        checkMutation();
        wheelZoom = Objects.requireNonNull(settings, "settings must not be null");
        return this;
    }

    /** World coordinate of the local layout origin. Zero for non-virtual canvases. */
    public double originX() { return originX; }
    public double originY() { return originY; }

    @Override void beforeChildBounds() {
        // The initial window needs the camera and the world's bindings, attached after onMount.
        world.visuals.publish(world);
    }

    private VisualGeometry localProjection() {
        if (runtime != null) return runtime.currentLocalGeometry(world);
        NodeVisuals visuals = world.visuals;
        return VisualGeometry.local(world.bounds, visuals.base, visuals.originX, visuals.originY);
    }

    private VisualGeometry worldProjection() {
        return runtime == null ? localProjection() : runtime.currentGeometry(world);
    }

    /** Inverse projection from host coordinates, including transforms outside this viewport. */
    public double worldX(double hostX) { return worldProjection().localX(hostX) - world.bounds.left() + originX; }
    public double worldY(double hostY) { return worldProjection().localY(hostY) - world.bounds.top() + originY; }
    public double hostFromWorldX(double x) { return worldProjection().screenX(world.bounds.left() + (x - originX)); }
    public double hostFromWorldY(double y) { return worldProjection().screenY(world.bounds.top() + (y - originY)); }

    /** Project a world child's untransformed layout coordinate for a painter on the viewport. */
    public double projectX(double layoutX) { return localProjection().screenX(layoutX); }
    public double projectY(double layoutY) { return localProjection().screenY(layoutY); }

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
        if (runtime != null) runtime.publishCamera(world);
        if (ox != originX || oy != originY) {
            originX = ox;
            originY = oy;
            invalidateItems(); // A jump may leave the local visual transform unchanged.
        }
    }

    /** Apply the configured wheel gesture at a host position. Returns false for horizontal-only scrolling. */
    public boolean zoomOnScroll(double hostX, double hostY, double dy) {
        if (dy == 0) return false;
        // A programmatic zoom can already be outside the wheel range. Never reverse the gesture.
        if ((dy > 0 && zoom >= wheelZoom.max) || (dy < 0 && zoom <= wheelZoom.min)) return true;
        double next = Math.max(wheelZoom.min, Math.min(wheelZoom.max, zoom * Math.pow(wheelZoom.factor, dy)));
        if (next == zoom) return true;
        double factor = 1 - next / zoom;
        VisualGeometry viewport = runtime == null ? geometry : runtime.currentGeometry(this);
        double px = viewport.localX(hostX) - world.bounds.left();
        double py = viewport.localY(hostY) - world.bounds.top();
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
