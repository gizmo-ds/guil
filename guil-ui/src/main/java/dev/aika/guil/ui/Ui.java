package dev.aika.guil.ui;

import dev.aika.guil.Measure;

import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/** Factories for retained GUIL UI elements and controls. */
public final class Ui {
    private Ui() { }

    public static UiNode column(UiNode... children) { return UiNode.container(false, children); }
    public static UiNode row(UiNode... children) { return UiNode.container(true, children); }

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

    public static Button button(String label) {
        return new Button(Objects.requireNonNull(label, "label must not be null"));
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
}
