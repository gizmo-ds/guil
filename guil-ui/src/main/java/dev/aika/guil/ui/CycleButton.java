package dev.aika.guil.ui;

import dev.aika.guil.Node;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

/** A button that advances through a fixed list of options and wraps to the first. */
public final class CycleButton<T> extends UiNode {
    private final List<T> options;
    private final List<String> labels;
    private final IndicatorButton button;
    private int selectedIndex;
    private State<Integer> boundState;
    private Consumer<T> onChange;

    CycleButton(List<T> options, Function<? super T, String> label) {
        this(List.copyOf(options), label, new Trigger());
    }

    private CycleButton(List<T> options, Function<? super T, String> label, IndicatorButton button) {
        super(Node.column(button.layout).minWidth(0), List.of(button), false);
        if (options.isEmpty()) throw new IllegalArgumentException("CycleButton requires at least one option");
        this.options = options;
        this.labels = options.stream().map(label).map(Objects::requireNonNull).toList();
        this.button = button;
        button.internalAction(this::advance);
        selectedIndex(0);
    }

    /** Returns the button that receives keyboard focus and paints the current label. */
    public IndicatorButton button() { return button; }

    public int selectedIndex() { return selectedIndex; }
    public T selected() { return options.get(selectedIndex); }

    /** Selects an option without firing the user change callback. */
    public CycleButton<T> selectedIndex(int index) {
        checkMutation();
        button.label(labels.get(index));
        selectedIndex = index;
        return this;
    }

    /** Binds the selection in both directions. Null and out-of-range state values are ignored. */
    public CycleButton<T> selectedIndex(State<Integer> state) {
        bindReplacing("selectedIndex", state, index -> {
            if (index != null && index >= 0 && index < options.size()) selectedIndex(index);
        });
        boundState = state;
        return this;
    }

    public CycleButton<T> onChange(Consumer<T> listener) {
        checkMutation();
        onChange = Objects.requireNonNull(listener, "listener must not be null");
        return this;
    }

    public CycleButton<T> disabled(boolean disabled) { button.disabled(disabled); return this; }
    public CycleButton<T> disabled(ReadOnlyState<Boolean> state) { button.disabled(state); return this; }
    public boolean disabled() { return button.disabled(); }

    @Override public CycleButton<T> style(Consumer<UiStyle.Builder> editor) { super.style(editor); return this; }
    @Override public CycleButton<T> style(UiStyle style) { super.style(style); return this; }
    @Override public CycleButton<T> visible(boolean visible) { super.visible(visible); return this; }
    @Override public CycleButton<T> visible(ReadOnlyState<Boolean> state) { super.visible(state); return this; }

    private void advance() {
        if (options.size() == 1) return;
        int next = (selectedIndex + 1) % options.size();
        selectedIndex(next);
        if (boundState != null) boundState.set(next);
        if (onChange != null) onChange.accept(options.get(next));
    }

    static final class Trigger extends IndicatorButton {
        Trigger() { super(" ↻"); }

        @Override int indicatorWidth(UiMetrics metrics) { return metrics.cycleIndicatorWidth(); }
        @Override IndicatorLayout indicatorLayout(UiMetrics metrics) { return metrics.cycleIndicatorLayout(); }
        @Override CustomPainter indicatorPainter(UiTheme theme) { return theme.cycleIndicatorPainter(); }
    }
}
