package dev.aika.guil.ui;

import dev.aika.guil.Display;
import dev.aika.guil.GridPlacement;
import dev.aika.guil.Measure;
import dev.aika.guil.Node;
import dev.aika.guil.Size;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;

/** Factories for retained GUIL UI elements and controls. */
public final class Ui {
    private Ui() { }

    public static UiNode column(UiNode... children) { return UiNode.container(false, children); }
    public static UiNode row(UiNode... children) { return UiNode.container(true, children); }

    /** Creates a grid container using the layout engine's automatic grid placement. */
    public static UiNode grid(UiNode... children) {
        return column(children).style(style -> style.display(Display.GRID));
    }

    /** Layers children in one shared grid cell, sized to their maximum intrinsic width and height. */
    public static UiNode stack(UiNode... children) {
        Objects.requireNonNull(children, "children must not be null");
        Set<UiNode> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (UiNode child : children) {
            Objects.requireNonNull(child, "child must not be null");
            if (!seen.add(child)) throw new IllegalArgumentException("Duplicate child node in stack()");
            if (child.parent != null || child.runtime != null) {
                throw new IllegalArgumentException("UiNode already has a parent");
            }
        }
        UiNode[] cells = new UiNode[children.length];
        for (int i = 0; i < children.length; i++) {
            UiNode child = children[i];
            Node cellLayout = Node.grid(child.layout).editStyle(style -> style
                .gridColumn(GridPlacement.line(1), GridPlacement.line(2))
                .gridRow(GridPlacement.line(1), GridPlacement.line(2)));
            cells[i] = new UiNode(cellLayout, List.of(child));
        }
        return grid(cells);
    }

    /** Flexible empty space for use in a row or column. */
    public static UiNode spacer() {
        return custom(input -> new Size(0, 0), null).style(style -> style.flexGrow(1));
    }

    /** Creates a fixed-size square spacer. */
    public static UiNode spacer(float size) {
        return custom(input -> new Size(size, size), null).style(style -> style.size(size, size));
    }

    /** Creates a one-pixel horizontal divider painted with the active theme's control border color. */
    public static CustomNode divider() {
        return custom(input -> new Size(0, 1), context -> {
            UiRect visible = context.visibleBounds();
            if (!visible.isEmpty()) {
                context.canvas().fillRect(visible.left(), visible.top(), visible.right(), visible.bottom(),
                    context.theme().controlBorder());
            }
        }).style(style -> style.fillWidth().height(1));
    }

    public static TextNode text(String text) { return TextNode.plain(text, false); }

    public static <T> TextNode text(State<T> state, Function<T, String> formatter) {
        return TextNode.plain(state, formatter, false);
    }

    public static TextNode multilineText(String text) { return TextNode.plain(text, true); }

    public static <T> TextNode multilineText(State<T> state, Function<T, String> formatter) {
        return TextNode.plain(state, formatter, true);
    }

    public static TextNode richText(RichText text) { return new TextNode(text, false); }

    public static <T> TextNode richText(State<T> state, Function<T, RichText> formatter) {
        return TextNode.rich(state, formatter, false);
    }

    /** Creates a text node whose content is supplied by the active UI host. */
    public static HostTextNode hostText(HostText text) {
        return new HostTextNode(Objects.requireNonNull(text, "text must not be null"));
    }

    /** Creates host text from reactive state, applying the formatter initially and on each update. */
    public static <T> HostTextNode hostText(State<T> state, Function<T, HostText> formatter) {
        Objects.requireNonNull(state, "state must not be null");
        Objects.requireNonNull(formatter, "formatter must not be null");
        HostTextNode node = new HostTextNode(Objects.requireNonNull(formatter.apply(state.get()),
            "formatted host text must not be null"));
        node.bind(state, value -> node.text(Objects.requireNonNull(formatter.apply(value),
            "formatted host text must not be null")));
        return node;
    }

    public static Button button(String label) {
        return new Button(Objects.requireNonNull(label, "label must not be null"));
    }

    public static Button button(RichText label) {
        return new Button(Objects.requireNonNull(label, "label must not be null"));
    }

    /** Creates a button with arbitrary retained child content. */
    public static Button button(UiNode... content) {
        return new Button(content);
    }

    public static Checkbox checkbox(String label) {
        return new Checkbox(Objects.requireNonNull(label, "label must not be null"));
    }

    public static Checkbox checkbox(String label, State<Boolean> checked) {
        return checkbox(label).checked(checked);
    }

    public static Slider slider(double min, double max) {
        return new Slider(min, max);
    }

    public static Slider slider(double min, double max, State<Double> value) {
        return slider(min, max).value(value);
    }

    public static TextField textField() {
        return new TextField();
    }

    public static TextField textField(State<String> value) {
        return textField().text(value);
    }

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
    public static <T> UiNode list(State<List<T>> items, Function<T, UiNode> itemBuilder) {
        Objects.requireNonNull(items, "items must not be null");
        Objects.requireNonNull(itemBuilder, "itemBuilder must not be null");
        return column().bindChildren(items, list -> {
            if (list == null || list.isEmpty()) return List.of();
            return list.stream().map(itemBuilder).toList();
        });
    }

    /** Creates a reactive list that reuses each item node by its stable key. */
    public static <T, K> UiNode list(
        State<List<T>> items,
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
            List<K> keys = new ArrayList<>(values.size());
            Set<K> unique = new HashSet<>();
            for (T value : values) {
                K itemKey = Objects.requireNonNull(key.apply(value), "list item key must not be null");
                if (!unique.add(itemKey)) throw new IllegalArgumentException("Duplicate list item key: " + itemKey);
                keys.add(itemKey);
            }
            Map<K, UiNode> next = new LinkedHashMap<>();
            for (int index = 0; index < values.size(); index++) {
                T value = values.get(index);
                K itemKey = keys.get(index);
                UiNode node = retained.get(itemKey);
                if (node == null) node = Objects.requireNonNull(itemBuilder.apply(value), "itemBuilder returned null");
                else itemUpdater.accept(value, node);
                next.put(itemKey, node);
            }
            container.setChildren(List.copyOf(next.values()));
            retained.clear();
            retained.putAll(next);
        });
    }

    /** Creates a vertically scrolling list that mounts only a fixed-height viewport window. */
    public static <T, K> ScrollView virtualList(
        State<List<T>> items,
        int rowHeight,
        Function<T, K> key,
        Function<T, UiNode> itemBuilder,
        BiConsumer<T, UiNode> itemUpdater
    ) {
        return new VirtualList<>(items, rowHeight, key, itemBuilder, itemUpdater);
    }
}
