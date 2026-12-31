package dev.aika.guil.ui;

import java.util.Map;

/** Overlay scrollbars. The owner supplies logical offsets and the range of its own viewport. */
abstract class Scrollbars {
    private final UiNode owner;
    private final Bar verticalBar, horizontalBar;
    private Bar pressed, dragging;
    private double pressX, pressY;
    private boolean pressTrack;
    private float dragOffset;
    private UiRect box = UiRect.EMPTY;
    boolean shown = true;

    Scrollbars(UiNode owner, boolean horizontal, boolean vertical) {
        this.owner = owner;
        verticalBar = vertical ? new Bar(true) : null;
        horizontalBar = horizontal ? new Bar(false) : null;
    }

    abstract float maxScroll(boolean vertical);
    abstract float offset(boolean vertical);
    abstract void scrollTo(boolean vertical, float offset);

    int viewportSpan(boolean vertical) { return vertical ? box.height() : box.width(); }
    int horizontalThickness() { return trackThickness(false, box.height()); }

    private Bar bar(boolean vertical) { return vertical ? verticalBar : horizontalBar; }
    StylePart thumb(boolean vertical) { return bar(vertical).thumb; }
    StylePart track(boolean vertical) { return bar(vertical).track; }

    void preparePartHosts() {
        if (verticalBar != null) verticalBar.prepare();
        if (horizontalBar != null) horizontalBar.prepare();
    }

    boolean activates(StylePart part) { return dragging != null && dragging.thumb == part; }

    void updateBounds() {
        box = owner.bounds;
        if (!owner.hasLayout()) return;
        var border = owner.layout.layout().border();
        int left = Math.round(border.left()), top = Math.round(border.top());
        int right = Math.round(border.right()), bottom = Math.round(border.bottom());
        if ((left | top | right | bottom) != 0) {
            box = new UiRect(box.left() + left, box.top() + top, box.right() - right, box.bottom() - bottom);
        }
    }

    int trackThickness(boolean vertical, int available) {
        UiTheme theme = owner.runtime != null ? owner.runtime.themeFor(owner) : UiTheme.DEFAULT;
        StylePart track = track(vertical);
        int natural = theme.metrics().scrollbarThickness();
        if (track.host != owner) natural = ControlPart.size(track.host.style, vertical, available, natural);
        return ControlPart.size(track.style(), vertical, available, natural);
    }

    /** Use existing padding first. A bar on one axis can cause overflow on the other. */
    UiRect insetViewport(UiRect content, long width, long height) {
        if (!shown || content.isEmpty() || width <= content.width() && height <= content.height()) return content;
        boolean rtl = owner.isRtl();
        int side = rtl ? content.left() - box.left() : box.right() - content.right();
        int bottom = box.bottom() - content.bottom();
        int dx = Math.min(content.width() - 1, Math.max(0, verticalBar.thickness() - side));
        int dy = Math.min(content.height() - 1, Math.max(0, horizontalBar.thickness() - bottom));
        boolean horizontal = width > content.width(), vertical = height > content.height();
        if (vertical && width > content.width() - dx) horizontal = true;
        if (horizontal && height > content.height() - dy) vertical = true;
        if (!vertical) dx = 0;
        if (!horizontal) dy = 0;
        if (dx == 0 && dy == 0) return content;
        return new UiRect(content.left() + (rtl ? dx : 0), content.top(),
            content.right() - (rtl ? 0 : dx), content.bottom() - dy);
    }

    // Horizontal paints last, but only an interactive part can claim the corner.
    private Bar pick(double x, double y) {
        if (!shown || !box.contains(x, y)) return null;
        if (horizontalBar != null && horizontalBar.hit(x, y)) return horizontalBar;
        if (verticalBar != null && verticalBar.hit(x, y)) return verticalBar;
        return null;
    }

    boolean contains(double x, double y) { return pick(x, y) != null; }

    boolean press(double x, double y) {
        pressed = pick(x, y);
        if (pressed == null) return false;
        pressX = x;
        pressY = y;
        pressTrack = !pressed.hitsThumb(x, y);
        if (!pressTrack) dragOffset = (float) ((pressed.vertical ? y : x) - pressed.thumbStart);
        return true;
    }

    // The previous gesture can still be cancelled between press and capture.
    void capture() {
        dragging = pressed;
        pressed = null;
        if (dragging != null && pressTrack && shown && dragging.layout()) {
            dragOffset = dragging.thumbLength / 2f;
            dragging.scrollFromPointer(pressX, pressY);
        }
    }

    boolean drag(double x, double y) {
        if (dragging == null) return false;
        // A hidden or no-longer-overflowing bar still owns the gesture until release.
        if (shown && dragging.layout()) dragging.scrollFromPointer(x, y);
        return true;
    }

    boolean release() {
        if (dragging == null) return false;
        dragging = null;
        return true;
    }

    void reset() { pressed = dragging = null; }

    void paint(PaintContext context) {
        if (!shown || context.visibleBounds().isEmpty()) return;
        if (verticalBar != null) verticalBar.paint(context);
        if (horizontalBar != null) horizontalBar.paint(context);
    }

    private final class Bar {
        final boolean vertical;
        final StylePart track = owner.createPart("track");
        final StylePart thumb = owner.createPart("thumb");
        // Axis-relative geometry shared by painting and hit testing without allocating rects per pointer event.
        int start, length, edge, breadth;
        int thumbStart, thumbLength, thumbEdge, thumbBreadth;
        float max;

        Bar(boolean vertical) {
            this.vertical = vertical;
            track.virtualType = thumb.virtualType = "scrollbar";
            track.hitTest((x, y) -> pick(x, y) == this);
            thumb.hitTest((x, y) -> pick(x, y) == this && contains(x, y, true));
        }

        void prepare() {
            UiNode previous = track.host;
            track.host = thumb.host = GcssStyleResolver.virtual(owner, owner, "scrollbar",
                Map.of("orientation", vertical ? "vertical" : "horizontal"));
            if (!previous.style.layoutStyle().equals(track.host.style.layoutStyle())) owner.markDirty();
        }

        int thickness() {
            int span = vertical ? box.height() : box.width();
            length = ControlPart.size(track.style(), !vertical, span, span);
            if (length == 0) return 0;
            return vertical ? trackThickness(true, box.width()) : horizontalThickness();
        }

        boolean layout() {
            max = maxScroll(vertical);
            if (max <= 0 || box.isEmpty()) return false;
            breadth = thickness();
            if (breadth == 0) return false;
            int viewport = viewportSpan(vertical);
            int natural = Math.max(12, Math.round(length * (float) viewport / (viewport + max)));
            thumbLength = ControlPart.size(thumb.style(), !vertical, length, natural);
            thumbBreadth = ControlPart.size(thumb.style(), vertical, breadth, breadth);
            start = vertical ? box.top() + (box.height() - length) / 2 : box.left() + (box.width() - length) / 2;
            edge = vertical ? (owner.isRtl() ? box.left() : box.right() - breadth) : box.bottom() - breadth;
            float position = offset(vertical);
            if (!vertical && owner.isRtl()) position = max - position;
            thumbStart = start + Math.round(position / max * (length - thumbLength));
            thumbEdge = edge + (breadth - thumbBreadth) / 2;
            return true;
        }

        boolean hit(double x, double y) {
            return layout() && contains(x, y, false) && (track.acceptsPointer() || hitsThumb(x, y));
        }

        boolean hitsThumb(double x, double y) {
            return contains(x, y, true) && thumb.acceptsPointer();
        }

        boolean contains(double x, double y, boolean onThumb) {
            double along = vertical ? y : x, across = vertical ? x : y;
            return onThumb ? along >= thumbStart && along < thumbStart + thumbLength
                    && across >= thumbEdge && across < thumbEdge + thumbBreadth
                : along >= start && along < start + length && across >= edge && across < edge + breadth;
        }

        void scrollFromPointer(double x, double y) {
            int travel = length - thumbLength;
            if (travel == 0) return;
            float distance = Math.max(0f, Math.min(travel, (float) ((vertical ? y : x) - start - dragOffset)));
            float scroll = max * distance / travel;
            scrollTo(vertical, !vertical && owner.isRtl() ? max - scroll : scroll);
        }

        UiRect rect(int start, int length, int edge, int breadth) {
            return vertical ? new UiRect(edge, start, edge + breadth, start + length)
                : new UiRect(start, edge, start + length, edge + breadth);
        }

        void paint(PaintContext context) {
            UiTheme theme = context.theme();
            ScrollbarPainter painter = theme.scrollbarPainter();
            if (painter == null && track.style() == UiStyle.DEFAULT && thumb.style() == UiStyle.DEFAULT
                    && ((theme.scrollbarTrack() | theme.scrollbarThumb()) >>> 24) == 0
                    && !owner.hasPartPainter(theme, "track") && !owner.hasPartPainter(theme, "thumb")
                    && theme.partPainter("scrollbar", "track") == null && theme.partPainter("scrollbar", "thumb") == null) return;
            if (!layout()) return;
            UiRect rail = rect(start, length, edge, breadth);
            UiRect handle = rect(thumbStart, thumbLength, thumbEdge, thumbBreadth);
            if (painter == null) {
                paintParts(context, rail, handle);
                return;
            }
            UiRect clip = rail.intersect(context.visibleBounds());
            if (clip.isEmpty()) return;
            PaintCanvas canvas = context.canvas();
            canvas.pushClip(clip.left(), clip.top(), clip.right(), clip.bottom());
            try {
                context.paintWith(null, ctx -> painter.paint(ctx, vertical, rail, handle),
                    ctx -> paintParts(ctx, rail, handle));
            } finally {
                canvas.popClip();
            }
        }

        private void paintParts(PaintContext context, UiRect rail, UiRect handle) {
            ControlPart.paint(context, owner, track.key, track.style(), rail, context.theme().scrollbarTrack());
            ControlPart.paint(context, owner, thumb.key, thumb.style(), handle, context.theme().scrollbarThumb());
        }
    }
}
