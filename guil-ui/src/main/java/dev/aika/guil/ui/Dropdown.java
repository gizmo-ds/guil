package dev.aika.guil.ui;

import dev.aika.guil.Node;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

/** A button that opens a scrollable, single-selection menu. */
public final class Dropdown<T> extends UiNode {
    private final List<T> options;
    private final List<String> labels;
    private final Button button;
    private int selectedIndex;
    private State<Integer> boundState;
    private Consumer<T> onChange;
    private Menu menu;
    private UiOverlay popup;

    Dropdown(List<T> options, Function<? super T, String> label) {
        this(List.copyOf(options), label, Ui.button(""));
    }

    private Dropdown(List<T> options, Function<? super T, String> label, Button button) {
        super(Node.column(button.layout), List.of(button), false);
        if (options.isEmpty()) throw new IllegalArgumentException("Dropdown requires at least one option");
        this.options = options;
        this.labels = options.stream().map(label).map(Objects::requireNonNull).toList();
        this.button = button.onClick(this::open);
        selectedIndex(0);
    }

    /** Returns the button that opens the menu and receives focus when it closes. */
    public UiNode button() { return button; }

    public int selectedIndex() { return selectedIndex; }
    public T selected() { return options.get(selectedIndex); }
    public boolean isOpen() { return popup != null; }

    /** Selects an option without firing the user change callback. */
    public Dropdown<T> selectedIndex(int index) {
        checkMutation();
        button.label(labels.get(index) + " ▾");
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

    private void open() {
        if (isOpen() || runtime == null || disabled() || button.visibleBounds().isEmpty()) return;
        TextMeasurer measurer = runtime.textMeasurer();
        int rowHeight = 8 + (int) Math.ceil(measurer.lineHeight());
        int preferredWidth = 0;
        Button[] items = new Button[options.size()];
        for (int i = 0; i < items.length; i++) {
            int index = i;
            String label = labels.get(i);
            preferredWidth = Math.max(preferredWidth, 24 + (int) Math.ceil(measurer.measure(label).width()));
            items[i] = Ui.button(label).managedFocus().style(s -> s.height(rowHeight).flexShrink(0))
                .onClick(() -> choose(index));
        }
        menu = new Menu(items, rowHeight, preferredWidth);
        popup = runtime.showModal(menu, 0, 0).dismissOnBackdropClick(true).onClose(() -> {
            popup = null;
            menu = null;
        });
        positionMenu();
        menu.highlight(selectedIndex);
        runtime.focus(menu);
    }

    private void positionMenu() {
        UiRect viewport = runtime.viewport();
        UiRect anchor = button.visibleBounds().intersect(viewport);
        int width = Math.min(viewport.width(), Math.max(menu.preferredWidth, anchor.width()));
        int above = anchor.top() - viewport.top();
        int below = viewport.bottom() - anchor.bottom();
        int desired = menu.rowHeight * Math.min(8, options.size());
        boolean placeBelow = below >= desired || below >= above;
        int height = Math.min(desired, Math.max(placeBelow ? below : above, Math.min(viewport.height(), menu.rowHeight)));
        int x = Math.min(anchor.left() - viewport.left(), viewport.width() - width);
        int y = (placeBelow ? anchor.bottom() : anchor.top() - height) - viewport.top();
        if (width != menu.width || height != menu.height) {
            menu.width = width;
            menu.height = height;
            menu.style(s -> s.size(width, height));
        }
        popup.moveTo(x, Math.max(0, Math.min(y, viewport.height() - height)));
    }

    private void choose(int index) {
        close();
        if (index == selectedIndex || disabled() || !button.isInputEnabledInTree()) return;
        selectedIndex(index);
        if (boundState != null) boundState.set(index);
        if (onChange != null) onChange.accept(options.get(index));
    }

    private void close() { if (popup != null) popup.close(); }

    private final class Menu extends ScrollView {
        private final Button[] items;
        private final int rowHeight;
        private final int preferredWidth;
        private int width;
        private int height;
        private int highlighted = -1;

        Menu(Button[] items, int rowHeight, int preferredWidth) {
            super(false, true, items);
            this.items = items;
            this.rowHeight = rowHeight;
            this.preferredWidth = preferredWidth;
            scrollStep(rowHeight);
        }

        @Override boolean isFocusableNode() { return true; }

        void highlight(int index) {
            if (highlighted != index) {
                if (highlighted >= 0) items[highlighted].style(s -> s.noBackground().inheritTextColor());
                highlighted = index;
                items[index].style(s -> s.backgroundColor(runtime.theme().controlFocusedBorder())
                    .textColor(runtime.theme().controlBackground()));
            }
            float top = (float) index * rowHeight;
            if (top < scrollY()) scrollTo(0, top);
            else if (top + rowHeight > scrollY() + height) scrollTo(0, top + rowHeight - height);
        }

        @Override
        boolean onKeyDown(UiKey key, int modifiers) {
            switch (key) {
                case UP -> highlight(Math.max(0, highlighted - 1));
                case DOWN -> highlight(Math.min(items.length - 1, highlighted + 1));
                case HOME -> highlight(0);
                case END -> highlight(items.length - 1);
                case ENTER, SPACE -> choose(highlighted);
                default -> { return false; }
            }
            return true;
        }
    }
}
