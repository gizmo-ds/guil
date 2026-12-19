package dev.aika.guil.ui;

import dev.aika.guil.Display;
import dev.aika.guil.Length;

/** Geometry and paint shared by virtual, non-layout control parts. */
final class ControlPart {
    private ControlPart() { }

    static int size(UiStyle part, boolean horizontal, int available, int natural) {
        if (available <= 0) return 0;
        if (part == UiStyle.DEFAULT) return Math.max(0, Math.min(available, natural));
        var layout = part.layoutStyle();
        if (layout.display() == Display.NONE) return 0;
        int size = pixels(horizontal ? layout.width() : layout.height(), available, natural);
        int min = pixels(horizontal ? layout.minWidth() : layout.minHeight(), available, 0);
        int max = pixels(horizontal ? layout.maxWidth() : layout.maxHeight(), available, available);
        return Math.min(available, Math.max(min, Math.min(max, size)));
    }

    private static int pixels(Length length, int basis, int natural) {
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

    static void fill(PaintContext context, UiNode owner, String key, UiStyle part, UiRect track,
                     int length, boolean rtl, int color) {
        if (length <= 0 || part == UiStyle.DEFAULT && (color >>> 24) == 0) return;
        int width = size(part, true, length, length);
        int height = size(part, false, track.height(), track.height());
        int left = rtl ? track.right() - width : track.left();
        int top = track.top() + (track.height() - height) / 2;
        paint(context, owner, key, part, new UiRect(left, top, left + width, top + height), color);
    }

    static void paint(PaintContext context, UiNode owner, String key, UiStyle part, UiRect bounds, int fallback) {
        if (bounds.isEmpty() || (part == UiStyle.DEFAULT && (fallback >>> 24) == 0)
                || part.layoutStyle().display() == Display.NONE || "hidden".equals(part.property("visibility", String.class))) return;
        UiRect clip = context.visibleBounds();
        Integer background = part.backgroundColor();
        if (background == null && (fallback >>> 24) != 0) background = fallback;
        Visual effect = CssEffects.part(owner, key, context.nanoTime(), bounds);
        CssBox.paintPart(context, part, bounds, clip.contains(bounds) ? bounds : clip.intersect(bounds), background, effect);
    }
}
