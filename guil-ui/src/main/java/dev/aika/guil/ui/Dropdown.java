package dev.aika.guil.ui;

import dev.aika.guil.Layout;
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

    @Override String defaultStyleType() { return "dropdown"; }

    /** Paints one option's surface beneath its label. Draw within the context's visible bounds. */
    @FunctionalInterface
    public interface OptionPainter {
        /** {@code selected} marks the committed choice and {@code highlighted} marks the keyboard target. */
        void paint(PaintContext context, int index, boolean selected, boolean highlighted);
    }

    private final List<T> options;
    private final Function<? super T, ? extends TextContent> formatter;
    private final TextContent[] labels;
    private Function<? super T, ? extends UiNode> optionContent;
    private FixedRows rows;
    private int overscan = FixedRows.DEFAULT_OVERSCAN;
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
        formatter = Objects.requireNonNull(label, "label must not be null");
        labels = new TextContent[options.size()];
        this.button = button;
        attribute("aria-expanded", "false");
        button.attachParts(this, "arrow");
        declareChildPart("menu");
        declareChildPart("option");
        button.internalAction(this::openMenu);
        selectedIndex(0);
    }

    /** Returns the button that opens the menu and receives focus when it closes. */
    public IndicatorButton button() { return button; }

    public int selectedIndex() { return selectedIndex; }
    public T selected() { return options.get(selectedIndex); }
    public boolean isOpen() { return popup != null; }

    /**
     * Sets the menu content factory while closed. Return a fresh, detached node for each mounted
     * option. The row handles all input and the trigger keeps its original label.
     */
    public Dropdown<T> optionContent(Function<? super T, ? extends UiNode> factory) {
        checkMutation();
        if (isOpen()) throw new IllegalStateException("Choose the option content before opening the menu");
        optionContent = Objects.requireNonNull(factory, "factory must not be null");
        return this;
    }

    /**
     * Mounts only the visible rows plus overscan. Call while the menu is closed.
     * Row height includes padding and borders, excludes the menu gap, and clips taller content.
     * The menu follows the trigger width unless styled explicitly.
     */
    public Dropdown<T> virtualize(int rowHeight) {
        checkMutation();
        if (isOpen()) throw new IllegalStateException("Choose the row height before opening the menu");
        FixedRows fixed = new FixedRows(rowHeight);
        fixed.extent(options.size(), rowHeight);
        rows = fixed;
        return this;
    }

    public int rowHeight() { return rows == null ? 0 : rows.height(); }

    /** Extra rows mounted above and below the visible window. */
    public Dropdown<T> overscan(int count) {
        checkMutation();
        if (count < 0) throw new IllegalArgumentException("overscan must be non-negative");
        if (overscan != count) {
            overscan = count;
            if (menu != null && rows != null) menu.markDirty();
        }
        return this;
    }

    public int overscan() { return overscan; }

    private TextContent labelAt(int index) {
        TextContent label = labels[index];
        if (label == null) {
            label = Objects.requireNonNull(formatter.apply(options.get(index)), "label must not be null");
            labels[index] = label;
        }
        return label;
    }

    public Dropdown<T> label(int index, String label) { return label(index, RichText.plain(label)); }

    /** Updates one option without changing the selection or notifying the change listener. */
    public Dropdown<T> label(int index, TextContent label) {
        checkMutation();
        labels[index] = Objects.requireNonNull(label, "label must not be null");
        if (index == selectedIndex) button.label(label);
        Button option = isOpen() && optionContent == null ? menu.optionAt(index) : null;
        if (option != null) option.label(label);
        return this;
    }

    public <S> Dropdown<T> label(int index, ReadOnlyState<S> state, Function<? super S, String> formatter) {
        return labelContent(index, state, Labels.plain(formatter));
    }

    public <S> Dropdown<T> labelContent(int index, ReadOnlyState<S> state,
            Function<? super S, ? extends TextContent> formatter) {
        return Labels.bind(this, index, options.size(), state, formatter, text -> label(index, text));
    }

    /** Selects an option without firing the user change callback. */
    public Dropdown<T> selectedIndex(int index) {
        checkMutation();
        button.label(labelAt(index));
        if (isOpen() && index != selectedIndex) {
            menu.optionAttribute(selectedIndex, "aria-selected", null);
            menu.optionAttribute(index, "aria-selected", "true");
        }
        selectedIndex = index;
        return this;
    }

    /** Binds the selection in both directions. Null and out-of-range state values are ignored. */
    public Dropdown<T> selectedIndex(State<Integer> state) {
        bindSelectedIndex(state, options.size(), this::selectedIndex);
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

    private Menu createMenu() {
        if (rows != null) return new VirtualMenu();
        Button[] items = new Button[options.size()];
        for (int i = 0; i < items.length; i++) items[i] = new Option(i);
        return new Menu(items);
    }

    private void openMenu() {
        if (isOpen() || runtime == null || disabled() || button.visibleBounds().isEmpty()) return;
        menu = createMenu();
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
        float height = menu.style.declares("height") ? layout.height().resolve(viewport.height()) : Float.NaN;
        int desired = Float.isFinite(height) ? Math.max(0, Math.round(height)) : menu.preferredHeight();
        boolean below = UiOverlay.placeBelow(anchor, desired, viewport);
        int available = below ? viewport.bottom() - anchor.bottom() : anchor.top() - viewport.top();
        int minimum = menu.rowHeight() + menu.frameHeight();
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
    }

    @Override void onStyleTypeChanged() { markDirty(); }

    @Override void partPainterChanged(String name) {
        if (name.equals("arrow")) markDirty();
    }

    final class Option extends Button {
        private final int index;

        Option(int index) {
            this(index, optionContent == null ? Labels.create(Dropdown.this.labelAt(index))
                : optionContent.apply(options.get(index)));
        }

        private Option(int index, UiNode content) {
            super(optionContent == null ? new Node[]{content.layout} : validateDetachedChildren(new UiNode[]{content}),
                List.of(content), optionContent == null ? content : null, false);
            this.index = index;
            managedFocus();
            partOf(Dropdown.this, "option");
            attribute("role", "option");
            if (index == selectedIndex) attribute("aria-selected", "true");
            if (highlighted()) attribute("data-highlighted", "");
            defaultStyle(s -> {
                s.flexShrink(0);
                if (rows != null) s.fillWidth().minWidth(0).height(rows.height()).clip();
            });
            onClick(() -> choose(index));
        }

        @Override boolean allowsChildInput() { return optionContent == null; }

        @Override void syncLayoutStyle() {
            super.syncLayoutStyle();
            if (rows != null) rows.configureRow(layout);
        }

        @Override UiRect clipChildrenTo(UiRect clip) {
            return rows == null ? super.clipChildrenTo(clip) : clipPaddingBox(clip, true, true);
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
            OptionPainter painter = context.theme().painter(OptionPainter.class);
            if (painter == null) paintOption(context);
            else context.paintClipped(paintClip(), null, ctx -> painter.paint(ctx, index, index == selectedIndex, highlighted()),
                this::paintOption);
        }

        private void paintOption(PaintContext context) {
            super.paintSelf(context);
            if (highlighted() && runtime.focused() == menu && context.theme().surfacePainter(styleType()) == null
                    && (context.theme().controlFocusedBorder() >>> 24) == 0) {
                int focus = style.focusOutlineColor() != null ? style.focusOutlineColor() : context.theme().focusOutlineColor();
                if ((focus >>> 24) != 0) drawOutline(context.canvas(), bounds, context.visibleBounds(), focus);
            }
        }
    }

    private class Menu extends ScrollView {
        static final int VISIBLE_ROWS = 8;
        int first;
        boolean revealHighlight;
        private int minWidth = -1;
        private int maxWidth;
        private int maxHeight;
        private int inset;
        int highlighted = -1;

        Menu(Button... items) {
            super(false, true, items);
            partOf(Dropdown.this, "menu");
            if (rows == null) defaultStyle(s -> s.width(Length.maxContent()));
        }

        @Override void syncLayoutStyle() {
            super.syncLayoutStyle();
            // Stretch after the menu's intrinsic width has been clamped to the trigger width.
            if (rows == null && optionContent != null) childContainerLayout().width(Length.auto());
        }

        Button optionAt(int index) {
            int offset = index - first;
            return offset >= 0 && offset < children.size() ? (Button) children.get(offset) : null;
        }

        void optionAttribute(int index, String name, String value) {
            Button option = optionAt(index);
            if (option != null) option.attribute(name, value);
        }

        int rowHeight() { return children.get(0).bounds.height(); }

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
            if (rows == null && rowHeight() > 0) scrollStep(rowHeight());
            if (this.minWidth == minWidth && this.maxWidth == maxWidth && this.maxHeight == maxHeight && this.inset == inset) return;
            this.minWidth = minWidth;
            this.maxWidth = maxWidth;
            this.maxHeight = maxHeight;
            this.inset = inset;
            // ScrollView keeps its border fixed while padding scrolls with the rows.
            defaultStyle(s -> {
                s.minWidth(minWidth).maxWidth(maxWidth).maxHeight(maxHeight).border(inset);
                if (rows != null) s.width(minWidth).height(maxHeight);
            });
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

        void highlight(int index) {
            if (index != highlighted) {
                optionAttribute(highlighted, "data-highlighted", null);
                highlighted = index;
                optionAttribute(index, "data-highlighted", "");
            }
            if (rows == null) scrollIntoView(children.get(index));
            else {
                revealHighlight = true;
                runtime.markBoundsDirty();
            }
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

    /** Lay out only the mounted slice, translating its origin into the full scroll range. */
    private final class VirtualMenu extends Menu {
        private float pitch;
        private int paddingTop;
        private int viewportHeight;

        @Override int rowHeight() { return rows.height(); }

        @Override void syncLayoutStyle() {
            super.syncLayoutStyle();
            rows.configureWindow(this, pitch);
        }

        @Override int measuredContentHeight(Layout content) {
            int height = innerViewportHeight();
            float step = rows.pitch(style.layoutStyle().gapY(), content);
            int top = Math.round(content.padding().top());
            if (pitch != step || paddingTop != top || viewportHeight != height) {
                pitch = step;
                paddingTop = top;
                viewportHeight = height;
                scrollStep(pitch);
                revealHighlight = highlighted >= 0;
            }
            return rows.contentHeight(options.size(), pitch, content);
        }

        @Override int preferredHeight() {
            int count = Math.min(options.size(), VISIBLE_ROWS);
            return rows.contentHeight(count, pitch, childContainerLayout().layout()) + frameHeight();
        }

        @Override int childOriginOffsetY() {
            return super.childOriginOffsetY() + FixedRows.offset(first, pitch);
        }

        @Override void onAfterLayout() { runtime.afterGeometry(this); }

        @Override void onGeometryReady() {
            if (runtime == null) return;
            rows.syncGap(this, pitch);
            int height = viewportHeight;
            if (height <= 0) return;
            if (revealHighlight) {
                revealHighlight = false;
                float top = paddingTop + highlighted * pitch;
                if (top < scrollY() || rowHeight() > height) scrollTo(0, top);
                else if (top + rowHeight() > scrollY() + height) scrollTo(0, top + rowHeight() - height);
            }
            long start = (long) Math.round(scrollY()) - paddingTop;
            int nextFirst = rows.first(options.size(), pitch, start, overscan);
            int end = rows.end(options.size(), pitch, start + height, overscan);
            if (nextFirst == first && end - nextFirst == children.size()) return;
            List<Button> mounted = new ArrayList<>(end - nextFirst);
            for (int index = nextFirst; index < end; index++) {
                Button option = optionAt(index);
                mounted.add(option != null ? option : new Option(index));
            }
            first = nextFirst;
            replaceChildrenInternal(mounted);
        }
    }
}
