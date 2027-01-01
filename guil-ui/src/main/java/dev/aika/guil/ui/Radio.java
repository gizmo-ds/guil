package dev.aika.guil.ui;

import java.util.Objects;

/** A single option in the group defined by a shared selection state. */
public final class Radio<T> extends ChoiceControl<Radio<T>, T> {
    private static final int SIZE = 12;
    private final T value;
    private final State<T> selection;

    Radio(UiNode label, T value, State<T> selection) {
        super(SIZE, SIZE, label);
        this.value = Objects.requireNonNull(value, "value must not be null");
        this.selection = Objects.requireNonNull(selection, "selection must not be null");
        createPart("indicator").bounds(this::indicatorBounds);
        createPart("mark").bounds(this::markBounds);
        bind(selection, selected -> {
            gcssState(GcssData.CHECKED, Objects.equals(value, selected));
            if (runtime != null) runtime.invalidateHover();
        });
    }

    @Override Radio<T> self() { return this; }
    @Override String defaultStyleType() { return "radio"; }
    @Override void onInvalidateTextMetrics() { sizeSlot("indicator", SIZE, SIZE); }

    public T value() { return value; }
    public boolean checked() { return Objects.equals(value, selection.get()); }
    State<T> selection() { return selection; }

    @Override
    boolean onKeyDown(UiKey key, int modifiers) {
        if (disabled || runtime == null) return false;
        return switch (key) {
            case LEFT -> runtime.moveRadioFocus(this, isRtl() ? 1 : -1);
            case RIGHT -> runtime.moveRadioFocus(this, isRtl() ? -1 : 1);
            case UP -> runtime.moveRadioFocus(this, -1);
            case DOWN -> runtime.moveRadioFocus(this, 1);
            default -> super.onKeyDown(key, modifiers);
        };
    }

    @Override
    void selectFromUser() {
        if (disabled || checked()) return;
        selection.set(value);
        notifyUserChange(value);
    }

    /** Unclipped indicator box in the same untransformed space as {@link #bounds()}. */
    public UiRect indicatorBounds() { return slotBounds(); }

    private UiRect markBounds() {
        UiRect box = indicatorBounds();
        if (!checked() || box.isEmpty()) return UiRect.EMPTY;
        int diameter = Math.min(box.width(), box.height()) / 2;
        return ControlPart.center(partStyle("mark"), box, diameter, diameter);
    }

    @Override
    void paintIndicator(PaintContext context) {
        UiStyle indicator = partStyle("indicator");
        UiRect box = indicatorBounds();
        if (box.isEmpty() || "hidden".equals(indicator.property("visibility", String.class))) return;
        if (indicator == UiStyle.DEFAULT) {
            ControlPart.paint(context, this, "indicator", indicator, box, 0, 0, null, Radio::paintRing);
        } else {
            ControlPart.paint(context, this, "indicator", indicator, box, context.theme().controlBackground());
        }
        if (!checked()) return;
        UiStyle mark = partStyle("mark");
        if (mark == UiStyle.DEFAULT) {
            ControlPart.paint(context, this, "mark", mark, markBounds(), 0, 0, null, Radio::paintDot);
        } else {
            ControlPart.paint(context, this, "mark", mark, markBounds(), ControlPart.markColor(context, mark));
        }
    }

    private static void paintRing(PaintContext context) {
        UiRect box = context.bounds();
        double radius = Math.min(box.width(), box.height()) / 2.0;
        UiTheme theme = context.theme();
        int border = ControlPart.indicatorBorder(context);
        if ((theme.controlBackground() >>> 24) != 0) {
            context.canvas().fillRoundedRect(box.left(), box.top(), box.right(), box.bottom(), radius, theme.controlBackground());
        }
        if ((border >>> 24) != 0) {
            context.canvas().strokeRoundedRect(box.left(), box.top(), box.right(), box.bottom(), radius, 1, border);
        }
    }

    private static void paintDot(PaintContext context) {
        UiRect box = context.bounds();
        int color = context.theme().accentColor();
        if ((color >>> 24) != 0) {
            context.canvas().fillRoundedRect(box.left(), box.top(), box.right(), box.bottom(),
                Math.min(box.width(), box.height()) / 2.0, color);
        }
    }
}
