package dev.aika.guil.ui;

import java.util.function.Consumer;
import java.util.function.Function;

/** Boolean state binding and activation for checkboxes and switches. */
abstract class ToggleControl<S extends ToggleControl<S>> extends ChoiceControl<S, Boolean> {
    private boolean checked;
    private State<Boolean> boundState;

    ToggleControl(int width, int height, UiNode labelNode) {
        super(width, height, labelNode);
    }

    public boolean checked() { return checked; }

    public S checked(boolean value) {
        checkMutation();
        if (checked == value) return self();
        checked = value;
        if (runtime != null) runtime.invalidateHover();
        gcssState(GcssData.CHECKED, value);
        onCheckedChanged();
        return self();
    }

    void onCheckedChanged() { }

    /** Two-way reactive binding to a boolean {@link State}. */
    public S checked(State<Boolean> state) {
        bindReplacing("checked", state, value -> checked(Boolean.TRUE.equals(value)));
        boundState = state;
        return self();
    }

    // Preserve the erased ToggleControl return type for already compiled Checkbox and Switch callers.
    @Override public S label(String label) { return super.label(label); }
    @Override public S label(TextContent label) { return super.label(label); }
    @Override public <T> S label(ReadOnlyState<T> state, Function<? super T, String> formatter) {
        return super.label(state, formatter);
    }
    @Override public <T> S labelContent(ReadOnlyState<T> state, Function<? super T, ? extends TextContent> formatter) {
        return super.labelContent(state, formatter);
    }
    @Override public S onChange(Consumer<Boolean> listener) { return super.onChange(listener); }
    @Override public S disabled(boolean disabled) { return super.disabled(disabled); }
    @Override public S disabled(ReadOnlyState<Boolean> state) { return super.disabled(state); }
    @Override public S painter(CustomPainter painter) { return super.painter(painter); }

    @Override void selectFromUser() { updateFromUser(!checked); }

    void updateFromUser(boolean next) {
        checked(next);
        if (boundState != null) boundState.set(next);
        notifyUserChange(next);
    }
}
