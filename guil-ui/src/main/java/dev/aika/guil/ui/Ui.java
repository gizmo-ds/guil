package dev.aika.guil.ui;

import dev.aika.guil.Display;
import dev.aika.guil.GridPlacement;
import dev.aika.guil.LayoutStyle;
import dev.aika.guil.Measure;
import dev.aika.guil.Node;
import dev.aika.guil.Size;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.ToIntFunction;

/** Factories for retained GUIL UI elements and controls. */
public final class Ui {
    private static final LayoutStyle STACK_CELL_STYLE = LayoutStyle.builder()
        .display(Display.GRID)
        .gridColumn(GridPlacement.line(1), GridPlacement.line(2))
        .gridRow(GridPlacement.line(1), GridPlacement.line(2))
        .build();
    private static final UiStyle DIVIDER_STYLE = UiStyle.builder().fillWidth().height(1).clearDeclarations().build();

    private Ui() { }

    /** Creates a vertical flex container with cross-axis stretch by default. */
    public static UiNode column(UiNode... children) { return UiNode.container(false, children); }

    /** Creates a horizontal flex container with cross-axis stretch by default. */
    public static UiNode row(UiNode... children) { return UiNode.container(true, children); }

    /**
     * Fills the available space by default and builds one child from the allocated content size
     * in logical pixels. The child is retained until the width or height changes. Keep the
     * container's dimensions independent of the returned child's intrinsic size.
     */
    public static UiNode responsive(Function<? super Size, ? extends UiNode> builder) {
        return new ResponsiveNode(builder);
    }

    /**
     * Fills the available width and lets the child determine the height by default.
     * Rebuilds only when the content width in logical pixels changes, so a child can
     * grow or shrink in a vertical scroll view without losing its local state.
     * Keep the container's width independent of the returned child's intrinsic width
     * to avoid oscillating between layouts.
     */
    public static UiNode responsiveWidth(IntFunction<? extends UiNode> builder) {
        return new ResponsiveNode(builder);
    }

    /**
     * Creates a column that mounts the selected {@link Element} in its own scope.
     * Returning {@code null} leaves the column empty. Changing the selection disposes
     * the previous page and its local state. A failed mount leaves the current page in place.
     */
    public static <T> UiNode switchOn(ReadOnlyState<T> selection, Function<? super T, ? extends Element> page) {
        Objects.requireNonNull(page, "page selector must not be null");
        UiNode container = column();
        return container.bind(selection, value -> container.switchElement(() -> page.apply(value)));
    }

    /** A clipped, pannable and zoomable world. Place ordinary children in {@link InfiniteCanvas#world()}. */
    public static InfiniteCanvas infiniteCanvas() { return new InfiniteCanvas(column()); }

    /** A keyed world with a preload margin in viewport pixels. The source owns the world children. */
    public static <K> InfiniteCanvas infiniteCanvas(double overscan, CanvasItemSource<K> source) {
        return new InfiniteCanvas(new CanvasWindow<>(overscan, source));
    }

    /** Two retained panes separated by a draggable divider. Defaults to equal widths. */
    public static Split split(UiNode first, UiNode second) { return new Split(first, second); }

    /** Creates a grid container using the layout engine's automatic grid placement. */
    public static UiNode grid(UiNode... children) {
        return new UiNode(Node.column(UiNode.validateDetachedChildren(children)).display(Display.GRID),
            Arrays.asList(children), true).styleType("grid");
    }

    /** Layers children in one shared grid cell, sized to their maximum intrinsic width and height. */
    public static UiNode stack(UiNode... children) {
        UiNode.validateDetachedChildren(children);
        UiNode[] cells = new UiNode[children.length];
        for (int i = 0; i < children.length; i++) {
            UiNode child = children[i];
            cells[i] = new UiNode(Node.grid(child.layout).style(STACK_CELL_STYLE), List.of(child));
        }
        return grid(cells).styleType("stack");
    }

    /** Flexible empty space for use in a row or column. */
    public static UiNode spacer() {
        return new UiNode(Node.leaf().flexGrow(1), List.of(), false).styleType("spacer");
    }

    /** Creates a fixed-size square spacer. */
    public static UiNode spacer(float size) {
        return new UiNode(Node.leaf().size(size, size), List.of(), false).styleType("spacer");
    }

    /** Creates a one-pixel horizontal divider painted with the active theme's control border color. */
    public static CustomNode divider() {
        return custom(context -> {
            UiRect visible = context.visibleBounds();
            int border = context.theme().controlBorder();
            if (!visible.isEmpty() && (border >>> 24) != 0 && context.node().style().backgroundColor() == null) {
                context.canvas().fillRect(visible.left(), visible.top(), visible.right(), visible.bottom(), border);
            }
        }).style(DIVIDER_STYLE).styleType("divider");
    }

    public static TextNode text(String text) { return TextNode.plain(text, false); }

    /** Creates an unwrapped rich or host-native text node aligned to the logical start. */
    public static UiNode text(TextContent text) { return Labels.create(text); }

    /** Creates a rich or host-native text node with the requested wrapping and alignment. */
    public static UiNode text(TextContent text, boolean wrap, TextHorizontalAlign align) {
        return Labels.create(text, wrap, align);
    }

    public static <T> TextNode text(ReadOnlyState<T> state, Function<T, String> formatter) {
        return TextNode.plain(state, formatter, false);
    }

    public static TextNode multilineText(String text) { return TextNode.plain(text, true); }

    public static <T> TextNode multilineText(ReadOnlyState<T> state, Function<T, String> formatter) {
        return TextNode.plain(state, formatter, true);
    }

    public static TextNode richText(RichText text) { return new TextNode(text, false); }

    /** Renders a semantic inline tree with the built-in text layout. */
    public static TextNode inlineText(InlineContent content) { return new TextNode(content); }

    /** Formats semantic inline content on mount and whenever the bound state changes. */
    public static <T> TextNode inlineText(ReadOnlyState<T> state, Function<T, InlineContent> formatter) {
        return TextNode.inline(state, formatter);
    }

    /** Delegates semantic text layout, painting and source hit testing to a native engine. */
    public static HostTextNode hostText(InlineContent content, HostTextLayoutEngine engine) {
        return new HostTextNode(content, engine);
    }

    public static <T> TextNode richText(ReadOnlyState<T> state, Function<T, RichText> formatter) {
        return TextNode.rich(state, formatter, false);
    }

    /** Creates a text node whose content is supplied by the active UI host. */
    public static HostTextNode hostText(HostText text) { return new HostTextNode(text); }

    /** Creates host text from reactive state, applying the formatter initially and on each update. */
    public static <T> HostTextNode hostText(ReadOnlyState<T> state, Function<T, HostText> formatter) {
        Objects.requireNonNull(state, "state must not be null");
        Objects.requireNonNull(formatter, "formatter must not be null");
        HostTextNode node = new HostTextNode(Objects.requireNonNull(formatter.apply(state.get()),
            "formatted host text must not be null"));
        node.bind(state, value -> node.text(Objects.requireNonNull(formatter.apply(value),
            "formatted host text must not be null")));
        return node;
    }

    public static Button button(String label) { return new Button(label); }
    public static Button button(TextContent label) { return new Button(label); }

    /** Creates a button with arbitrary retained child content. */
    public static Button button(UiNode... content) { return new Button(content); }

    public static CycleButton<String> cycleButton(String... options) {
        return cycleButton(List.of(options), Function.identity());
    }

    public static <T> CycleButton<T> cycleButton(List<T> options, Function<? super T, String> label) {
        return cycleButtonContent(options, Labels.plain(label));
    }

    /** Formats each option once, retaining separate nodes for each appearance of its label. */
    public static <T> CycleButton<T> cycleButtonContent(List<T> options,
            Function<? super T, ? extends TextContent> label) {
        return new CycleButton<>(options, label);
    }

    public static Dropdown<String> dropdown(String... options) {
        return dropdown(List.of(options), Function.identity());
    }

    public static <T> Dropdown<T> dropdown(List<T> options, Function<? super T, String> label) {
        return dropdownContent(options, Labels.plain(label));
    }

    /** Formats each label on first use and caches it by index, independently of the mounted menu rows. */
    public static <T> Dropdown<T> dropdownContent(List<T> options,
            Function<? super T, ? extends TextContent> label) {
        return new Dropdown<>(options, label);
    }

    /** Creates a single-selection tree with initially collapsed branches. */
    public static Tree tree(Tree.Item... roots) { return new Tree(roots); }

    /** Creates tabs whose contents stay mounted when hidden. */
    public static Tabs tabs(Tabs.Tab... tabs) { return new Tabs(tabs); }

    /** Creates a collapsed panel with a clickable header. */
    public static Collapsible collapsible(String label, UiNode content) { return new Collapsible(label, content); }
    public static Collapsible collapsible(TextContent label, UiNode content) { return new Collapsible(label, content); }

    /** A checkbox without a label, so no text line or label gap is reserved. */
    public static Checkbox checkbox() { return new Checkbox(null); }
    public static Checkbox checkbox(State<Boolean> checked) { return checkbox().checked(checked); }
    public static Checkbox checkbox(String label) { return checkbox(RichText.plain(label)); }
    public static Checkbox checkbox(String label, State<Boolean> checked) { return checkbox(label).checked(checked); }
    public static Checkbox checkbox(TextContent label) { return new Checkbox(Labels.create(label)); }
    public static Checkbox checkbox(TextContent label, State<Boolean> checked) { return checkbox(label).checked(checked); }

    /** Radios sharing the same selection form a group. A null selection value means no option is checked. */
    public static <T> Radio<T> radio(String label, T value, State<T> selection) {
        return radio(RichText.plain(label), value, selection);
    }

    public static <T> Radio<T> radio(TextContent label, T value, State<T> selection) {
        return new Radio<>(Labels.create(label), value, selection);
    }

    public static <T> Radio<T> radio(T value, State<T> selection) {
        return new Radio<>(null, value, selection);
    }

    /** A boolean switch, optionally bound to a state and labelled like a checkbox. */
    public static Switch toggleSwitch() { return new Switch(null); }
    public static Switch toggleSwitch(State<Boolean> checked) { return toggleSwitch().checked(checked); }
    public static Switch toggleSwitch(String label) { return toggleSwitch(RichText.plain(label)); }
    public static Switch toggleSwitch(String label, State<Boolean> checked) { return toggleSwitch(label).checked(checked); }
    public static Switch toggleSwitch(TextContent label) { return new Switch(Labels.create(label)); }
    public static Switch toggleSwitch(TextContent label, State<Boolean> checked) { return toggleSwitch(label).checked(checked); }

    public static Slider slider(double min, double max) {
        return new Slider(min, max);
    }

    public static Slider slider(double min, double max, State<Double> value) {
        return slider(min, max).value(value);
    }

    /** Two independently adjustable endpoints, initially spanning the whole range. */
    public static RangeSlider rangeSlider(double min, double max) {
        return new RangeSlider(min, max, null, null);
    }

    /** Binds the endpoints to two distinct states, for example a pair of number fields. */
    public static RangeSlider rangeSlider(double min, double max, State<Double> lower, State<Double> upper) {
        return new RangeSlider(min, max, Objects.requireNonNull(lower, "lower"), Objects.requireNonNull(upper, "upper"));
    }

    public static ColorSwatch colorSwatch(int argb) { return new ColorSwatch().value(argb); }
    public static ColorSwatch colorSwatch(ReadOnlyState<Integer> value) { return new ColorSwatch().value(value); }

    public static ColorArea colorArea(int argb) { return new ColorArea().value(argb); }
    public static ColorArea colorArea(State<Integer> value) { return new ColorArea().value(value); }

    public static ColorPicker colorPicker(int argb) { return new ColorPicker().value(argb); }
    public static ColorPicker colorPicker(State<Integer> value) { return new ColorPicker().value(value); }

    public static ColorField colorField(int argb) { return new ColorField().value(argb); }
    public static ColorField colorField(State<Integer> value) { return new ColorField().value(value); }

    /** Creates a percentage indicator with an input range of 0 to 1. */
    public static ProgressBar progressBar() { return progressBar(0, 1); }

    public static ProgressBar progressBar(double min, double max) {
        return new ProgressBar(min, max);
    }

    public static ProgressBar progressBar(double min, double max, ReadOnlyState<? extends Number> value) {
        return progressBar(min, max).value(value);
    }

    /** Creates a validated numeric editor with step buttons. */
    public static NumberField numberField(double min, double max) { return new NumberField(min, max); }

    public static NumberField numberField(double min, double max, State<Double> value) {
        return numberField(min, max).value(value);
    }

    public static TextField textField() {
        return new TextField();
    }

    public static TextField textField(State<String> value) {
        return textField().text(value);
    }

    /** Creates a multiline editor where Enter inserts a line break. */
    public static TextArea textArea() { return new TextArea(); }

    public static TextArea textArea(State<String> value) { return textArea().text(value); }

    public static ScrollView scroll(UiNode... children) {
        return new ScrollView(false, true, children);
    }

    public static ScrollView scrollHorizontal(UiNode... children) {
        return new ScrollView(true, false, children);
    }

    public static ScrollView scrollBoth(UiNode... children) {
        return new ScrollView(true, true, children);
    }

    public static CustomNode custom() {
        return new CustomNode();
    }

    public static CustomNode custom(CustomPainter painter) {
        return new CustomNode(null, painter);
    }

    public static CustomNode custom(Measure measure, CustomPainter painter) {
        return new CustomNode(measure, painter);
    }

    /** Creates a reactive vertical list container whose children are rebuilt whenever {@code items} changes. */
    public static <T> UiNode list(ReadOnlyState<List<T>> items, Function<T, UiNode> itemBuilder) {
        Objects.requireNonNull(items, "items must not be null");
        Objects.requireNonNull(itemBuilder, "itemBuilder must not be null");
        return column().bindChildren(items, list -> {
            if (list == null || list.isEmpty()) return List.of();
            List<UiNode> result = new ArrayList<>(list.size());
            for (T item : list) result.add(itemBuilder.apply(item));
            return result;
        });
    }

    /** Creates a reactive list that reuses each item node by its stable key. */
    public static <T, K> UiNode list(
        ReadOnlyState<List<T>> items,
        Function<T, K> key,
        Function<T, UiNode> itemBuilder,
        BiConsumer<T, UiNode> itemUpdater
    ) {
        Objects.requireNonNull(items, "items must not be null");
        Objects.requireNonNull(key, "key must not be null");
        Objects.requireNonNull(itemBuilder, "itemBuilder must not be null");
        Objects.requireNonNull(itemUpdater, "itemUpdater must not be null");
        Map<K, UiNode> retained = new LinkedHashMap<>();
        UiNode container = column();
        return container.bind(items, values -> {
            if (values == null || values.isEmpty()) {
                container.clearChildren();
                retained.clear();
                return;
            }
            Map<K, T> keyed = new LinkedHashMap<>(values.size());
            for (T value : values) {
                K itemKey = Objects.requireNonNull(key.apply(value), "list item key must not be null");
                if (keyed.putIfAbsent(itemKey, value) != null) {
                    throw new IllegalArgumentException("Duplicate list item key: " + itemKey);
                }
            }
            Map<K, UiNode> next = new LinkedHashMap<>(keyed.size());
            for (Map.Entry<K, T> entry : keyed.entrySet()) {
                UiNode node = retained.get(entry.getKey());
                if (node == null) node = Objects.requireNonNull(itemBuilder.apply(entry.getValue()), "itemBuilder returned null");
                else itemUpdater.accept(entry.getValue(), node);
                next.put(entry.getKey(), node);
            }
            container.replaceChildren(List.copyOf(next.values()));
            retained.clear();
            retained.putAll(next);
        });
    }

    /** Creates a vertically scrolling list that mounts only a fixed-height viewport window. */
    public static <T, K> ScrollView virtualList(
        ReadOnlyState<List<T>> items,
        int rowHeight,
        Function<T, K> key,
        Function<T, UiNode> itemBuilder,
        BiConsumer<T, UiNode> itemUpdater
    ) {
        return new VirtualList<>(items, rowHeight, key, itemBuilder, itemUpdater);
    }

    /** Creates a virtual list from a fixed snapshot with a positive pixel estimate for unmeasured rows. */
    public static <T, K> VariableVirtualList<T, K> variableVirtualList(
        List<T> items,
        int estimatedHeight,
        Function<T, K> key,
        Function<T, UiNode> itemBuilder
    ) {
        return variableVirtualList(items, constantEstimate(estimatedHeight), key, itemBuilder);
    }

    /**
     * Reads the items once at construction, without a scope or subscription. Keys must be stable
     * and unique. Estimates are positive pixels excluding gaps and list padding.
     */
    public static <T, K> VariableVirtualList<T, K> variableVirtualList(
        List<T> items,
        ToIntFunction<T> estimatedHeight,
        Function<T, K> key,
        Function<T, UiNode> itemBuilder
    ) {
        return new VariableVirtualList<>(items, estimatedHeight, key, itemBuilder);
    }

    private static <T> ToIntFunction<T> constantEstimate(int estimatedHeight) {
        if (estimatedHeight <= 0) throw new IllegalArgumentException("estimatedHeight must be positive");
        return item -> estimatedHeight;
    }

    /** Creates a naturally sized virtual list with a positive pixel estimate for unmeasured rows. */
    public static <T, K> VariableVirtualList<T, K> variableVirtualList(
        ReadOnlyState<List<T>> items,
        int estimatedHeight,
        Function<T, K> key,
        Function<T, UiNode> itemBuilder,
        BiConsumer<T, UiNode> itemUpdater
    ) {
        return variableVirtualList(items, constantEstimate(estimatedHeight), key, itemBuilder, itemUpdater);
    }

    /**
     * Creates a vertical list with stable unique keys. Estimates are positive pixels excluding gaps
     * and list padding. Mounted rows use their natural layout height. Use immutable item snapshots
     * so changed values invalidate cached heights and update retained nodes.
     */
    public static <T, K> VariableVirtualList<T, K> variableVirtualList(
        ReadOnlyState<List<T>> items,
        ToIntFunction<T> estimatedHeight,
        Function<T, K> key,
        Function<T, UiNode> itemBuilder,
        BiConsumer<T, UiNode> itemUpdater
    ) {
        return new VariableVirtualList<>(items, estimatedHeight, key, itemBuilder, itemUpdater);
    }
}
