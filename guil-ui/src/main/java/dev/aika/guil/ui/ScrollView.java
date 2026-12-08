package dev.aika.guil.ui;

import dev.aika.guil.Display;
import dev.aika.guil.FlexDirection;
import dev.aika.guil.Layout;
import dev.aika.guil.LayoutStyle;
import dev.aika.guil.Node;
import dev.aika.guil.Overflow;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/** Clipped scrollable viewport supporting vertical and/or horizontal scrolling without relayout on scroll. */
public class ScrollView extends UiNode {
    private static final float DEFAULT_SCROLL_STEP = 20.0f;
    private static final int SCROLLBAR_THICKNESS = 4;

    private final Node contentLayout;
    private final boolean scrollHorizontal;
    private final boolean scrollVertical;
    private float scrollX;
    private float scrollY;
    private boolean geometryReady;
    private int contentWidth;
    private int contentHeight;
    private float scrollStep = DEFAULT_SCROLL_STEP;
    private boolean showScrollbar = true;
    private int draggingScrollbar;
    private float scrollbarDragOffset;

    ScrollView(boolean scrollHorizontal, boolean scrollVertical, UiNode... children) {
        this(scrollHorizontal, scrollVertical, createContentNode(scrollHorizontal, scrollVertical, children), children);
    }

    private ScrollView(boolean scrollHorizontal, boolean scrollVertical, Node contentLayout, UiNode[] children) {
        super(createViewportNode(scrollHorizontal, scrollVertical, contentLayout), Arrays.asList(children), true);
        this.contentLayout = contentLayout;
        this.scrollHorizontal = scrollHorizontal;
        this.scrollVertical = scrollVertical;
        UiStyle.Builder init = UiStyle.builder()
            .flexDirection(scrollHorizontal && !scrollVertical ? FlexDirection.ROW : FlexDirection.COLUMN)
            .clip();
        applyStyle(init.build());
    }

    private static Node createContentNode(boolean horizontal, boolean vertical, UiNode[] children) {
        Node[] childLayouts = validateDetachedChildren(children);
        return (horizontal && !vertical ? Node.row(childLayouts) : Node.column(childLayouts)).flexShrink(0);
    }

    private static Node createViewportNode(boolean horizontal, boolean vertical, Node contentLayout) {
        return Node.column(contentLayout)
            .overflow(
                horizontal ? Overflow.SCROLL : Overflow.HIDDEN,
                vertical ? Overflow.SCROLL : Overflow.HIDDEN
            );
    }

    public float scrollX() { return scrollX; }
    public float scrollY() { return scrollY; }
    public int contentWidth() { return contentWidth; }
    public int contentHeight() { return contentHeight; }

    public float maxScrollX() {
        return scrollHorizontal ? Math.max(0, contentWidth - innerViewport().width()) : 0f;
    }

    public float maxScrollY() {
        return scrollVertical ? Math.max(0, contentHeight - innerViewport().height()) : 0f;
    }

    public ScrollView scrollStep(float pixelsPerWheelUnit) {
        if (!Float.isFinite(pixelsPerWheelUnit) || pixelsPerWheelUnit <= 0f) {
            throw new IllegalArgumentException("scrollStep must be positive and finite");
        }
        this.scrollStep = pixelsPerWheelUnit;
        return this;
    }

    public ScrollView showScrollbar(boolean show) {
        if (runtime != null) runtime.checkUserMutation();
        if (showScrollbar == show) return this;
        this.showScrollbar = show;
        if (runtime != null) runtime.nodeAvailabilityChanged(this);
        return this;
    }

    /** Sets the scroll offset, clamped to {@code [0, maxScroll]}. */
    public ScrollView scrollTo(float x, float y) {
        if (runtime != null) runtime.checkUserMutation();
        // Before the first geometry pass the content extent is unknown. Keep the requested
        // non-negative offset and let beforeChildBounds clamp it once the viewport is measured.
        float nextX = scrollHorizontal
            ? clamp(x, 0f, geometryReady ? maxScrollX() : Float.MAX_VALUE) : 0f;
        float nextY = scrollVertical
            ? clamp(y, 0f, geometryReady ? maxScrollY() : Float.MAX_VALUE) : 0f;
        if (Float.floatToIntBits(nextX) == Float.floatToIntBits(scrollX)
            && Float.floatToIntBits(nextY) == Float.floatToIntBits(scrollY)) {
            return this;
        }
        scrollX = nextX;
        scrollY = nextY;
        if (runtime != null) runtime.markBoundsDirty();
        return this;
    }

    /** Adjusts the scroll offset by {@code (dx, dy)} pixels, clamped to {@code [0, maxScroll]}. */
    public ScrollView scrollBy(float dx, float dy) {
        return scrollTo(scrollX + dx, scrollY + dy);
    }

    @Override
    public ScrollView style(Consumer<UiStyle.Builder> editor) {
        super.style(editor);
        return this;
    }

    @Override
    public ScrollView style(UiStyle style) {
        super.style(style);
        return this;
    }

    @Override
    public ScrollView visible(boolean visible) {
        super.visible(visible);
        return this;
    }

    @Override
    public ScrollView visible(ReadOnlyState<Boolean> state) {
        super.visible(state);
        return this;
    }

    @Override
    Node childContainerLayout() {
        return contentLayout;
    }

    @Override
    boolean clipsChildren() {
        return true;
    }

    @Override
    boolean isScrollable() {
        return scrollHorizontal || scrollVertical;
    }

    @Override
    void onUnmount() {
        geometryReady = false;
        draggingScrollbar = 0;
    }

    @Override
    void syncLayoutStyle() {
        LayoutStyle s = style.layoutStyle();
        // Outer viewport receives box/positioning/sizing/margin/border/overflow
        LayoutStyle.Builder outer = s.toBuilder()
            .display(visible && s.display() != Display.NONE ? Display.FLEX : Display.NONE)
            .flexDirection(FlexDirection.COLUMN)
            .padding(0)
            .gap(0)
            .overflow(
                scrollHorizontal ? Overflow.SCROLL : Overflow.HIDDEN,
                scrollVertical ? Overflow.SCROLL : Overflow.HIDDEN
            );
        layout.style(outer.build());

        // Inner content container receives flow, padding, and gap without shrinking.
        // Grid configuration belongs to this inner container rather than the viewport.
        boolean grid = s.display() == Display.GRID;
        LayoutStyle.Builder inner = LayoutStyle.builder()
            .display(grid ? Display.GRID : Display.FLEX)
            .flexDirection(s.flexDirection())
            .flexWrap(s.flexWrap())
            .flexShrink(0)
            .alignItems(s.alignItems())
            .justifyItems(s.justifyItems())
            .justifyContent(s.justifyContent())
            .alignContent(s.alignContent())
            .gap(s.gapX(), s.gapY())
            .padding(s.paddingTop(), s.paddingRight(), s.paddingBottom(), s.paddingLeft());
        if (grid) {
            inner.columnTemplate(s.columnTemplate())
                .rowTemplate(s.rowTemplate())
                .autoColumns(s.autoColumns().toArray(dev.aika.guil.Track[]::new))
                .autoRows(s.autoRows().toArray(dev.aika.guil.Track[]::new))
                .gridAutoFlow(s.gridAutoFlow())
                .gridAreas(s.gridAreas().toArray(dev.aika.guil.GridArea[]::new));
        }
        if (scrollVertical && !scrollHorizontal) {
            inner.widthPercent(100);
        } else if (scrollHorizontal && !scrollVertical) {
            inner.heightPercent(100);
        }
        contentLayout.style(inner.build());
    }

    @Override
    void beforeChildBounds() {
        if (contentLayout.hasLayout()) {
            Layout cl = contentLayout.layout();
            contentWidth = Math.round(Math.max(cl.width(), cl.contentWidth()));
            contentHeight = measuredContentHeight(cl);
        } else {
            contentWidth = 0;
            contentHeight = 0;
        }
        geometryReady = true;
        scrollX = scrollHorizontal ? clamp(scrollX, 0f, maxScrollX()) : 0f;
        scrollY = scrollVertical ? clamp(scrollY, 0f, maxScrollY()) : 0f;
    }

    int measuredContentHeight(Layout content) {
        return Math.round(Math.max(content.height(), content.contentHeight()));
    }

    @Override
    int childOriginOffsetX() {
        int innerX = contentLayout.hasLayout() ? Math.round(contentLayout.layout().x()) : 0;
        return innerX - Math.round(scrollX);
    }

    @Override
    int childOriginOffsetY() {
        int innerY = contentLayout.hasLayout() ? Math.round(contentLayout.layout().y()) : 0;
        return innerY - Math.round(scrollY);
    }

    @Override
    boolean onMouseScroll(double x, double y, double deltaX, double deltaY) {
        if (!isEnabled()) return false;
        float prevX = scrollX;
        float prevY = scrollY;
        float dx = scrollHorizontal ? (float) (-deltaX * scrollStep) : 0f;
        float dy = scrollVertical ? (float) (-deltaY * scrollStep) : 0f;
        // Support vertical wheel scrolling a horizontal-only scroll view when deltaX == 0
        if (scrollHorizontal && !scrollVertical && dx == 0f && deltaY != 0.0) {
            dx = (float) (-deltaY * scrollStep);
        }
        scrollBy(dx, dy);
        return Float.floatToIntBits(scrollX) != Float.floatToIntBits(prevX)
            || Float.floatToIntBits(scrollY) != Float.floatToIntBits(prevY);
    }

    /** Scrollbar tracks alone intercept presses; the rest of the viewport stays transparent to children. */
    @Override
    boolean interceptsPointer(double x, double y) {
        if (!showScrollbar) return false;
        Scrollbar vertical = scrollbar(true);
        Scrollbar horizontal = scrollbar(false);
        return (vertical != null && vertical.track().contains(x, y))
            || (horizontal != null && horizontal.track().contains(x, y));
    }

    @Override
    boolean onMouseDown(double x, double y, int button) {
        if (button != 0 || !showScrollbar) return false;
        Scrollbar vertical = scrollbar(true);
        Scrollbar horizontal = scrollbar(false);
        boolean onVertical = vertical != null && vertical.track().contains(x, y);
        boolean onHorizontal = horizontal != null && horizontal.track().contains(x, y);
        if (!onVertical && !onHorizontal) return false;

        Scrollbar selected;
        if (onVertical && onHorizontal) {
            selected = horizontal.thumb().contains(x, y) && !vertical.thumb().contains(x, y) ? horizontal : vertical;
        } else {
            selected = onVertical ? vertical : horizontal;
        }
        draggingScrollbar = selected.vertical() ? 1 : 2;
        if (selected.thumb().contains(x, y)) {
            scrollbarDragOffset = (float) (selected.vertical() ? y - selected.thumb().top() : x - selected.thumb().left());
        } else {
            scrollbarDragOffset = selected.thumbLength() / 2f;
            scrollFromPointer(selected, x, y);
        }
        return true;
    }

    @Override
    boolean onMouseUp(double x, double y, int button, boolean inside) {
        if (button != 0 || draggingScrollbar == 0) return false;
        draggingScrollbar = 0;
        return true;
    }

    @Override
    boolean onMouseDrag(double x, double y, int button, double deltaX, double deltaY) {
        if (button != 0 || draggingScrollbar == 0 || !showScrollbar) return false;
        Scrollbar scrollbar = scrollbar(draggingScrollbar == 1);
        if (scrollbar != null) scrollFromPointer(scrollbar, x, y);
        return true;
    }

    private void scrollFromPointer(Scrollbar scrollbar, double x, double y) {
        int travel = Math.max(0, scrollbar.trackLength() - scrollbar.thumbLength());
        if (travel == 0) return;
        double pointer = scrollbar.vertical() ? y : x;
        float thumbStart = (float) (pointer - scrollbar.trackStart() - scrollbarDragOffset);
        float offset = Math.max(0f, Math.min(travel, thumbStart));
        float scroll = scrollbar.maxScroll() * offset / travel;
        if (scrollbar.vertical()) scrollTo(scrollX, scroll);
        else scrollTo(scroll, scrollY);
    }

    @Override
    void paintOverlay(PaintContext context) {
        if (!showScrollbar || context.visibleBounds().isEmpty()) return;
        UiRect visible = context.visibleBounds();
        UiTheme theme = context.theme();
        PaintCanvas canvas = context.canvas();
        paintScrollbar(canvas, visible, theme, scrollbar(true));
        paintScrollbar(canvas, visible, theme, scrollbar(false));
    }

    private static void paintScrollbar(PaintCanvas canvas, UiRect visible, UiTheme theme, Scrollbar scrollbar) {
        if (scrollbar == null) return;
        UiRect track = scrollbar.track();
        UiRect thumb = scrollbar.thumb();
        fillClipped(canvas, visible, track.left(), track.top(), track.right(), track.bottom(), theme.scrollbarTrack());
        fillClipped(canvas, visible, thumb.left(), thumb.top(), thumb.right(), thumb.bottom(), theme.scrollbarThumb());
    }

    private Scrollbar scrollbar(boolean vertical) {
        float maxScroll = vertical ? maxScrollY() : maxScrollX();
        if (!showScrollbar || !(vertical ? scrollVertical : scrollHorizontal) || maxScroll <= 0f) return null;
        UiRect inner = innerViewport();
        int length = vertical ? inner.height() : inner.width();
        if (length <= 0) return null;
        int content = vertical ? contentHeight : contentWidth;
        int thumb = Math.min(length, Math.max(Math.min(12, length), Math.round(length * (float) length / Math.max(1, content))));
        int travel = length - thumb;
        int trackStart = vertical ? inner.top() : inner.left();
        int start = trackStart + Math.round((vertical ? scrollY : scrollX) / maxScroll * travel);
        int thickness = Math.min(SCROLLBAR_THICKNESS, vertical ? inner.width() : inner.height());
        UiRect track = vertical
            ? new UiRect(inner.right() - thickness, inner.top(), inner.right(), inner.bottom())
            : new UiRect(inner.left(), inner.bottom() - thickness, inner.right(), inner.bottom());
        UiRect thumbRect = vertical
            ? new UiRect(track.left(), start, track.right(), start + thumb)
            : new UiRect(start, track.top(), start + thumb, track.bottom());
        return new Scrollbar(vertical, track, thumbRect, trackStart, length, thumb, maxScroll);
    }

    private UiRect innerViewport() {
        int topBorder = 0;
        int rightBorder = 0;
        int bottomBorder = 0;
        int leftBorder = 0;
        if (layout.hasLayout()) {
            Layout box = layout.layout();
            topBorder = Math.round(box.border().top());
            rightBorder = Math.round(box.border().right());
            bottomBorder = Math.round(box.border().bottom());
            leftBorder = Math.round(box.border().left());
        }
        return new UiRect(bounds.left() + leftBorder, bounds.top() + topBorder,
            Math.max(bounds.left() + leftBorder, bounds.right() - rightBorder),
            Math.max(bounds.top() + topBorder, bounds.bottom() - bottomBorder));
    }

    private static float clamp(float value, float min, float max) {
        if (!Float.isFinite(value)) return min;
        return Math.max(min, Math.min(max, value));
    }

    private record Scrollbar(boolean vertical, UiRect track, UiRect thumb, int trackStart,
                             int trackLength, int thumbLength, float maxScroll) { }
}
