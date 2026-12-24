package dev.aika.guil.ui;

import java.util.function.Consumer;
import java.util.function.Function;

/** A focusable boolean toggle control with a checkbox indicator and label. */
public final class Checkbox extends ToggleControl<Checkbox> {
    @Override
    Checkbox self() { return this; }

    private static final int BOX_SIZE = 12;

    private boolean indeterminate;
    private State<Boolean> boundIndeterminate;

    Checkbox(String label) {
        this(RichText.plain(label));
    }

    Checkbox(TextContent label) {
        super(BOX_SIZE, BOX_SIZE, Labels.create(label));
        registerParts("indicator", "mark");
    }

    @Override void onInvalidateTextMetrics() { sizeSlot("indicator", BOX_SIZE, BOX_SIZE); }

    public boolean indeterminate() { return indeterminate; }

    /** The mixed indicator is independent of the checked value until user activation. */
    public Checkbox indeterminate(boolean value) {
        checkMutation();
        indeterminate = value;
        cssState(CssData.INDETERMINATE, value);
        return this;
    }

    public Checkbox indeterminate(State<Boolean> state) {
        bindReplacing("indeterminate", state, value -> indeterminate(Boolean.TRUE.equals(value)));
        boundIndeterminate = state;
        return this;
    }

    /** Unclipped indicator box in the same untransformed space as {@link #bounds()}. */
    public UiRect indicatorBounds() { return slotBounds(); }

    public Checkbox checked(boolean checked) { setChecked(checked); return this; }

    /** Two-way reactive binding to a boolean {@link State}. */
    public Checkbox checked(State<Boolean> state) { bindChecked(state); return this; }

    public Checkbox label(String label) { return label(RichText.plain(label)); }
    public Checkbox label(TextContent label) { setLabel(label); return this; }

    public <T> Checkbox label(ReadOnlyState<T> state, Function<? super T, String> formatter) {
        return labelContent(state, Labels.plain(formatter));
    }

    /** Binds a rich or native label, replacing the previous binding for this label. */
    public <T> Checkbox labelContent(ReadOnlyState<T> state, Function<? super T, ? extends TextContent> formatter) {
        bindLabel(state, formatter);
        return this;
    }

    public Checkbox onChange(Consumer<Boolean> listener) { setOnChange(listener); return this; }
    public Checkbox disabled(boolean disabled) { setDisabled(disabled); return this; }
    public Checkbox disabled(ReadOnlyState<Boolean> state) { bindDisabled(state); return this; }
    public Checkbox painter(CustomPainter painter) { setPainter(painter); return this; }

    @Override
    void updateFromUser(boolean next) {
        if (indeterminate) {
            indeterminate(false);
            if (boundIndeterminate != null) boundIndeterminate.set(false);
        }
        super.updateFromUser(next);
    }

    @Override CustomPainter themePainter(UiTheme theme) { return theme.checkboxPainter(); }

    @Override
    void paintIndicator(PaintContext context) {
        UiStyle indicator = partStyle("indicator");
        UiTheme theme = context.theme();
        UiRect box = indicatorBounds();
        ControlPart.paint(context, this, "indicator", indicator, box, theme.controlBackground());
        int border = context.focused() && !context.disabled() ? theme.controlFocusedBorder() : theme.controlBorder();
        if (indicator == UiStyle.DEFAULT && (border >>> 24) != 0 && !box.isEmpty()) {
            drawOutline(context.canvas(), box, context.visibleBounds().intersect(box), border);
        }
        if ((checked() || indeterminate) && !box.isEmpty()) {
            UiStyle mark = partStyle("mark");
            int color = mark.textColor() != null ? mark.textColor() : theme.accentColor();
            if (mark != UiStyle.DEFAULT || (color >>> 24) != 0) {
                UiRect rect = ControlPart.center(mark, box, box.width() - 4, indeterminate ? 2 : box.height() - 4);
                ControlPart.paint(context, this, "mark", mark, rect, color);
            }
        }
    }
}
