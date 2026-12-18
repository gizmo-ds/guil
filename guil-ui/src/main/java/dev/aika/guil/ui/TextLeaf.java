package dev.aika.guil.ui;

import dev.aika.guil.Node;

import java.util.List;
import java.util.function.IntConsumer;

/** Shared semantic resolution and source-run interaction for built-in and native text. */
abstract class TextLeaf<S extends TextLeaf<S>> extends FluentNode<S> {
    InlineContent inline;
    private ResolvedText resolved;
    private boolean metricsInvalid = true;
    private IntConsumer runClick;
    private int pressedRun = -1;

    TextLeaf() { super(Node.leaf(), List.of(), false); }

    abstract void clearMeasurements();
    public abstract int spanIndexAt(double x, double y);

    final void clearInline() {
        inline = null;
        resolved = null;
        pressedRun = -1;
    }

    /** Latest semantic snapshot, or null for detached or non-semantic text. */
    public ResolvedText resolvedText() {
        if (runtime == null || inline == null) return null;
        if (metricsInvalid) onComputedStyleChanged();
        return resolved;
    }

    @Override
    boolean hasInlineContent() { return inline != null; }

    @Override
    void onComputedStyleChanged() {
        if (runtime == null || inline == null) return;
        ResolvedText before = resolved;
        resolved = ResolvedText.resolve(this, inline, before, metricsInvalid);
        if (!metricsInvalid && before.metricsRevision() != resolved.metricsRevision()) {
            clearMeasurements();
            markDirty();
        }
        metricsInvalid = false;
    }

    /** Handles a primary press and release on the same source run. Pass null to remove. */
    public S onRunClick(IntConsumer action) {
        checkMutation();
        runClick = action;
        pressedRun = -1;
        notifyAvailability();
        return self();
    }

    @Override boolean isInteractiveHit() { return runClick != null; }

    @Override
    boolean onMouseDown(double x, double y, int button) {
        if (button != 0 || runClick == null) return false;
        pressedRun = spanIndexAt(x, y);
        return pressedRun >= 0;
    }

    @Override
    boolean onMouseUp(double x, double y, int button, boolean inside) {
        if (button != 0 || pressedRun < 0) return false;
        int index = pressedRun;
        pressedRun = -1;
        if (inside && runClick != null && spanIndexAt(x, y) == index) runClick.accept(index);
        return true;
    }

    @Override
    void onMount(UiRuntime owner) {
        super.onMount(owner);
        clearMeasurements();
    }

    @Override
    void onUnmount() {
        resolved = null;
        metricsInvalid = true;
        pressedRun = -1;
        clearMeasurements();
    }

    @Override
    void onInvalidateTextMetrics() {
        metricsInvalid = true;
        clearMeasurements();
    }
}
