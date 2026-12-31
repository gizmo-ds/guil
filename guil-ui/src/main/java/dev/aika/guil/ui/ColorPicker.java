package dev.aika.guil.ui;

import dev.aika.guil.Align;
import dev.aika.guil.FlexWrap;
import dev.aika.guil.Length;
import dev.aika.guil.Node;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.IntConsumer;

/** Inline ARGB editor. Valid user edits are live; an invalid draft never replaces the color. */
public final class ColorPicker extends ColorEditor<ColorPicker> {
    @Override ColorPicker self() { return this; }

    @Override String defaultStyleType() { return "color-picker"; }

    private final ColorArea area = new ColorArea();
    private final Slider hue = new Slider(0, 360);
    private final Slider opacity = new Slider(0, 255);
    private final ColorSwatch current = new ColorSwatch();
    private final ColorSwatch original = new ColorSwatch();
    private final Button restore = swatchButton(original);
    private final UiNode summary;
    private final TextField hex = new TextField();
    private final UiNode palette = UiNode.container(true);
    private boolean fixedOriginal;
    private State<Integer> boundState;
    private IntConsumer onChange;

    ColorPicker() {
        super(Node.column(), List.of());
        defaultStyle(s -> s.width(196).maxWidth(Length.percent(100)).gap(3));
        area.partOf(this, "area").defaultStyle(s -> s.height(72).minWidth(0))
            .onHsvChange(() -> edited(false));
        scale(hue, "hue", ColorPicker::paintHue).onChange(h -> {
            area.hsv(h, area.saturation(), area.brightness());
            edited(false);
        });
        scale(opacity, "alpha", this::paintAlpha).onChange(a -> {
            area.value((int) a << 24 | value() & 0xffffff);
            edited(false);
        });

        current.partOf(this, "current").defaultStyle(s -> s.size(20, 16));
        restore.partOf(this, "original");
        restore.internalAction(() -> choose(original.value(), false));
        hex.partOf(this, "hex").style(s -> s.minWidth(0)).defaultStyle(s -> s.grow(1).minHeight(20).padding(2))
            .onChange(this::editHex).onSubmit(text -> refresh(false));
        hex.overlayPainter(ctx -> {
            if (!hex.valid()) {
                int color = ctx.theme().invalidBorderColor();
                drawOutline(ctx.canvas(), ctx.bounds(), ctx.visibleBounds(), (color >>> 24) == 0 ? 0xffdc3545 : color);
            }
        });
        summary = UiNode.container(true, current, restore, hex).partOf(this, "summary")
            .defaultStyle(s -> s.alignItems(Align.CENTER).gap(3));

        palette.partOf(this, "presets").defaultStyle(s -> s.flexWrap(FlexWrap.WRAP).gap(2)).visible(false);
        declareChildPart("preset");
        replaceChildrenInternal(List.of(area, hue, opacity, summary, palette));
        refresh(false);
    }

    private Slider scale(Slider slider, String part, CustomPainter painter) {
        return slider.partOf(this, part).step(1).defaultStyle(s -> s.height(14))
            .scale(painter).partPainter("thumb", ColorPicker::paintThumb);
    }

    private static Button swatchButton(ColorSwatch swatch) {
        return new Button(swatch.defaultStyle(s -> s.size(16, 16))).style(s -> s.padding(2));
    }

    public ColorArea area() { return area; }
    public Slider hueSlider() { return hue; }
    public Slider alphaSlider() { return opacity; }
    public TextField hexField() { return hex; }
    public int value() { return current.value(); }
    public int original() { return original.value(); }
    public boolean alpha() { return opacity.visible(); }

    /** External writes are silent and update the restore point unless fixed by {@link #original(int)}. */
    public ColorPicker value(int argb) {
        checkMutation();
        if (argb == value() && valid()) return this;
        if (!fixedOriginal) original.value(argb);
        area.value(argb);
        refresh(false);
        return this;
    }

    public ColorPicker value(State<Integer> state) {
        bindReplacing("value", state, ignored -> {
            Integer next = state.get();
            // A synchronous or batched echo must not normalize the HEX draft or reset HSV.
            if (next != null && next != value()) value(next);
        });
        boundState = state;
        return this;
    }

    public ColorPicker original(int argb) {
        checkMutation();
        fixedOriginal = true;
        original.value(argb);
        return this;
    }

    public ColorPicker onChange(IntConsumer listener) {
        checkMutation();
        onChange = Objects.requireNonNull(listener, "listener must not be null");
        return this;
    }

    /** Disabling alpha preserves it across all user edits, including presets and restore. */
    public ColorPicker alpha(boolean enabled) {
        checkMutation();
        if (enabled == alpha()) return this;
        opacity.visible(enabled);
        refresh(false);
        return this;
    }

    @Override
    ColorPicker visibilityChanged() {
        area.visible(showArea());
        hue.visible(showHue());
        current.visible(showPreview());
        restore.visible(showPreview());
        hex.visible(showHex());
        summary.visible(showPreview() || showHex());
        updateValidity();
        return this;
    }

    // Prefer editing the color over restoring it.
    boolean focusEditor(boolean keyboard) {
        for (UiNode editor : List.of(area, hue, opacity, hex)) {
            if (runtime.focus(editor, keyboard)) return true;
        }
        if (!palette.children.isEmpty() && runtime.focus(palette.children.get(0), keyboard)) return true;
        return runtime.focus(restore, keyboard);
    }

    public ColorPicker presets(int... colors) {
        checkMutation();
        List<Button> buttons = new ArrayList<>(colors.length);
        for (int color : colors) {
            Button button = swatchButton(new ColorSwatch().value(color)).partOf(this, "preset");
            button.internalAction(() -> choose(color, false));
            buttons.add(button);
        }
        palette.replaceChildren(buttons).visible(!buttons.isEmpty());
        return this;
    }

    /** Invalid input remains invalid on blur, including when focus moves to a popup's OK button. */
    public boolean valid() {
        return !showHex() || hex.valid();
    }

    private void editHex(String text) {
        if (!text.startsWith("#") || text.length() != 7 && !(alpha() && text.length() == 9)) {
            invalidHex();
            return;
        }
        int argb;
        try {
            argb = GcssColor.parse(text);
        } catch (IllegalArgumentException ex) {
            invalidHex();
            return;
        }
        choose(argb, true);
    }

    private void invalidHex() {
        hex.valid(false);
        updateValidity();
    }

    private void updateValidity() {
        boolean valid = valid();
        gcssState(GcssData.VALID, valid);
        gcssState(GcssData.INVALID, !valid);
    }

    private void choose(int color, boolean keepHex) {
        area.value(alpha() ? color : (value() & 0xff000000) | (color & 0xffffff));
        edited(keepHex);
    }

    private void edited(boolean keepHex) {
        int previous = value();
        refresh(keepHex);
        if (value() == previous) return;
        if (boundState != null) boundState.set(value());
        if (onChange != null && previous != value()) onChange.accept(value());
    }

    // The area owns the exact HSV coordinates, even when changing them leaves ARGB unchanged.
    private void refresh(boolean keepHex) {
        int color = area.value();
        current.value(color);
        hue.value(area.hue());
        opacity.value(color >>> 24);
        if (!keepHex) hex.text(GcssColor.hex(color, alpha()));
        hex.valid(true);
        updateValidity();
    }

    private static void paintHue(PaintContext context) {
        UiRect b = context.bounds();
        boolean rtl = context.node().isRtl();
        for (int i = 0; i < 6; i++) {
            int left = b.left() + i * b.width() / 6;
            int right = b.left() + (i + 1) * b.width() / 6;
            int start = ColorMath.argb((rtl ? 6 - i : i) * 60, 1, 1, 255);
            int end = ColorMath.argb((rtl ? 5 - i : i + 1) * 60, 1, 1, 255);
            context.canvas().fillGradientRect(left, b.top(), right, b.bottom(), start, end, true);
        }
    }

    private void paintAlpha(PaintContext context) {
        UiRect b = context.bounds();
        ColorMath.checker(context.canvas(), b);
        int rgb = value() & 0xffffff;
        boolean rtl = opacity.isRtl();
        context.canvas().fillGradientRect(b.left(), b.top(), b.right(), b.bottom(),
            rtl ? rgb | 0xff000000 : rgb, rtl ? rgb : rgb | 0xff000000, true);
    }

    private static void paintThumb(PaintContext context) {
        context.paintDefault();
        UiRect b = context.bounds();
        drawOutline(context.canvas(), b, context.visibleBounds(), 0xff000000);
        UiRect inner = new UiRect(b.left() + 1, b.top() + 1, b.right() - 1, b.bottom() - 1);
        drawOutline(context.canvas(), inner, context.visibleBounds(), 0xffffffff);
    }
}
