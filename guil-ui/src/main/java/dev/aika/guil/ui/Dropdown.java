package dev.aika.guil.ui;

import dev.aika.guil.Length;
import dev.aika.guil.Node;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

/** A button that opens a scrollable, single-selection menu. */
public final class Dropdown<T> extends FluentNode<Dropdown<T>> {
    @Override
    Dropdown<T> self() { return this; }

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
        attribute("aria-expanded", "false");
        button.attachParts(this, "arrow");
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
        if (isOpen()) ((Button) menu.children.get(index)).label(label);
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
        if (isOpen() && index != selectedIndex) {
            menu.children.get(selectedIndex).attribute("aria-selected", null);
            menu.children.get(index).attribute("aria-selected", "true");
        }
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

    public Dropdown<T> disabled(boolean disabled) {
        setDisabled(disabled);
        button.disabled(disabled);
        if (disabled) close();
        return this;
    }
    public Dropdown<T> disabled(ReadOnlyState<Boolean> state) {
        bindReplacing("disabled", state, value -> disabled(Boolean.TRUE.equals(value)));
        return this;
    }
    public boolean disabled() { return button.disabled(); }

    @Override public Dropdown<T> visible(boolean visible) { super.visible(visible); if (!visible) close(); return this; }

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
            attribute("open", null);
            attribute("aria-expanded", "false");
        });
        popup.themeOwner = button;
        try {
            attribute("open", "");
            attribute("aria-expanded", "true");
            menu.highlight(selectedIndex);
            runtime.focus(menu);
        } catch (RuntimeException | Error failure) {
            close();
            throw failure;
        }
    }

    private void positionMenu() {
        UiRect viewport = runtime.viewport();
        UiRect anchor = button.visibleBounds().intersect(viewport);
        int maxInset = Math.max(0, (Math.min(viewport.width(), viewport.height()) - 1) / 2);
        int inset = Math.min(runtime.themeFor(button).metrics().dropdownMenuInset(), maxInset);
        var layout = menu.style.layoutStyle();
        float height = layout.height().resolve(viewport.height());
        int desired = Float.isFinite(height) ? Math.max(0, Math.round(height)) : menu.preferredHeight();
        boolean below = UiOverlay.placeBelow(anchor, desired, viewport);
        int available = below ? viewport.bottom() - anchor.bottom() : anchor.top() - viewport.top();
        int minimum = menu.children.get(0).bounds.height() + menu.frameHeight();
        int limit = Math.min(viewport.height(), Math.min(desired, Math.max(available, minimum)));
        int minimumWidth = menu.style.declares("width") && !layout.width().isAuto() ? 0 : anchor.width();
        menu.constrain(minimumWidth, viewport.width(), limit, inset);
        popup.moveTo(UiOverlay.positionX(anchor, menu.bounds.width(), viewport, button.isRtl()),
            UiOverlay.positionY(anchor, menu.bounds.height(), viewport, below));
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
        Trigger() { super("▾"); }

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
            partOf(Dropdown.this, "option");
            attribute("role", "option");
            if (index == selectedIndex) attribute("aria-selected", "true");
            defaultStyle(s -> s.flexShrink(0));
            onClick(() -> choose(index));
        }

        private boolean highlighted() { return menu != null && menu.highlighted == index; }

        @Override Integer backgroundColor(UiTheme theme, UiState state) {
            return style.backgroundColor() == null && state == null && highlighted()
                && (theme.controlFocusedBorder() >>> 24) != 0 ? theme.controlFocusedBorder() : super.backgroundColor(theme, state);
        }

        @Override Integer textColor(UiTheme theme) {
            if (style.textColor() == null && highlighted()) return theme.dropdownHighlightedTextColor();
            return super.textColor(theme);
        }

        @Override void paintSelf(PaintContext context) {
            if (context.visibleBounds().isEmpty()) return;
            OptionPainter painter = context.theme().dropdownOptionPainter();
            if (painter != null) painter.paint(context, index, index == selectedIndex, highlighted());
            else {
                super.paintSelf(context);
                if (highlighted() && runtime.focused() == menu && themePainter(context.theme()) == null
                        && (context.theme().controlFocusedBorder() >>> 24) == 0) {
                    int focus = style.focusOutlineColor() != null ? style.focusOutlineColor() : context.theme().focusOutlineColor();
                    if ((focus >>> 24) != 0) drawOutline(context.canvas(), bounds, context.visibleBounds(), focus);
                }
            }
        }
    }

    private final class Menu extends ScrollView {
        private static final int VISIBLE_ROWS = 8;
        private boolean revealHighlight;
        private int minWidth = -1;
        private int maxWidth;
        private int maxHeight;
        private int inset;
        private int highlighted = -1;

        Menu(Button[] items) {
            super(false, true, items);
            partOf(Dropdown.this, "menu");
            defaultStyle(s -> s.width(Length.maxContent()));
        }

        int frameHeight() {
            var border = layoutSnapshot().border();
            return Math.round(border.top() + border.bottom());
        }

        // Let layout measure the actual options, including native text, borders, padding and row gaps.
        int preferredHeight() {
            int height = contentHeight() + frameHeight();
            if (children.size() > VISIBLE_ROWS) {
                height -= children.get(children.size() - 1).bounds.bottom() - children.get(VISIBLE_ROWS - 1).bounds.bottom();
            }
            return Math.max(0, height);
        }

        void constrain(int minWidth, int maxWidth, int maxHeight, int inset) {
            int step = children.get(0).bounds.height();
            if (step > 0) scrollStep(step);
            if (this.minWidth == minWidth && this.maxWidth == maxWidth && this.maxHeight == maxHeight && this.inset == inset) return;
            this.minWidth = minWidth;
            this.maxWidth = maxWidth;
            this.maxHeight = maxHeight;
            this.inset = inset;
            // ScrollView keeps its border fixed while padding scrolls with the rows.
            defaultStyle(s -> s.minWidth(minWidth).maxWidth(maxWidth).maxHeight(maxHeight).border(inset));
            revealHighlight = highlighted >= 0;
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
            UiNode option = children.get(index);
            if (index != highlighted) {
                if (highlighted >= 0) children.get(highlighted).attribute("data-highlighted", null);
                highlighted = index;
                option.attribute("data-highlighted", "");
            }
            scrollIntoView(option);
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
