package dev.aika.guil.ui;

import dev.aika.guil.Direction;
import dev.aika.guil.MeasureInput;
import dev.aika.guil.Size;

import java.util.Objects;

/** Retained leaf that delegates text layout and painting to host-native text content. */
public final class HostTextNode extends TextLeaf<HostTextNode> {
    @Override
    HostTextNode self() { return this; }

    private HostText text;
    private HostTextLayoutEngine engine;
    private HostTextLayout unboundedLayout;
    private HostTextLayout constrainedLayout;
    private float constrainedWidth;
    private long hostMetricsRevision;
    private Direction layoutDirection;
    private boolean wrap;
    private TextHorizontalAlign align = TextHorizontalAlign.START;
    private float scale = 1.0f;
    private Size unboundedSize;
    private Size wrappedSize;
    private float wrappedWidth;
    private float effectiveScale = Float.NaN;

    HostTextNode(HostText text) {
        this.text = Objects.requireNonNull(text, "text must not be null");
        layout.measure(this::measureContent);
    }

    HostTextNode(InlineContent content, HostTextLayoutEngine engine) {
        inline = Objects.requireNonNull(content);
        this.engine = Objects.requireNonNull(engine);
        layout.measure(this::measureContent);
    }

    /** Opaque native content, or null when using a semantic layout engine. */
    public HostText text() { return text; }
    public boolean wrap() { return wrap; }
    public TextHorizontalAlign align() { return align; }

    public HostTextNode text(HostText text) {
        Objects.requireNonNull(text, "text must not be null");
        checkMutation();
        if (this.text == text) return this;
        replaceInlineContent(null);
        engine = null;
        this.text = text;
        invalidateMeasure();
        return this;
    }

    public HostTextNode wrap(boolean wrap) {
        checkMutation();
        if (this.wrap == wrap) return this;
        this.wrap = wrap;
        invalidateMeasure();
        return this;
    }

    public HostTextNode align(TextHorizontalAlign align) {
        Objects.requireNonNull(align, "align must not be null");
        checkMutation();
        if (this.align == align) return this;
        this.align = align;
        if (engine != null) invalidateMeasure();
        return this;
    }

    /** Returns the text scale factor, with {@code 1.0} as the default. */
    public float scale() { return scale; }

    /**
     * Scales this host text's intrinsic size and glyphs. The value must be positive and finite.
     *
     * <p>The native text receives content bounds and a canvas in text-local space, and the canvas
     * has a text-only transform about the content origin pushed. Painting a scaled node requires a
     * {@link PaintCanvas} that advertises {@link PaintCanvas#supportsTransforms()}.
     */
    public HostTextNode scale(float scale) {
        checkMutation();
        TextScale.validate(scale);
        if (this.scale == scale) return this;
        this.scale = scale;
        invalidateMeasure();
        return this;
    }

    @Override
    void clearMeasurements() {
        unboundedLayout = constrainedLayout = null;
        unboundedSize = null;
        wrappedSize = null;
        effectiveScale = Float.NaN;
        layout.invalidateMeasure();
    }

    @Override
    void onInvalidateTextMetrics() {
        super.onInvalidateTextMetrics();
        hostMetricsRevision++;
    }

    /**
     * Returns the source run index in {@link InlineContent#runs()} at a layout-space point,
     * or {@code -1} if no visible run is hit or the host provides no layout engine.
     */
    @Override
    public int runIndexAt(double x, double y) {
        if (engine == null || runtime == null || !hasLayout() || !visibleBounds.contains(x, y)) return -1;
        UiRect content = contentBounds();
        if (!content.contains(x, y)) return -1;
        float s = effectiveScale();
        if (s == 0) return -1;
        int index = nativeLayout(content.width() / s).runIndexAt((float) ((x - content.left()) / s),
            (float) ((y - content.top()) / s));
        return index >= 0 && index < inline.runs().size() ? index : -1;
    }

    private HostTextLayout nativeLayout(float width) {
        Direction current = direction();
        if (current != layoutDirection) {
            layoutDirection = current;
            unboundedLayout = constrainedLayout = null;
            unboundedSize = wrappedSize = null;
        }
        boolean intrinsic = width == Float.POSITIVE_INFINITY;
        if (intrinsic && unboundedLayout != null) return unboundedLayout;
        if (!intrinsic && constrainedLayout != null && width == constrainedWidth) return constrainedLayout;
        ResolvedText snapshot = resolvedText();
        if (snapshot == null) throw new IllegalStateException("Semantic host text has not been mounted");
        var request = new TextLayoutRequest(width, GcssTypography.wrap(style, wrap), current,
            GcssTypography.align(style, align).physical(current == Direction.RTL), effectiveScale(), hostMetricsRevision);
        var result = Objects.requireNonNull(engine.layout(snapshot, request), "HostTextLayoutEngine returned null");
        if (intrinsic) unboundedLayout = result;
        else {
            constrainedLayout = result;
            constrainedWidth = width;
        }
        return result;
    }

    private void paintText(PaintContext context, UiRect area, float width, boolean wrap, TextHorizontalAlign physicalAlign) {
        if (engine == null) text.paint(context, area, wrap, physicalAlign);
        else nativeLayout(width).paint(context, area, resolvedText());
    }

    @Override
    void paintSelf(PaintContext context) {
        super.paintSelf(context);
        if (context.visibleBounds().isEmpty()) return;
        UiRect content = contentBounds();
        if (content.isEmpty()) return;
        TextHorizontalAlign physicalAlign = GcssTypography.align(style, align).physical(isRtl());
        boolean wrap = GcssTypography.wrap(style, this.wrap);
        float s = effectiveScale();
        if (s == 0) return;
        if (s == 1.0f && engine == null) {
            text.paint(context, content, wrap, physicalAlign);
            return;
        }
        PaintCanvas canvas = context.canvas();
        UiRect clip = context.visibleBounds().intersect(content);
        if (clip.isEmpty()) return;
        PaintCanvas backend = s == 1 ? canvas : TextScale.requireTransforms(canvas);
        canvas.pushClip(clip.left(), clip.top(), clip.right(), clip.bottom());
        try {
            if (s == 1) {
                paintText(context, content, content.width(), wrap, physicalAlign);
                return;
            }
            VisualGeometry local = new VisualGeometry(TextScale.translate(content.left(), s),
                TextScale.translate(content.top(), s), s);
            backend.pushTransform(local.x, local.y, s, 1.0);
            try {
                PaintCanvas scaledCanvas = new TransformedPaintCanvas(backend, geometry.append(local));
                PaintContext scaledContext = new PaintContext(scaledCanvas, this,
                    local.localClip(context.bounds()), local.localClip(context.visibleBounds()),
                    context.hovered(), context.focused(), context.pressed(), context.disabled(),
                    local.localX(context.mouseX()), local.localY(context.mouseY()),
                    context.textColor(), context.textShadow(), context.nanoTime(), context.theme(), context.opacity(),
                    context.focusVisible());
                double width = content.width() / (double) s;
                UiRect area = new UiRect(content.left(), content.top(),
                    (int) (content.left() + Math.max(1, wrap ? Math.floor(width) : Math.ceil(width))),
                    (int) (content.top() + Math.ceil(content.height() / (double) s)));
                paintText(scaledContext, area, content.width() / s, wrap, physicalAlign);
            } finally {
                backend.popTransform();
            }
        } finally {
            canvas.popClip();
        }
    }

    private float effectiveScale() {
        // Detached native content can measure itself without an attached host or computed GCSS.
        if (runtime == null) return scale;
        if (Float.isNaN(effectiveScale)) effectiveScale = scale * GcssTypography.scale(style, runtime.textMeasurer());
        return effectiveScale;
    }

    private Size measureContent(MeasureInput input) {
        float s = effectiveScale();
        if (s == 0) return Size.ZERO;
        float width = GcssTypography.wrap(style, wrap) ? TextScale.wrapWidth(input, s) : Float.POSITIVE_INFINITY;
        if (width == Float.POSITIVE_INFINITY) {
            if (unboundedSize == null) unboundedSize = measureText(width);
            return unboundedSize;
        }
        if (wrappedSize == null || Float.floatToIntBits(wrappedWidth) != Float.floatToIntBits(width)) {
            wrappedSize = measureText(width);
            wrappedWidth = width;
        }
        return wrappedSize;
    }

    private Size measureText(float width) {
        Size size = engine == null ? text.measure(width, GcssTypography.wrap(style, wrap), style) : nativeLayout(width).size();
        return TextScale.size(validateSize(size, engine == null ? "HostText.measure" : "HostTextLayout.size"), effectiveScale());
    }

    private void invalidateMeasure() {
        onInvalidateTextMetrics();
        markDirty();
    }
}
