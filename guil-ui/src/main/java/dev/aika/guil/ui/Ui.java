package dev.aika.guil.ui;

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
