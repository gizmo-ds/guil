package dev.aika.guil.ui;

import dev.aika.guil.Node;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.function.DoubleConsumer;

/**
 * A numeric text field with {@code −}/{@code +} step buttons.
 *
 * <p>The text field is always editable. Typed text that parses to a finite value inside
 * {@code [min, max]} updates {@link #value()} immediately. Text that parses to a finite value
 * outside the range, or that cannot become a number, leaves the last committed value untouched and
 * marks the field invalid ({@link #valid()} returns {@code false}). Empty strings, a lone sign, a
 * decimal point, or an unfinished exponent such as {@code "1e"} are treated as intermediate input
 * and do not mark the field invalid.</p>
 *
 * <p>Pressing Enter commits and normalizes the text: an in-range value is reformatted, while
 * invalid or out-of-range text is replaced by the last committed value. The step buttons and the
 * mouse wheel always commit immediately and normalize the text. A positive wheel delta increments
 * the value, and the wheel is only handled while the editor or one of the step buttons has focus so
 * that it does not steal scroll gestures from surrounding content. Blur does not normalize text
 * because the underlying text field exposes no blur callback.</p>
 *
 * <p>Programmatic {@link #value(double)} and external writes through a bound
 * {@link State} clamp to the range but never fire {@link #onChange(DoubleConsumer)}. An external
 * write that is numerically identical to the current value is ignored so an in-progress draft is
 * preserved. Changes made by typing, stepping, or the wheel fire {@code onChange} only when the
 * committed numeric value actually changes. Stepping uses the configured {@link #step(double)} and
 * is clamped to {@code [min, max]}; typed values are accepted exactly and are not snapped to the
 * step grid.</p>
 */
public final class NumberField extends FluentNode<NumberField> {
    @Override
    NumberField self() { return this; }

    @Override String defaultStyleType() { return "number"; }

    private final double min;
    private final double max;
    private final TextField field;
    private final Button decrementButton;
    private final Button incrementButton;

    private double value;
    private double step = 1.0;
    private State<Double> boundState;
    private DoubleConsumer onChange;
    private boolean valid = true;
    private boolean publishingDraft, stepping;
    private Integer invalidBorderColor;

    NumberField(double min, double max) {
        this(min, max, createParts());
    }

    private NumberField(double min, double max, Parts parts) {
        super(Node.row(parts.field.layout, parts.decrementButton.layout, parts.incrementButton.layout),
            List.of(parts.field, parts.decrementButton, parts.incrementButton), false);
        if (!Double.isFinite(min) || !Double.isFinite(max) || max < min) {
            throw new IllegalArgumentException("NumberField requires finite min <= max");
        }
        this.min = min;
        this.max = max;
        this.field = parts.field;
        this.decrementButton = parts.decrementButton;
        this.incrementButton = parts.incrementButton;
        this.value = min;

        field.partOf(this, "input");
        decrementButton.partOf(this, "decrement");
        incrementButton.partOf(this, "increment");
        field.text(formatValue(value));
        gcssState(GcssData.READ_WRITE, true);
        setValid(true);
        field.onChange(this::onTextEdited);
        field.onSubmit(ignored -> {
            if (!readOnly()) field.replaceFromUser(formatValue(value));
        });
        decrementButton.onClick(() -> adjust(-1));
        incrementButton.onClick(() -> adjust(1));
    }

    private static Parts createParts() {
        return new Parts(new TextField(Node.leaf().flexGrow(1).minWidth(0)), new Button("−"), new Button("+"));
    }

    public double min() { return min; }
    public double max() { return max; }
    public double value() { return value; }
    public double step() { return step; }

    /** The current editor text, which may be intermediate or invalid. */
    public String text() { return field.text(); }

    /** Whether the editor text is committable or intermediate; {@code false} only when it cannot be committed. */
    public boolean valid() { return valid; }

    /** Programmatically sets the committed value, clamping to the range without firing {@code onChange}. */
    public NumberField value(double value) {
        checkMutation();
        this.value = clamp(value);
        field.restoreDraft = null;
        field.text(formatValue(this.value));
        setValid(true);
        return this;
    }

    /** Two-way reactive binding to a numeric {@link State}; external writes are clamped. */
    public NumberField value(State<Double> state) {
        Objects.requireNonNull(state, "state must not be null");
        bindReplacing("value", state, ignored -> {
            Double value = state.get();
            if (value == null) return;
            // Ignore numerically identical emissions, including deferred batched echoes, so a draft
            // such as "07" is not normalized just because the bound state observed the same value.
            if (Double.doubleToLongBits(value) == Double.doubleToLongBits(this.value)) return;
            NumberField.this.value(value);
        });
        if (boundState != state) field.clearHistory();
        this.boundState = state;
        return this;
    }

    /** Sets the positive step used by the buttons and mouse wheel. Typed values are not snapped. */
    public NumberField step(double step) {
        checkMutation();
        if (!Double.isFinite(step) || step <= 0.0) {
            throw new IllegalArgumentException("step must be positive and finite");
        }
        this.step = step;
        return this;
    }

    /** Called whenever a user-initiated commit changes the numeric value. */
    public NumberField onChange(DoubleConsumer listener) {
        Objects.requireNonNull(listener, "listener must not be null");
        checkMutation();
        this.onChange = listener;
        return this;
    }

    /** Returns the invalid outline ARGB override, or {@code null} to use the theme color. */
    public Integer invalidBorderColor() { return invalidBorderColor; }

    /** Sets the invalid outline ARGB color. Pass {@code null} to use the theme color again. */
    public NumberField invalidBorderColor(Integer color) {
        checkMutation();
        this.invalidBorderColor = color;
        return this;
    }

    public NumberField disabled(boolean disabled) {
        setDisabled(disabled);
        applyDisabledToChildren(disabled);
        return this;
    }

    public NumberField disabled(ReadOnlyState<Boolean> state) {
        Objects.requireNonNull(state, "state must not be null");
        bindReplacing("disabled", state, value -> {
            boolean disabled = Boolean.TRUE.equals(value);
            setDisabled(disabled);
            applyDisabledToChildren(disabled);
        });
        return this;
    }

    public boolean disabled() { return disabled; }

    public boolean readOnly() { return field.readOnly(); }

    public NumberField readOnly(boolean value) {
        checkMutation();
        field.readOnly(value);
        gcssState(GcssData.READ_WRITE, !value);
        updateValidityStates();
        applyDisabledToChildren(disabled);
        return this;
    }

    public NumberField readOnly(ReadOnlyState<Boolean> state) {
        bindReplacing("readOnly", state, value -> readOnly(Boolean.TRUE.equals(value)));
        return this;
    }

    private void applyDisabledToChildren(boolean disabled) {
        field.disabled(disabled);
        decrementButton.disabled(disabled || readOnly());
        incrementButton.disabled(disabled || readOnly());
    }

    @Override boolean isScrollable() { return true; }

    @Override
    boolean onMouseScroll(double x, double y, double deltaX, double deltaY) {
        if (disabled || readOnly() || !Double.isFinite(deltaY) || deltaY == 0.0 || !hasFocusWithin()) return false;
        if (adjust(deltaY > 0.0 ? 1 : -1) && runtime != null) {
            runtime.feedback(UiHost.Feedback.SLIDER_STEP, this);
        }
        return true;
    }

    private boolean hasFocusWithin() {
        if (runtime == null) return false;
        UiNode focused = runtime.focused();
        return focused == field || focused == decrementButton || focused == incrementButton;
    }

    @Override
    void paintOverlay(PaintContext context) {
        if (valid || readOnly() || disabled) return;
        int color = invalidBorderColor != null ? invalidBorderColor : context.theme().invalidBorderColor();
        if ((color >>> 24) == 0) return;
        // The editor may carry its own paint transform; map its local bounds through that geometry
        // so the outline lands on the painted editor rather than on the untransformed layout rect.
        // Use the package-private visible rect: the public accessor already maps through geometry.
        VisualGeometry geometry = field.localGeometry;
        UiRect bounds = geometry == VisualGeometry.IDENTITY ? field.bounds() : geometry.screenRect(field.bounds());
        UiRect visible = geometry == VisualGeometry.IDENTITY
            ? field.visibleBounds : geometry.screenRect(field.visibleBounds);
        if (visible.isEmpty()) return;
        drawOutline(context.canvas(), bounds, visible, color);
    }

    private boolean adjust(double direction) {
        if (disabled || readOnly()) return false;
        double previous = value;
        stepping = true;
        try { field.replaceFromUser(formatValue(steppedValue(direction))); }
        finally { stepping = false; }
        return value != previous;
    }

    private double steppedValue(double direction) {
        BigDecimal delta = BigDecimal.valueOf(step).multiply(BigDecimal.valueOf(direction));
        BigDecimal next = BigDecimal.valueOf(value).add(delta);
        // Compare before converting so a huge finite step cannot overflow to infinity and clamp to
        // the opposite bound.
        if (next.compareTo(BigDecimal.valueOf(min)) <= 0) return min;
        if (next.compareTo(BigDecimal.valueOf(max)) >= 0) return max;
        return next.doubleValue();
    }

    private void onTextEdited(String text) {
        Double parsed = parseFinite(text);
        if (parsed == null || parsed < min || parsed > max) {
            setValid(parsed == null && isIntermediate(text));
            // This draft alone cannot reconstruct the last valid number on undo.
            double committed = value;
            boolean wasValid = valid;
            field.restoreDraft = () -> {
                setValid(wasValid);
                commitValue(committed);
            };
            return;
        }
        field.restoreDraft = null;
        setValid(true);
        publishingDraft = !stepping;
        try { commitValue(clamp(parsed)); }
        finally { publishingDraft = false; }
    }

    // A bound endpoint may narrow the valid range while we publish a keystroke. Keep the
    // user's text editable until it becomes valid or Enter restores the constrained value.
    void constrainDraft(State<Double> state, double constrained) {
        if (!publishingDraft || boundState != state || value == constrained) return;
        value = clamp(constrained);
        setValid(false);
    }

    private void commitValue(double next) {
        long previous = Double.doubleToLongBits(value);
        if (Double.doubleToLongBits(next) == previous) return;
        value = next;
        if (boundState != null) boundState.set(next);
        // A synchronous observer may have normalized the value back to the previous one.
        if (onChange != null && Double.doubleToLongBits(value) != previous) onChange.accept(value);
    }

    private void setValid(boolean valid) {
        this.valid = valid;
        field.valid(valid);
        updateValidityStates();
    }

    private void updateValidityStates() {
        gcssState(GcssData.VALID, !readOnly() && valid);
        gcssState(GcssData.INVALID, !readOnly() && !valid);
    }

    private double clamp(double raw) {
        if (!Double.isFinite(raw)) return min;
        double clamped = Math.max(min, Math.min(max, raw));
        return clamped == 0.0 ? 0.0 : clamped;
    }

    private static Double parseFinite(String text) {
        try {
            double parsed = Double.parseDouble(text);
            return Double.isFinite(parsed) ? parsed : null;
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static boolean isIntermediate(String text) {
        if (text.isEmpty()) return true;
        for (char digit = '0'; digit <= '9'; digit++) {
            if (parseFinite(text + digit) != null) return true;
        }
        return false;
    }

    private static String formatValue(double value) {
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }

    TextField textField() { return field; }
    Button decrementButton() { return decrementButton; }
    Button incrementButton() { return incrementButton; }

    private record Parts(TextField field, Button decrementButton, Button incrementButton) { }
}
