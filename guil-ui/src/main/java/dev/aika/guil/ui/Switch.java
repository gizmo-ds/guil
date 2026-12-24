package dev.aika.guil.ui;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

/** A two-state toggle with a sliding thumb and an optional label. */
public final class Switch extends ToggleControl<Switch> {
    private static final int TRACK_WIDTH = 28;
    private static final int TRACK_HEIGHT = 16;
    private static final int INSET = 2;

    private Motion thumbMotion;
    private MotionTrack position;
    private boolean laidOut;
    private SwitchLabel checkedLabel;
    private SwitchLabel uncheckedLabel;
    private CustomPainter trackPainter;
    private CustomPainter thumbPainter;

    Switch(UiNode label) {
        super(TRACK_WIDTH, TRACK_HEIGHT, label);
        createPart("track").bounds(this::trackBounds);
        createPart("thumb").bounds(this::thumbBounds);
    }

    @Override Switch self() { return this; }

    @Override void onMount(UiRuntime owner) {
        if (checkedLabel != null || uncheckedLabel != null) onInvalidateTextMetrics();
    }

    @Override void onInvalidateTextMetrics() {
        int width = TRACK_WIDTH;
        int height = TRACK_HEIGHT;
        if (runtime != null && (checkedLabel != null || uncheckedLabel != null)) {
            // Size for both states so toggling doesn't move neighbouring controls.
            UiStyle track = partStyle("track");
            UiStyle text = track == UiStyle.DEFAULT ? style : track;
            if (checkedLabel != null) checkedLabel.measure(runtime.textMeasurer(), text);
            if (uncheckedLabel != null) uncheckedLabel.measure(runtime.textMeasurer(), text);
            int labelWidth = Math.max(checkedLabel == null ? 0 : checkedLabel.width(),
                uncheckedLabel == null ? 0 : uncheckedLabel.width());
            int labelHeight = Math.max(checkedLabel == null ? 0 : checkedLabel.height(),
                uncheckedLabel == null ? 0 : uncheckedLabel.height());
            height = Math.max(height, labelHeight + 2 * INSET);
            var trackHeight = track.layoutStyle().height();
            var thumbWidth = partStyle("thumb").layoutStyle().width();
            int diameter = trackHeight.isPx() ? Math.round(trackHeight.pixels()) : height;
            int thumb = thumbWidth.isPx() ? Math.round(thumbWidth.pixels()) : diameter - 2 * INSET;
            width = Math.max(width, thumb + labelWidth + 6 * INSET);
        }
        sizeSlot("track", width, height);
    }

    /** Animates subsequent changes to the checked state. Pass null to snap immediately (the default). */
    public Switch thumbMotion(Motion motion) {
        checkMutation();
        thumbMotion = motion;
        if (isAnimating()) onCheckedChanged();
        return this;
    }

    /** Whether the thumb needs another frame from {@link UiRuntime#render(PaintCanvas)}. */
    public boolean isAnimating() { return position != null && position.active(); }

    @Override void onAfterLayout() { laidOut = true; }

    @Override void onUnmount() {
        laidOut = false;
        stopMotion();
    }

    private void stopMotion() {
        if (isAnimating()) {
            position.snapTo(checked() ? 1 : 0);
            runtime.trackPartMotion(position);
        }
        position = null;
    }

    @Override void onCheckedChanged() {
        // The first state binding is applied during mount, before layout.
        if (!laidOut) return;
        if (thumbMotion == null || runtime.isRebinding(this)) {
            stopMotion();
        } else {
            if (position == null) position = new MotionTrack(checked() ? 0 : 1);
            position.retarget(checked() ? 1 : 0, thumbMotion, runtime.nanoTime());
            runtime.trackPartMotion(position);
        }
        runtime.invalidateHover();
    }

    public Switch checked(boolean checked) { setChecked(checked); return this; }

    /** Two-way reactive binding to a boolean {@link State}. */
    public Switch checked(State<Boolean> state) { bindChecked(state); return this; }

    public Switch label(String label) { return label(RichText.plain(label)); }
    public Switch label(TextContent label) { setLabel(label); return this; }

    public <T> Switch label(ReadOnlyState<T> state, Function<? super T, String> formatter) {
        return labelContent(state, Labels.plain(formatter));
    }

    public <T> Switch labelContent(ReadOnlyState<T> state, Function<? super T, ? extends TextContent> formatter) {
        bindLabel(state, formatter);
        return this;
    }

    /** Text inside the track while checked, separate from the external label. */
    public Switch checkedLabel(String label) { return checkedLabel(RichText.plain(label)); }
    public Switch checkedLabel(TextContent label) { return trackLabel(true, label); }

    public <T> Switch checkedLabel(ReadOnlyState<T> state, Function<? super T, String> formatter) {
        return checkedLabelContent(state, Labels.plain(formatter));
    }

    public <T> Switch checkedLabelContent(ReadOnlyState<T> state, Function<? super T, ? extends TextContent> formatter) {
        return bindTrackLabel(true, state, formatter);
    }

    /** Text inside the track while unchecked. An empty string clears the label. */
    public Switch uncheckedLabel(String label) { return uncheckedLabel(RichText.plain(label)); }
    public Switch uncheckedLabel(TextContent label) { return trackLabel(false, label); }

    public <T> Switch uncheckedLabel(ReadOnlyState<T> state, Function<? super T, String> formatter) {
        return uncheckedLabelContent(state, Labels.plain(formatter));
    }

    public <T> Switch uncheckedLabelContent(ReadOnlyState<T> state, Function<? super T, ? extends TextContent> formatter) {
        return bindTrackLabel(false, state, formatter);
    }

    private Switch trackLabel(boolean on, TextContent content) {
        checkMutation();
        Objects.requireNonNull(content, "label must not be null");
        SwitchLabel current = on ? checkedLabel : uncheckedLabel;
        if (current != null && current.content.equals(content)) return this;
        SwitchLabel next = content instanceof RichText rich && rich.isEmpty() ? null : new SwitchLabel(content);
        if (on) checkedLabel = next;
        else uncheckedLabel = next;
        if (runtime != null) onInvalidateTextMetrics();
        return this;
    }

    private <T> Switch bindTrackLabel(boolean on, ReadOnlyState<T> state,
                                      Function<? super T, ? extends TextContent> formatter) {
        Objects.requireNonNull(formatter, "formatter must not be null");
        bindReplacing(on ? "checkedLabel" : "uncheckedLabel", state, value -> trackLabel(on, formatter.apply(value)));
        return this;
    }

    /** Called after a user toggle, not for programmatic changes. */
    public Switch onChange(Consumer<Boolean> listener) { setOnChange(listener); return this; }
    public Switch disabled(boolean disabled) { setDisabled(disabled); return this; }
    public Switch disabled(ReadOnlyState<Boolean> state) { bindDisabled(state); return this; }
    public Switch painter(CustomPainter painter) { setPainter(painter); return this; }

    /** Paints over the track surface, beneath the state text and thumb. Null restores the theme painter. */
    public Switch trackPainter(CustomPainter painter) { checkMutation(); trackPainter = painter; return this; }

    /** Paints content such as an icon over the moving thumb. Null restores the theme painter. */
    public Switch thumbPainter(CustomPainter painter) { checkMutation(); thumbPainter = painter; return this; }

    /** Unclipped track in the same untransformed space as {@link #bounds()}. */
    public UiRect trackBounds() { return slotBounds(); }

    /** Unclipped thumb at the current animation frame, from logical start (off) to end (on). */
    public UiRect thumbBounds() {
        UiRect track = trackBounds();
        if (track.isEmpty()) return UiRect.EMPTY;
        UiStyle thumb = partStyle("thumb");
        int diameter = Math.max(1, Math.min(track.width(), track.height()) - INSET * 2);
        int width = ControlPart.size(thumb, true, track.width(), diameter);
        int height = ControlPart.size(thumb, false, track.height(), diameter);
        if (width == 0 || height == 0) return UiRect.EMPTY;
        int inset = Math.min(INSET, (track.width() - width) / 2);
        double progress = position == null ? (checked() ? 1 : 0) : Math.max(0, Math.min(1, position.value()));
        int offset = (int) Math.round(progress * (track.width() - width - 2 * inset));
        int left = isRtl() ? track.right() - inset - width - offset : track.left() + inset + offset;
        int top = track.top() + (track.height() - height) / 2;
        return new UiRect(left, top, left + width, top + height);
    }

    @Override CustomPainter themePainter(UiTheme theme) { return theme.switchPainter(); }

    @Override
    void paintIndicator(PaintContext context) {
        UiTheme theme = context.theme();
        UiRect track = trackBounds();
        UiStyle rail = partStyle("track");
        if (track.isEmpty() || "hidden".equals(rail.property("visibility", String.class))) return;
        int background = checked() ? theme.accentColor() : theme.controlBackground();
        ControlPart.paint(context, this, "track", rail, track, background);
        CustomPainter surface = trackPainter != null ? trackPainter : theme.switchTrackPainter();
        if (surface != null) paintPart(context, "track", track, rail, surface);

        SwitchLabel label = checked() ? checkedLabel : uncheckedLabel;
        UiStyle thumb = partStyle("thumb");
        CustomPainter icon = thumbPainter != null ? thumbPainter : theme.switchThumbPainter();
        int color = context.disabled() ? theme.buttonDisabledBackground()
            : context.pressed() ? theme.buttonPressedBackground() : theme.buttonHoverBackground();
        if (label == null && icon == null && thumb == UiStyle.DEFAULT && (color >>> 24) == 0) return;
        UiRect knob = thumbBounds();
        if (label != null) paintLabel(context, rail, label, track, knob);
        if (knob.isEmpty() || "hidden".equals(thumb.property("visibility", String.class))) return;
        ControlPart.paint(context, this, "thumb", thumb, knob, color);
        if (icon != null) paintPart(context, "thumb", knob, thumb, icon);
    }

    private void paintLabel(PaintContext context, UiStyle rail, SwitchLabel label, UiRect track, UiRect knob) {
        // Keep the text stationary, revealing it as the thumb moves away.
        boolean left = checked() != isRtl();
        int start = track.left() + INSET + (left ? 0 : knob.width());
        int end = track.right() - INSET - (left ? knob.width() : 0);
        UiRect area = new UiRect(start, track.top(), end, track.bottom());
        if (!knob.isEmpty()) {
            if (left) end = Math.min(end, knob.left());
            else start = Math.max(start, knob.right());
        }
        UiRect clip = context.visibleBounds().intersect(new UiRect(start, track.top(), end, track.bottom()));
        if (!clip.isEmpty()) label.paint(context, rail == UiStyle.DEFAULT ? style : rail, area, clip);
    }

    private void paintPart(PaintContext context, String name, UiRect bounds, UiStyle style, CustomPainter painter) {
        UiRect clip = context.visibleBounds().intersect(bounds);
        if (clip.isEmpty()) return;
        StylePart part = partHandle(name);
        PaintCanvas canvas = context.canvas();
        canvas.pushClip(clip.left(), clip.top(), clip.right(), clip.bottom());
        try {
            painter.paint(new PaintContext(canvas, this, bounds, clip, part.hovered(), context.focused(), part.active(),
                context.disabled(), context.mouseX(), context.mouseY(),
                style.textColor() != null ? style.textColor() : context.textColor(),
                style.textShadow() != null ? style.textShadow() : context.textShadow(),
                context.nanoTime(), context.theme(), context.opacity(), context.focusVisible()));
        } finally {
            canvas.popClip();
        }
    }
}
