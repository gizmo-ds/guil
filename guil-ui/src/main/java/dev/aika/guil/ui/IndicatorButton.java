package dev.aika.guil.ui;

import dev.aika.guil.Align;
import dev.aika.guil.Display;
import dev.aika.guil.Length;
import dev.aika.guil.Node;

import java.util.List;

/** A shrinkable label followed by an optional indicator in the button's interaction state. */
public abstract sealed class IndicatorButton extends Button permits Dropdown.Trigger, CycleButton.Trigger {
    private final String ltrGlyph;
    private final String rtlGlyph;
    private final Slot slot;

    IndicatorButton(String glyph) {
        this(glyph, TextNode.plain("", false).align(TextHorizontalAlign.CENTER).defaultStyle(s -> s.minWidth(0)),
            new Slot(" " + glyph));
    }

    private IndicatorButton(String glyph, UiNode label, Slot slot) {
        super(new Node[]{label.layout, slot.layout}, List.of(label, slot), label, false);
        ltrGlyph = " " + glyph;
        rtlGlyph = glyph + " ";
        this.slot = slot;
    }

    final void attachParts(UiNode owner, String indicator) {
        partOf(owner, "trigger");
        slot.partOf(owner, indicator);
    }

    /** Unclipped indicator in layout coordinates, or {@link UiRect#EMPTY} before layout or when hidden. */
    public final UiRect indicatorBounds() {
        return slot.isEffectivelyVisible() ? slot.bounds() : UiRect.EMPTY;
    }

    abstract int indicatorWidth(UiMetrics metrics);
    abstract IndicatorLayout indicatorLayout(UiMetrics metrics);

    private String glyph() { return isRtl() ? rtlGlyph : ltrGlyph; }

    @Override void onMount(UiRuntime owner) { slot.glyph.text(glyph()); }

    @Override void onAfterLayout() {
        if (!slot.glyph.text().equals(glyph())) runtime.afterGeometry(this);
    }

    @Override void onGeometryReady() { slot.glyph.text(glyph()); }

    /** A real part so typography, transforms and clipping also apply to the glyph. */
    static final class Slot extends UiNode {
        final TextNode glyph;
        private boolean styled;
        private int appliedWidth;
        private boolean appliedEnd;
        private boolean painted;

        Slot(String text) { this(TextNode.plain(text, false)); }

        private Slot(TextNode glyph) {
            super(Node.row(glyph.layout).center().flexShrink(0).display(Display.NONE), List.of(glyph), false);
            this.glyph = glyph;
            glyph.defaultStyle(s -> s.flexShrink(0));
            inputEnabled(false);
        }

        @Override void onMount(UiRuntime owner) { owner.trackThemeLayout(this); }

        @Override void onStyleChanged(UiStyle previous) {
            // Inherited color alone must not introduce a glyph into an otherwise unstyled control.
            UiStyle base = baseStyle();
            boolean next = gcss != null && !gcss.declarations.isEmpty() || base.declares("color")
                || base.declares("background-color") || base.declares("width") || base.declares("height");
            if (next != styled) {
                styled = next;
                markDirty();
            }
        }

        @Override void applyMetrics(UiMetrics metrics) {
            IndicatorButton trigger = parent instanceof IndicatorButton button ? button : null;
            int width = trigger == null ? UiMetrics.AUTO_INDICATOR : trigger.indicatorWidth(metrics);
            painted = trigger != null && partOwner.hasPartPainter(runtime.themeFor(this), partName);
            if (width == UiMetrics.AUTO_INDICATOR) width = styled || painted ? -1 : 0;
            boolean end = width != 0 && trigger != null && trigger.indicatorLayout(metrics) == IndicatorLayout.END;
            if (width == appliedWidth && end == appliedEnd) return;
            if (end != appliedEnd) {
                UiNode label = parent.children.get(0);
                UiStyle base = label.baseStyle();
                label.applyStyle(base.toBuilder().flexGrow(end ? 1 : 0).restoreDeclarations(base).build());
            }
            UiStyle base = baseStyle();
            applyStyle(base.toBuilder().display(width == 0 ? Display.NONE : Display.FLEX)
                .width(width < 0 ? Length.AUTO : Length.px(width)).alignSelf(end ? Align.STRETCH : Align.AUTO)
                .restoreDeclarations(base).build());
            appliedWidth = width;
            appliedEnd = end;
        }

        @Override UiRect clipChildrenTo(UiRect inheritedClip) {
            return super.clipChildrenTo(inheritedClip.intersect(bounds));
        }

        @Override PaintContext childPartContext(PaintContext context, StylePart part) {
            IndicatorButton button = (IndicatorButton) parent;
            int state = button.gcssStates();
            boolean focused = runtime.focused() == button;
            return new PaintContext(context.canvas(), button, bounds, context.visibleBounds(),
                button.isEnabled() && (state & GcssData.HOVER) != 0, focused, (state & GcssData.ACTIVE) != 0,
                !button.isEnabled(), context.mouseX(), context.mouseY(), context.textColor(), context.textShadow(),
                context.nanoTime(), context.theme(), context.opacity(), focused && runtime.focusVisible(), part);
        }

        // The retained text measures the slot. With a painter, draw the glyph only via paintDefault().
        @Override void paintSelf(PaintContext context) {
            super.paintSelf(context);
            if (painted && !glyph.visibleBounds.isEmpty()) {
                glyph.paintSelf(new PaintContext(context.canvas(), glyph, glyph.bounds, glyph.visibleBounds,
                    false, false, false, context.disabled(), context.mouseX(), context.mouseY(),
                    context.textColor(), context.textShadow(), context.nanoTime(), context.theme(), context.opacity(), false));
            }
        }

        @Override boolean paintChildren() { return !painted; }
    }
}
