package dev.aika.guil.ui;

import dev.aika.guil.Align;
import dev.aika.guil.Node;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

/** A focusable boolean toggle control with a checkbox indicator and label. */
public final class Checkbox extends FluentNode<Checkbox> {
    @Override
    Checkbox self() { return this; }

    private static final int BOX_SIZE = 12;

    private final UiNode boxNode;
    private UiNode labelNode;
    private boolean checked;
    private boolean indeterminate;
    private State<Boolean> boundIndeterminate;
    private State<Boolean> boundState;
    private Consumer<Boolean> onChange;
    private CustomPainter painter;

    Checkbox(String label) {
        this(RichText.plain(label));
    }

    Checkbox(TextContent label) {
        this(new UiNode(Node.leaf().size(BOX_SIZE, BOX_SIZE), List.of(), false), Labels.create(label));
    }

    private Checkbox(UiNode boxNode, UiNode labelNode) {
        super(Node.row(boxNode.layout, labelNode.layout).alignItems(Align.CENTER), List.of(boxNode, labelNode), false);
        this.boxNode = boxNode;
        this.labelNode = labelNode.partOf(this, "label");
        registerParts("indicator", "mark");
    }

    @Override
    void onInvalidateTextMetrics() {
        // Reserve the indicator's CSS box in the row, without painting it as a second child surface.
        var indicator = partStyle("indicator").layoutStyle();
        var slot = indicator.toBuilder().border(0);
        if (indicator.width().isAuto()) slot.width(BOX_SIZE);
        if (indicator.height().isAuto()) slot.height(BOX_SIZE);
        boxNode.applyStyle(UiStyle.fromLayout(slot.build()));
    }

    public boolean checked() { return checked; }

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
    public UiRect indicatorBounds() { return boxNode.isEffectivelyVisible() ? boxNode.bounds() : UiRect.EMPTY; }

    public Checkbox checked(boolean checked) {
        checkMutation();
        if (this.checked == checked) return this;
        this.checked = checked;
        cssState(CssData.CHECKED, checked);
        return this;
    }

    /** Two-way reactive binding to a boolean {@link State}. */
    public Checkbox checked(State<Boolean> state) {
        Objects.requireNonNull(state, "state must not be null");
        bindReplacing("checked", state, value -> checked(Boolean.TRUE.equals(value)));
        this.boundState = state;
        return this;
    }

    public Checkbox label(String label) { return label(RichText.plain(label)); }

    public Checkbox label(TextContent label) {
        labelNode = Labels.update(this, labelNode, label);
        return this;
    }

    public <T> Checkbox label(ReadOnlyState<T> state, Function<? super T, String> formatter) {
        return labelContent(state, Labels.plain(formatter));
    }

    /** Binds a rich or native label, replacing the previous binding for this label. */
    public <T> Checkbox labelContent(ReadOnlyState<T> state, Function<? super T, ? extends TextContent> formatter) {
        Objects.requireNonNull(formatter, "formatter must not be null");
        bindReplacing("label", state, value -> label(formatter.apply(value)));
        return this;
    }

    public Checkbox onChange(Consumer<Boolean> listener) {
        Objects.requireNonNull(listener, "listener must not be null");
        checkMutation();
        this.onChange = listener;
        return this;
    }

    public Checkbox disabled(boolean disabled) { setDisabled(disabled); return this; }
    public Checkbox disabled(ReadOnlyState<Boolean> state) { bindDisabled(state); return this; }
    public boolean disabled() { return disabled; }

    public Checkbox painter(CustomPainter painter) {
        checkMutation();
        this.painter = painter;
        return this;
    }

    private void toggle() {
        if (disabled) return;
        boolean next = !checked;
        if (indeterminate) {
            indeterminate(false);
            if (boundIndeterminate != null) boundIndeterminate.set(false);
        }
        checked(next);
        if (boundState != null) boundState.set(next);
        if (runtime != null) runtime.feedback(UiHost.Feedback.CHECKBOX_TOGGLE, this);
        if (onChange != null) onChange.accept(next);
    }

    @Override CursorShape defaultCursor(double x, double y) {
        return CursorShape.POINTER;
    }

    @Override boolean isFocusableNode() { return true; }

    @Override
    boolean onMouseDown(double x, double y, int button) { return button == 0 && !disabled; }

    @Override
    boolean onMouseUp(double x, double y, int button, boolean inside) {
        if (button == 0 && !disabled && inside) { toggle(); return true; }
        return false;
    }

    @Override
    boolean onKeyDown(UiKey key, int modifiers) {
        if (!disabled && (key == UiKey.ENTER || key == UiKey.SPACE)) { toggle(); return true; }
        return false;
    }

    @Override
    void paintSelf(PaintContext context) {
        if (context.visibleBounds().isEmpty()) return;
        CustomPainter delegate = painter != null ? painter : context.theme().checkboxPainter();
        if (delegate != null) { delegate.paint(context); return; }
        super.paintSelf(context);
        UiStyle indicator = partStyle("indicator");
        UiTheme theme = context.theme();
        UiRect box = indicatorBounds();
        ControlPart.paint(context, this, "indicator", indicator, box, theme.controlBackground());
        int border = context.focused() && !context.disabled() ? theme.controlFocusedBorder() : theme.controlBorder();
        if (indicator == UiStyle.DEFAULT && (border >>> 24) != 0 && !box.isEmpty()) {
            drawOutline(context.canvas(), box, context.visibleBounds().intersect(box), border);
        }
        if ((checked || indeterminate) && !box.isEmpty()) {
            UiStyle mark = partStyle("mark");
            int color = mark.textColor() != null ? mark.textColor() : theme.accentColor();
            if (mark != UiStyle.DEFAULT || (color >>> 24) != 0) {
                UiRect rect = ControlPart.center(mark, box, box.width() - 4, indeterminate ? 2 : box.height() - 4);
                ControlPart.paint(context, this, "mark", mark, rect, color);
            }
        }
        paintFocusOutline(context);
    }
}
