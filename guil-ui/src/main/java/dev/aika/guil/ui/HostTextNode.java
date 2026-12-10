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
        text.paint(context, content, wrap, align);
    }

    private Size measureContent(MeasureInput input) {
        float maxWidth = wrap ? input.resolvedWidthOr(Float.POSITIVE_INFINITY) : Float.POSITIVE_INFINITY;
        return validateSize(text.measure(maxWidth, wrap), "HostText.measure");
    }

    private void invalidateMeasure() {
        layout.invalidateMeasure();
        markDirty();
    }
}
