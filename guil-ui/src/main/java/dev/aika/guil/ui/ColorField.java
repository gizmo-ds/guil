package dev.aika.guil.ui;

import dev.aika.guil.Length;
import dev.aika.guil.Node;

import java.util.List;
import java.util.Objects;
import java.util.function.IntConsumer;

/** A compact ARGB field. Only accepting its popup writes to the bound state. */
public final class ColorField extends ColorEditor<ColorField> {
    @Override ColorField self() { return this; }

    @Override String defaultStyleType() { return "color-field"; }

    private final Button button;
    private final ColorSwatch swatch;
    private final TextNode label;
    private int value = 0xff000000;
    private State<Integer> boundState;
    private IntConsumer onPreview;
    private IntConsumer onCommit;
    private boolean alpha = true;
    private int[] presets = {};
    private String acceptLabel = "OK";
    private String cancelLabel = "Cancel";
    private final PopupController popup;

    ColorField() {
        this(new ColorSwatch(), TextNode.plain("", false));
    }

    private ColorField(ColorSwatch swatch, TextNode label) {
        this(new Button(swatch, label).defaultStyle(s -> s.gap(4)), swatch, label);
    }

    private ColorField(Button button, ColorSwatch swatch, TextNode label) {
        super(Node.column(button.layout).minWidth(0), List.of(button));
        this.button = button.partOf(this, "trigger");
        this.swatch = swatch.partOf(this, "swatch");
        this.label = label.partOf(this, "label");
        popup = new PopupController(this, button, this::open, this::restorePreview);
        declareChildPart("popup");
        declareChildPart("accept");
        declareChildPart("cancel");
        display(value);
    }

    public Button button() { return button; }
    public boolean isOpen() { return popup.isOpen(); }
    public int value() { return value; }

    /** A replacement from outside supersedes an outstanding draft. */
    public ColorField value(int argb) {
        checkMutation();
        if (argb != value) {
            value = argb;
            popup.close();
            display(value);
        }
        return this;
    }

    public ColorField value(State<Integer> state) {
        bindReplacing("value", state, color -> { if (color != null) value(color); });
        boundState = state;
        return this;
    }

    /** Hiding the alpha editor preserves the incoming alpha channel. */
    public ColorField alpha(boolean enabled) {
        checkMutation();
        if (alpha != enabled) {
            popup.close();
            alpha = enabled;
            display(value);
        }
        return this;
    }

    @Override public boolean alpha() { return alpha; }

    /** Configures the palette for the next opening. */
    public ColorField presets(int... colors) {
        checkMutation();
        presets = colors.clone();
        return this;
    }

    /** Configures the action labels for the next opening. */
    public ColorField labels(String accept, String cancel) {
        checkMutation();
        acceptLabel = Objects.requireNonNull(accept);
        cancelLabel = Objects.requireNonNull(cancel);
        return this;
    }

    /** Receives draft colors and, when a preview is discarded, the committed color. */
    public ColorField onPreview(IntConsumer listener) {
        checkMutation();
        onPreview = Objects.requireNonNull(listener);
        return this;
    }

    /** Runs once after the user accepts a changed color. */
    public ColorField onCommit(IntConsumer listener) {
        checkMutation();
        onCommit = Objects.requireNonNull(listener);
        return this;
    }

    public ColorField disabled(boolean disabled) {
        popup.disabled(disabled);
        return this;
    }

    public ColorField disabled(ReadOnlyState<Boolean> state) {
        bindReplacing("disabled", state, v -> disabled(Boolean.TRUE.equals(v)));
        return this;
    }

    public boolean disabled() { return button.disabled(); }

    @Override public ColorField visible(boolean visible) {
        super.visible(visible);
        if (!visible) popup.close();
        return this;
    }

    @Override public ColorField inputEnabled(boolean enabled) {
        super.inputEnabled(enabled);
        if (!enabled) popup.close();
        return this;
    }

    @Override void onUnmount() { popup.close(); }

    private void display(int argb) {
        swatch.value(argb);
        label.text(GcssColor.hex(argb, alpha));
    }

    private void open() {
        boolean keyboard = runtime.focusVisible();
        ColorPicker picker = new ColorPicker().value(value).alpha(alpha).original(value).presets(presets)
            .onChange(color -> {
                display(color);
                if (onPreview != null) onPreview.accept(color);
            });
        picker.copyVisibilityFrom(this);
        Button accept = new Button(acceptLabel).partOf(this, "accept").defaultStyle(s -> s.grow(1));
        Button cancel = new Button(cancelLabel).partOf(this, "cancel").defaultStyle(s -> s.grow(1));
        accept.internalAction(() -> accept(picker));
        cancel.internalAction(popup::close);
        UiNode panel = UiNode.container(false,
            new ScrollView(false, true, picker).defaultStyle(s -> s.minHeight(0)),
            UiNode.container(true, cancel, accept).defaultStyle(s -> s.gap(4).flexShrink(0))
        ).partOf(this, "popup").defaultStyle(s -> s.gap(4).width(208)
            .maxWidth(Length.percent(100)).maxHeight(Length.percent(100)));
        UiOverlay layer = popup.show(panel);
        if (layer == null) return;
        layer.anchorTo(button);
        if (!picker.focusEditor(keyboard)) runtime.focus(cancel, keyboard);
    }

    private void accept(ColorPicker picker) {
        if (!isOpen() || !picker.valid() || disabled() || !button.isInputEnabledInTree()) return;
        int color = picker.value();
        boolean changed = value != color;
        value = color;
        popup.close();
        if (!changed) return;
        if (boundState != null) boundState.set(color);
        if (onCommit != null) onCommit.accept(color);
    }

    private void restorePreview() {
        if (swatch.value() != value) {
            display(value);
            if (onPreview != null) onPreview.accept(value);
        }
    }
}
