package dev.aika.guil.ui;

import dev.aika.guil.Display;
import dev.aika.guil.Length;

/** Geometry and paint shared by virtual, non-layout control parts. */
final class ControlPart {
    private ControlPart() { }

    static int thumbColor(PaintContext context) { return thumbColor(context, context.pressed()); }

    static int thumbColor(PaintContext context, boolean pressed) {
        UiTheme theme = context.theme();
        return context.disabled() ? theme.buttonDisabledBackground()
            : pressed ? theme.buttonPressedBackground() : theme.buttonHoverBackground();
    }

    static int indicatorBorder(PaintContext context) {
        UiTheme theme = context.theme();
        return context.focused() && !context.disabled() ? theme.controlFocusedBorder() : theme.controlBorder();
    }

    static int markColor(PaintContext context, UiStyle mark) {
        return mark.textColor() != null ? mark.textColor() : context.theme().accentColor();
    }

    static int size(UiStyle part, boolean horizontal, int available, int natural) {
        if (available <= 0) return 0;
        return Math.min(available, resolveSize(part, horizontal, available, natural));
    }

    // Percentages have no basis during intrinsic measurement.
    static int resolveSize(UiStyle part, boolean horizontal, float basis, int natural) {
        if (part == UiStyle.DEFAULT) return Math.max(0, natural);
        var layout = part.layoutStyle();
        if (layout.display() == Display.NONE) return 0;
        int size = pixels(horizontal ? layout.width() : layout.height(), basis, natural);
        int min = pixels(horizontal ? layout.minWidth() : layout.minHeight(), basis, 0);
        int max = pixels(horizontal ? layout.maxWidth() : layout.maxHeight(), basis, Integer.MAX_VALUE);
        return Math.max(min, Math.min(max, size));
    }

    private static int pixels(Length length, float basis, int natural) {
        float value = length.resolve(basis);
        return Float.isFinite(value) ? Math.max(0, Math.round(value)) : natural;
    }

    static UiRect center(UiStyle part, UiRect area, int naturalWidth, int naturalHeight) {
        int width = size(part, true, area.width(), naturalWidth);
        int height = size(part, false, area.height(), naturalHeight);
        if (width == area.width() && height == area.height()) return area;
        int left = area.left() + (area.width() - width) / 2;
        int top = area.top() + (area.height() - height) / 2;
        return new UiRect(left, top, left + width, top + height);
    }

    static UiRect fillBounds(UiStyle part, UiRect track, int length, boolean rtl) {
        if (length <= 0 || track.isEmpty()) return UiRect.EMPTY;
        int width = size(part, true, length, length);
        int height = size(part, false, track.height(), track.height());
        int left = rtl ? track.right() - width : track.left();
        int top = track.top() + (track.height() - height) / 2;
        return new UiRect(left, top, left + width, top + height);
    }

    static void paint(PaintContext context, UiNode owner, String key, UiStyle part, UiRect bounds, int fallback) {
        paint(context, owner, key, part, bounds, fallback, 0);
    }

    static void paint(PaintContext context, UiNode owner, String key, UiStyle style, UiRect bounds,
                      int fallback, int outline) {
        paint(context, owner, key, style, bounds, fallback, outline, null, null);
    }

    // Some parts include a glyph or have a specialized theme painter with extra arguments.
    static void paint(PaintContext context, UiNode owner, String key, UiStyle style, UiRect bounds,
                      int fallback, int outline, CustomPainter specialized, CustomPainter glyph) {
        if (bounds.isEmpty() || style.layoutStyle().display() == Display.NONE
                || "hidden".equals(style.property("visibility", String.class))) return;
        StylePart handle = owner.gcss.handles.get(key);
        String name = handle != null ? handle.name : key;
        CustomPainter local = owner.localPartPainter(name);
        CustomPainter themed = context.theme().partPainter(owner.styleType(), name);
        if (themed == null && handle != null && handle.virtualType != null) {
            themed = context.theme().partPainter(handle.virtualType, name);
        }
        if (themed == null) themed = specialized;
        boolean custom = local != null || themed != null || glyph != null;
        if (!custom && style == UiStyle.DEFAULT && ((fallback | outline) >>> 24) == 0) return;
        Visual effect = GcssEffects.part(owner, key, context.nanoTime(), bounds);
        if (effect.alpha() == 0) return;
        Integer background = effect.backgroundColor() != null ? effect.backgroundColor() : style.backgroundColor();
        if (background == null && (fallback >>> 24) != 0) background = fallback;
        UiRect clip = context.visibleBounds();
        if (!custom && effect.x() == 0 && effect.y() == 0 && effect.zoom() == 1 && effect.alpha() == 1) {
            UiRect visible = clip.contains(bounds) ? bounds : clip.intersect(bounds);
            BoxPainter.paint(context, style, bounds, visible, background, clip);
            if ((outline >>> 24) != 0) UiNode.drawOutline(context.canvas(), bounds, visible, outline);
            return;
        }
        if (handle == null) handle = owner.partHandle(key);
        paintSlot(context, handle, style, bounds, background, outline, effect, local, themed, glyph);
    }

    private static void paintSlot(PaintContext parent, StylePart handle, UiStyle style, UiRect bounds,
                                  Integer background, int outline, Visual effect,
                                  CustomPainter local, CustomPainter themed, CustomPainter glyph) {
        PaintCanvas canvas = parent.canvas();
        PaintCanvas backend = TransformedPaintCanvas.backend(canvas);
        UiRect clip = parent.visibleBounds();
        boolean layer = effect.alpha() != 1 && backend.supportsOpacityLayers();
        VisualGeometry geometry = backend.supportsTransforms() ? VisualGeometry.part(bounds, effect) : VisualGeometry.IDENTITY;
        boolean transform = geometry != VisualGeometry.IDENTITY || !layer && effect.alpha() != 1 && backend.supportsTransforms();
        UiRect partClip = geometry.localClip(clip);
        UiRect visible = bounds.intersect(partClip);
        if (visible.isEmpty()) return;
        PaintCanvas target = canvas;
        if (geometry != VisualGeometry.IDENTITY) target = new TransformedPaintCanvas(canvas, geometry);
        if (!layer && !transform && effect.alpha() != 1) {
            target = new TransformedPaintCanvas(canvas, VisualGeometry.IDENTITY, effect.alpha());
        }
        // Repeated slots such as tab arrows have per-instance interaction state supplied by the control.
        boolean ownState = parent.part() == handle;
        PaintContext slot = new PaintContext(target, parent.node(), bounds, visible,
            ownState ? parent.hovered() : handle.hovered(), parent.focused() || handle.focused(),
            ownState ? parent.pressed() : handle.active(), parent.disabled(),
            geometry.localX(parent.mouseX()), geometry.localY(parent.mouseY()),
            style.textColor() != null ? style.textColor() : parent.textColor(),
            style.textShadow() != null ? style.textShadow() : parent.textShadow(), parent.nanoTime(),
            parent.theme(), parent.opacity() * effect.alpha(), parent.focusVisible() || handle.focusVisible(), handle);
        // Keep the owner's hard clip, not the part rectangle: glows may extend past the part.
        canvas.pushClip(clip.left(), clip.top(), clip.right(), clip.bottom());
        try {
            if (transform) backend.pushTransform(geometry.x, geometry.y, geometry.scale, layer ? 1 : effect.alpha());
            try {
                if (layer) backend.pushOpacityLayer(effect.alpha());
                try {
                    slot.paintWith(local, themed, ctx -> {
                        BoxPainter.paint(ctx, style, bounds, visible, background, partClip);
                        if ((outline >>> 24) != 0) UiNode.drawOutline(ctx.canvas(), bounds, visible, outline);
                        if (glyph != null) glyph.paint(ctx);
                    });
                } finally {
                    if (layer) backend.popOpacityLayer();
                }
            } finally {
                if (transform) backend.popTransform();
            }
        } finally {
            canvas.popClip();
        }
    }
}
