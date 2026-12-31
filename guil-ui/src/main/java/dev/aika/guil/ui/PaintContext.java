package dev.aika.guil.ui;

/**
 * Render state for a node or part. Bounds, cursor and canvas coordinates share the same
 * untransformed space. Canvas drawing already applies the accumulated opacity. Native drawing
 * through {@link PaintCanvas#unwrap(Class)} should apply it only if the backend does not.
 */
public final class PaintContext {
    private final PaintCanvas canvas;
    private final UiNode node;
    private final UiRect bounds, visibleBounds;
    private final boolean hovered, focused, pressed, disabled, textShadow, focusVisible;
    private final double mouseX, mouseY, opacity;
    private final int textColor;
    private final long nanoTime;
    private final UiTheme theme;
    private final StylePart part;
    private CustomPainter next, fallback;

    PaintContext(PaintCanvas canvas, UiNode node, UiRect bounds, UiRect visibleBounds,
                 boolean hovered, boolean focused, boolean pressed, boolean disabled,
                 double mouseX, double mouseY, int textColor, boolean textShadow,
                 long nanoTime, UiTheme theme, double opacity, boolean focusVisible) {
        this(canvas, node, bounds, visibleBounds, hovered, focused, pressed, disabled, mouseX, mouseY,
            textColor, textShadow, nanoTime, theme, opacity, focusVisible, null);
    }

    PaintContext(PaintCanvas canvas, UiNode node, UiRect bounds, UiRect visibleBounds,
                 boolean hovered, boolean focused, boolean pressed, boolean disabled,
                 double mouseX, double mouseY, int textColor, boolean textShadow,
                 long nanoTime, UiTheme theme, double opacity, boolean focusVisible, StylePart part) {
        this.canvas = canvas;
        this.node = node;
        this.bounds = bounds;
        this.visibleBounds = visibleBounds;
        this.hovered = hovered;
        this.focused = focused;
        this.pressed = pressed;
        this.disabled = disabled;
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        this.textColor = textColor;
        this.textShadow = textShadow;
        this.nanoTime = nanoTime;
        this.theme = theme;
        this.opacity = opacity;
        this.focusVisible = focusVisible;
        this.part = part;
    }

    PaintContext withPart(StylePart part) {
        return new PaintContext(canvas, node, bounds, visibleBounds, hovered, focused, pressed, disabled,
            mouseX, mouseY, textColor, textShadow, nanoTime, theme, opacity, focusVisible, part);
    }

    void paintClipped(UiRect clip, CustomPainter local, CustomPainter themed, CustomPainter builtin) {
        canvas.pushClip(clip.left(), clip.top(), clip.right(), clip.bottom());
        try {
            paintWith(local, themed, builtin);
        } finally {
            canvas.popClip();
        }
    }

    public PaintCanvas canvas() { return canvas; }
    public UiNode node() { return node; }
    public UiRect bounds() { return bounds; }

    /**
     * Visible portion of {@link #bounds()} in the same untransformed layout coordinates.
     * Unlike this method, {@link UiNode#visibleBounds()} returns viewport coordinates.
     */
    public UiRect visibleBounds() { return visibleBounds; }

    public boolean hovered() { return hovered; }
    public boolean focused() { return focused; }
    public boolean pressed() { return pressed; }
    public boolean disabled() { return disabled; }
    public double mouseX() { return mouseX; }
    public double mouseY() { return mouseY; }
    public int textColor() { return textColor; }
    public boolean textShadow() { return textShadow; }
    public long nanoTime() { return nanoTime; }
    public UiTheme theme() { return theme; }
    public double opacity() { return opacity; }
    public boolean focusVisible() { return focusVisible; }

    /** Current named part, or null for a node's own painting. */
    public StylePart part() { return part; }
    public ComputedStyle computedStyle() { return part == null ? node.computedStyle() : part.computedStyle(); }

    /** Current frame, including transitions. The canvas already applies transforms and opacity. */
    public Visual visual() {
        if (part != null) return part.visual(this, bounds);
        return node.visuals == null ? Visual.EMPTY : node.visuals.displayed;
    }

    public Integer backgroundColor() {
        if (part == null) return node.paintedBackground(this);
        if (part.key == null) return part.host.paintedBackground(this);
        Integer animated = visual().backgroundColor();
        return animated != null ? animated : part.style().backgroundColor();
    }

    /**
     * Paints the next layer of this slot once: instance → theme → built-in. A second call,
     * or a call outside the current painter, has no effect. Omit it to replace the slot.
     */
    public void paintDefault() {
        CustomPainter painter = next;
        if (painter == null) return;
        next = fallback;
        fallback = null;
        try {
            painter.paint(this);
        } finally {
            next = null;
        }
    }

    void paintWith(CustomPainter local, CustomPainter themed, CustomPainter builtin) {
        if (local == null && themed == null) {
            if (builtin != null) builtin.paint(this);
            return;
        }
        next = local != null && themed != null ? themed : builtin;
        fallback = local != null && themed != null ? builtin : null;
        try {
            (local != null ? local : themed).paint(this);
        } finally {
            next = fallback = null;
        }
    }

    /** Paints the GCSS box directly without invoking the current slot's painters. */
    public void paintGcssBox() {
        GcssBox.paint(this, part == null ? node.style() : part.style(), bounds, visibleBounds, backgroundColor());
    }

    /** Draws a registered virtual part, including any painters registered for its name. */
    public void paintGcssBox(StylePart part, UiRect area) {
        if (part.key == null) throw new IllegalArgumentException("Expected a virtual part");
        if (part.owner() != node && part != this.part) throw new IllegalArgumentException("Part belongs to another node");
        if (part == this.part) {
            GcssBox.paint(this, part.style(), area, visibleBounds.intersect(area), backgroundColor());
        } else {
            ControlPart.paint(this, node, part.key, part.style(), area, 0);
        }
    }
}
