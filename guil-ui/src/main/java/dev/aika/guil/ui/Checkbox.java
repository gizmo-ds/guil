package dev.aika.guil.ui;

/** A focusable boolean toggle control with a checkbox indicator and an optional label. */
public final class Checkbox extends ToggleControl<Checkbox> {
    @Override
    Checkbox self() { return this; }

    @Override String defaultStyleType() { return "checkbox"; }

    private static final int BOX_SIZE = 12;

    private boolean indeterminate;
    private State<Boolean> boundIndeterminate;

    Checkbox(UiNode label) {
        super(BOX_SIZE, BOX_SIZE, label);
        createPart("indicator").bounds(this::indicatorBounds);
        createPart("mark").bounds(() -> markBounds(indicatorBounds()));
    }

    @Override void onInvalidateTextMetrics() { sizeSlot("indicator", BOX_SIZE, BOX_SIZE); }

    public boolean indeterminate() { return indeterminate; }

    /** The mixed indicator is independent of the checked value until user activation. */
    public Checkbox indeterminate(boolean value) {
        checkMutation();
        indeterminate = value;
        if (runtime != null) runtime.invalidateHover();
        gcssState(GcssData.INDETERMINATE, value);
        return this;
    }

    public Checkbox indeterminate(State<Boolean> state) {
        bindReplacing("indeterminate", state, value -> indeterminate(Boolean.TRUE.equals(value)));
        boundIndeterminate = state;
        return this;
    }

    /** Unclipped indicator box in the same untransformed space as {@link #bounds()}. */
    public UiRect indicatorBounds() { return slotBounds(); }

    @Override
    void updateFromUser(boolean next) {
        if (indeterminate) {
            indeterminate(false);
            if (boundIndeterminate != null) boundIndeterminate.set(false);
        }
        super.updateFromUser(next);
    }

    @Override
    void paintIndicator(PaintContext context) {
        UiStyle indicator = partStyle("indicator");
        UiTheme theme = context.theme();
        UiRect box = indicatorBounds();
        int border = context.focused() && !context.disabled() ? theme.controlFocusedBorder() : theme.controlBorder();
        ControlPart.paint(context, this, "indicator", indicator, box, theme.controlBackground(),
            indicator == UiStyle.DEFAULT ? border : 0);
        if ((checked() || indeterminate) && !box.isEmpty()) {
            UiStyle mark = partStyle("mark");
            int color = mark.textColor() != null ? mark.textColor() : theme.accentColor();
            ControlPart.paint(context, this, "mark", mark, markBounds(box), color);
        }
    }

    private UiRect markBounds(UiRect box) {
        if (!checked() && !indeterminate || box.isEmpty()) return UiRect.EMPTY;
        return ControlPart.center(partStyle("mark"), box, box.width() - 4, indeterminate ? 2 : box.height() - 4);
    }
}
