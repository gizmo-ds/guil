package dev.aika.guil.ui;

import dev.aika.guil.MeasureInput;
import dev.aika.guil.Node;
import dev.aika.guil.Size;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/** Retained leaf that delegates text layout and painting to host-native text content. */
public final class HostTextNode extends UiNode {
    private HostText text;
    private boolean wrap;
    private TextHorizontalAlign align = TextHorizontalAlign.START;
    private float scale = 1.0f;
    private Size unboundedSize;
    private Size wrappedSize;
    private float wrappedWidth;

    HostTextNode(HostText text) {
        super(Node.leaf(), List.of(), false);
        this.text = Objects.requireNonNull(text, "text must not be null");
        layout.measure(this::measureContent);
    }

    public HostText text() { return text; }
    public boolean wrap() { return wrap; }
    public TextHorizontalAlign align() { return align; }

    public HostTextNode text(HostText text) {
        Objects.requireNonNull(text, "text must not be null");
        checkMutation();
        if (this.text == text) return this;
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
        this.align = align;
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
    public HostTextNode scale(double scale) {
        checkMutation();
        float value = TextScale.validate(scale);
        if (this.scale == value) return this;
        this.scale = value;
        invalidateMeasure();
        return this;
    }

    @Override
    public HostTextNode style(Consumer<UiStyle.Builder> editor) {
        super.style(editor);
        return this;
    }

    @Override
    public HostTextNode style(UiStyle style) {
        super.style(style);
        return this;
    }

    @Override
    public HostTextNode visible(boolean visible) {
        super.visible(visible);
        return this;
    }

    @Override
    public HostTextNode visible(ReadOnlyState<Boolean> state) {
        super.visible(state);
        return this;
    }

    @Override
    void onInvalidateTextMetrics() {
        unboundedSize = null;
        wrappedSize = null;
        layout.invalidateMeasure();
    }

    @Override
    void onMount(UiRuntime owner) {
        super.onMount(owner);
        onInvalidateTextMetrics();
    }

    @Override
    void paintSelf(PaintContext context) {
        super.paintSelf(context);
        if (context.visibleBounds().isEmpty()) return;
        UiRect content = contentBounds();
        if (content.isEmpty()) return;
        float s = scale;
        if (s == 1.0f) {
            text.paint(context, content, wrap, align);
            return;
        }
        PaintCanvas canvas = context.canvas();
        PaintCanvas backend = TextScale.requireTransforms(canvas);
        VisualGeometry local = new VisualGeometry(TextScale.translate(content.left(), s),
            TextScale.translate(content.top(), s), s);
        UiRect clip = context.visibleBounds().intersect(content);
        if (clip.isEmpty()) return;
        canvas.pushClip(clip.left(), clip.top(), clip.right(), clip.bottom());
        try {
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
                text.paint(scaledContext, area, wrap, align);
            } finally {
                backend.popTransform();
            }
        } finally {
            canvas.popClip();
        }
    }

    private Size measureContent(MeasureInput input) {
        float width = wrap ? input.resolvedWidthOr(Float.POSITIVE_INFINITY) / scale : Float.POSITIVE_INFINITY;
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
        return TextScale.size(validateSize(text.measure(width, wrap), "HostText.measure"), scale);
    }

    private void invalidateMeasure() {
        onInvalidateTextMetrics();
        markDirty();
    }
}
