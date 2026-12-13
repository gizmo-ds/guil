package dev.aika.guil.ui;

import dev.aika.guil.AvailableSpace;
import dev.aika.guil.MeasureInput;
import dev.aika.guil.Node;
import dev.aika.guil.Size;
import dev.aika.guil.ui.animation.UiState;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.OptionalDouble;
import java.util.function.Consumer;
import java.util.function.Function;

/** A button that opens a scrollable, single-selection menu. */
public final class Dropdown<T> extends UiNode {
    /** Paints one option's surface beneath its label. Draw within the context's visible bounds. */
    @FunctionalInterface
    public interface OptionPainter {
        /** {@code selected} marks the committed choice and {@code highlighted} marks the keyboard target. */
        void paint(PaintContext context, int index, boolean selected, boolean highlighted);
    }

    private final List<T> options;
    private final List<TextContent> labels;
    private final IndicatorButton button;
    private int selectedIndex;
    private State<Integer> boundState;
    private Consumer<T> onChange;
    private Menu menu;
    private UiOverlay popup;

    Dropdown(List<T> options, Function<? super T, ? extends TextContent> label) {
        this(List.copyOf(options), label, new Trigger());
    }

    private Dropdown(List<T> options, Function<? super T, ? extends TextContent> label, IndicatorButton button) {
        super(Node.column(button.layout).minWidth(0), List.of(button), false);
        if (options.isEmpty()) throw new IllegalArgumentException("Dropdown requires at least one option");
        this.options = options;
        Objects.requireNonNull(label, "label must not be null");
        this.labels = new ArrayList<>(options.size());
        for (T option : options) labels.add(Objects.requireNonNull(label.apply(option), "label must not be null"));
        this.button = button;
        button.internalAction(this::openMenu);
        selectedIndex(0);
    }

    /** Returns the button that opens the menu and receives focus when it closes. */
    public IndicatorButton button() { return button; }

    public int selectedIndex() { return selectedIndex; }
    public T selected() { return options.get(selectedIndex); }
    public boolean isOpen() { return popup != null; }

    public Dropdown<T> label(int index, String label) { return label(index, RichText.plain(label)); }

    /** Updates one option without changing the selection or notifying the change listener. */
    public Dropdown<T> label(int index, TextContent label) {
        checkMutation();
        labels.set(index, Objects.requireNonNull(label, "label must not be null"));
        if (index == selectedIndex) button.label(label);
        if (isOpen()) {
            ((Button) menu.children.get(index)).label(label);
            menu.metricsDirty = true;
        }
        return this;
    }

    public <S> Dropdown<T> label(int index, ReadOnlyState<S> state, Function<? super S, String> formatter) {
        return labelContent(index, state, Labels.plain(formatter));
    }

    public <S> Dropdown<T> labelContent(int index, ReadOnlyState<S> state,
            Function<? super S, ? extends TextContent> formatter) {
        Objects.checkIndex(index, options.size());
        Objects.requireNonNull(formatter, "formatter must not be null");
        bindReplacing("label:" + index, state, value -> label(index, formatter.apply(value)));
        return this;
    }

    /** Selects an option without firing the user change callback. */
    public Dropdown<T> selectedIndex(int index) {
        checkMutation();
        button.label(labels.get(index));
        selectedIndex = index;
        return this;
    }

    /** Binds the selection in both directions. Null and out-of-range state values are ignored. */
    public Dropdown<T> selectedIndex(State<Integer> state) {
        bindReplacing("selectedIndex", state, index -> {
            if (index != null && index >= 0 && index < options.size()) selectedIndex(index);
        });
        boundState = state;
        return this;
    }

    public Dropdown<T> onChange(Consumer<T> listener) {
        checkMutation();
        onChange = Objects.requireNonNull(listener, "listener must not be null");
        return this;
    }

    public Dropdown<T> disabled(boolean disabled) { button.disabled(disabled); if (disabled) close(); return this; }
    public Dropdown<T> disabled(ReadOnlyState<Boolean> state) {
        bindReplacing("disabled", state, value -> disabled(Boolean.TRUE.equals(value)));
        return this;
    }
    public boolean disabled() { return button.disabled(); }

    @Override public Dropdown<T> style(Consumer<UiStyle.Builder> editor) { super.style(editor); return this; }
    @Override public Dropdown<T> style(UiStyle style) { super.style(style); return this; }
    @Override public Dropdown<T> visible(boolean visible) { super.visible(visible); if (!visible) close(); return this; }
    @Override public Dropdown<T> visible(ReadOnlyState<Boolean> state) { super.visible(state); return this; }

    @Override
    public Dropdown<T> inputEnabled(boolean enabled) {
        super.inputEnabled(enabled);
        if (!enabled) close();
        return this;
    }

    @Override void onUnmount() { close(); }

    @Override
    void onAfterLayout() {
        if (isOpen()) runtime.afterGeometry(this);
    }

    @Override
    void onGeometryReady() {
        if (!isOpen()) return;
        if (button.visibleBounds().isEmpty() || !button.isInputEnabledInTree()) close();
        else positionMenu();
    }

    private void openMenu() {
        if (isOpen() || runtime == null || disabled() || button.visibleBounds().isEmpty()) return;
        Button[] items = new Button[options.size()];
        for (int i = 0; i < items.length; i++) {
            items[i] = new Option(labels.get(i), i).managedFocus();
        }
        menu = new Menu(items);
        popup = runtime.showModal(menu, 0, 0).dismissOnBackdropClick(true).onClose(() -> {
            popup = null;
            menu = null;
        });
        popup.themeOwner = button;
        try {
            positionMenu();
            menu.highlight(selectedIndex);
            runtime.focus(menu);
        } catch (RuntimeException | Error failure) {
            close();
            throw failure;
        }
    }

    private void positionMenu() {
        if (menu.metricsDirty) menu.measureOptions();
        UiRect viewport = runtime.viewport();
        UiRect anchor = button.visibleBounds().intersect(viewport);
        int maxInset = (Math.min(viewport.width(), viewport.height()) - 1) / 2;
        int inset = Math.min(runtime.themeFor(button).metrics().dropdownMenuInset(), maxInset);
        int frame = 2 * inset;
        int width = Math.min(viewport.width(), Math.max(menu.preferredWidth + frame, anchor.width()));
        int above = anchor.top() - viewport.top();
        int below = viewport.bottom() - anchor.bottom();
        int desired = menu.rowHeight * Math.min(8, options.size()) + frame;
        boolean placeBelow = UiOverlay.placeBelow(anchor, desired, viewport);
        int minimum = Math.min(viewport.height(), menu.rowHeight + frame);
        int height = Math.min(desired, Math.max(placeBelow ? below : above, minimum));
        int x = UiOverlay.positionX(anchor, width, viewport);
        int y = UiOverlay.positionY(anchor, height, viewport, placeBelow);
        if (width != menu.width || height != menu.height || inset != menu.inset) {
            if (inset != menu.inset && menu.highlighted >= 0) menu.revealHighlight = true;
            menu.width = width;
            menu.height = height;
            menu.inset = inset;
            // ScrollView keeps its border fixed while padding scrolls with the rows.
            menu.style(s -> s.size(width, height).border(inset));
        }
        popup.moveTo(x, y);
    }

    private void choose(int index) {
        close();
        if (index == selectedIndex || disabled() || !button.isInputEnabledInTree()) return;
        selectedIndex(index);
        if (boundState != null) boundState.set(index);
        if (onChange != null) onChange.accept(options.get(index));
    }

    private void close() { if (popup != null) popup.close(); }

    static final class Trigger extends IndicatorButton {
        Trigger() { super(" ▾"); }

        @Override int indicatorWidth(UiMetrics metrics) { return metrics.dropdownArrowWidth(); }
        @Override IndicatorLayout indicatorLayout(UiMetrics metrics) { return metrics.dropdownArrowLayout(); }
        @Override CustomPainter indicatorPainter(UiTheme theme) { return theme.dropdownArrowPainter(); }

        @Override CustomPainter themePainter(UiTheme theme) {
            CustomPainter painter = theme.dropdownButtonPainter();
            return painter != null ? painter : super.themePainter(theme);
        }
    }

    final class Option extends Button {
        private final int index;

        Option(TextContent label, int index) {
            super(label);
            this.index = index;
            onClick(() -> choose(index));
        }

        private boolean highlighted() { return menu != null && menu.highlighted == index; }

        @Override Integer backgroundColor(UiTheme theme, UiState state) {
            return state == null && highlighted() ? theme.controlFocusedBorder() : super.backgroundColor(theme, state);
        }

        @Override Integer textColor(UiTheme theme) {
            if (highlighted()) return theme.dropdownHighlightedTextColor();
            return super.textColor(theme);
        }

        @Override void paintSelf(PaintContext context) {
            if (context.visibleBounds().isEmpty()) return;
            OptionPainter painter = context.theme().dropdownOptionPainter();
            if (painter != null) painter.paint(context, index, index == selectedIndex, highlighted());
            else super.paintSelf(context);
        }
    }

    private final class Menu extends ScrollView {
        private static final MeasureInput INTRINSIC = new MeasureInput(OptionalDouble.empty(), OptionalDouble.empty(),
            AvailableSpace.maxContent(), AvailableSpace.maxContent());
        private boolean metricsDirty = true;
        private boolean revealHighlight;
        private int rowHeight;
        private int preferredWidth;
        private int width;
        private int height;
        private int inset;
        private int highlighted = -1;

        Menu(Button[] items) {
            super(false, true, items);
        }

        @Override void onInvalidateTextMetrics() { metricsDirty = true; }

        void measureOptions() {
            float maxWidth = 0;
            float maxHeight = runtime.textMeasurer().lineHeight();
            for (UiNode item : children) {
                // Use the mounted label's own measurement and cache, including span and host metrics.
                Size size = item.children.get(0).layout.measure().measure(INTRINSIC);
                maxWidth = Math.max(maxWidth, size.width());
                maxHeight = Math.max(maxHeight, size.height());
            }
            preferredWidth = 24 + (int) Math.ceil(maxWidth);
            int height = 8 + (int) Math.ceil(maxHeight);
            if (height != rowHeight) {
                for (UiNode item : children) item.style(s -> s.height(height).flexShrink(0));
                rowHeight = height;
                revealHighlight = highlighted >= 0;
            }
            scrollStep(rowHeight);
            metricsDirty = false;
        }

        @Override void onAfterLayout() {
            if (revealHighlight) runtime.afterGeometry(this);
        }

        @Override void onGeometryReady() {
            revealHighlight = false;
            if (runtime != null) revealChild(children.get(highlighted), this);
        }

        @Override boolean isFocusableNode() { return true; }

        @Override boolean onMouseDown(double x, double y, int button) {
            // Consume presses on the frame so the menu retains keyboard focus.
            return super.onMouseDown(x, y, button) || button == 0;
        }

        @Override void paintSelf(PaintContext context) {
            if (context.visibleBounds().isEmpty()) return;
            CustomPainter painter = context.theme().dropdownMenuPainter();
            if (painter != null) painter.paint(context);
            else super.paintSelf(context);
        }

        void highlight(int index) {
            highlighted = index;
            scrollIntoView(children.get(index));
        }

        @Override
        boolean onKeyDown(UiKey key, int modifiers) {
            switch (key) {
                case UP -> highlight(Math.max(0, highlighted - 1));
                case DOWN -> highlight(Math.min(options.size() - 1, highlighted + 1));
                case HOME -> highlight(0);
                case END -> highlight(options.size() - 1);
                case ENTER, SPACE -> choose(highlighted);
                default -> { return false; }
            }
            return true;
        }
    }
}
