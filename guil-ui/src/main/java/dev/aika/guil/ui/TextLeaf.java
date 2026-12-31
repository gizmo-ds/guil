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

    @Override String defaultStyleType() { return "text"; }

    abstract void clearMeasurements();

    /** Returns the source run index at a layout-space point, or {@code -1} if no run is hit. */
    public abstract int runIndexAt(double x, double y);

    final void replaceInlineContent(InlineContent content) {
        inline = content;
        // Keep the previous snapshot for revision tracking across semantic updates.
        if (content == null) resolved = null;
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

    /**
     * Passes the source run index from {@link #runIndexAt(double, double)} to the action when
     * the primary button is pressed and released on the same run. Pass {@code null} to remove it.
     */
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
        pressedRun = runIndexAt(x, y);
        return pressedRun >= 0;
    }

    @Override
    boolean onMouseUp(double x, double y, int button, boolean inside) {
        if (button != 0 || pressedRun < 0) return false;
        int index = pressedRun;
        pressedRun = -1;
        if (inside && runClick != null && runIndexAt(x, y) == index) runClick.accept(index);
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
