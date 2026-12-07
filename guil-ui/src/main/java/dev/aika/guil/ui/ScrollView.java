package dev.aika.guil.ui;

import dev.aika.guil.Display;
import dev.aika.guil.FlexDirection;
import dev.aika.guil.Layout;
import dev.aika.guil.LayoutStyle;
import dev.aika.guil.Length;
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
    private int contentWidth;
    private int contentHeight;
    private float scrollStep = DEFAULT_SCROLL_STEP;
    private boolean showScrollbar = true;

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
        Objects.requireNonNull(children, "children must not be null");
        Node[] childLayouts = new Node[children.length];
        for (int i = 0; i < children.length; i++) {
            UiNode child = Objects.requireNonNull(children[i], "child must not be null");
            if (child.runtime != null) throw new IllegalArgumentException("UI node is already mounted");
            childLayouts[i] = child.layout;
        }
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
        if (!scrollHorizontal) return 0f;
        int borderX = layout.hasLayout()
            ? Math.round(layout.layout().border().left() + layout.layout().border().right())
            : 0;
        return Math.max(0, contentWidth - Math.max(0, bounds.width() - borderX));
    }

    public float maxScrollY() {
        if (!scrollVertical) return 0f;
        int borderY = layout.hasLayout()
            ? Math.round(layout.layout().border().top() + layout.layout().border().bottom())
            : 0;
        return Math.max(0, contentHeight - Math.max(0, bounds.height() - borderY));
    }

    public ScrollView scrollStep(float pixelsPerWheelUnit) {
        if (!Float.isFinite(pixelsPerWheelUnit) || pixelsPerWheelUnit <= 0f) {
            throw new IllegalArgumentException("scrollStep must be positive and finite");
        }
        this.scrollStep = pixelsPerWheelUnit;
        return this;
    }

    public ScrollView showScrollbar(boolean show) {
        this.showScrollbar = show;
        return this;
    }

    /** Sets the scroll offset, clamped to {@code [0, maxScroll]}. */
    public ScrollView scrollTo(float x, float y) {
        if (runtime != null) runtime.checkUserMutation();
        float nextX = scrollHorizontal ? clamp(x, 0f, maxScrollX()) : 0f;
        float nextY = scrollVertical ? clamp(y, 0f, maxScrollY()) : 0f;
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
    public ScrollView visible(boolean visible) {
        super.visible(visible);
        return this;
    }

    @Override
    public ScrollView visible(State<Boolean> state) {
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
    void syncLayoutStyle() {
        LayoutStyle s = style.layoutStyle();
        // Outer viewport receives box/positioning/sizing/margin/border/overflow
        LayoutStyle.Builder outer = s.toBuilder()
            .display(visible ? s.display() : Display.NONE)
            .padding(0)
            .gap(0)
            .overflow(
                scrollHorizontal ? Overflow.SCROLL : Overflow.HIDDEN,
                scrollVertical ? Overflow.SCROLL : Overflow.HIDDEN
            );
        layout.style(outer.build());

        // Inner content container receives flex flow, padding, and gap without shrinking
        LayoutStyle.Builder inner = LayoutStyle.builder()
            .display(Display.FLEX)
            .flexDirection(s.flexDirection())
            .flexWrap(s.flexWrap())
            .flexShrink(0)
            .alignItems(s.alignItems())
            .justifyContent(s.justifyContent())
            .alignContent(s.alignContent())
            .gap(s.gapX(), s.gapY())
            .padding(s.paddingTop(), s.paddingRight(), s.paddingBottom(), s.paddingLeft());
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
            contentWidth = Math.round(cl.width());
            contentHeight = Math.round(cl.height());
        } else {
            contentWidth = 0;
            contentHeight = 0;
        }
        scrollX = scrollHorizontal ? clamp(scrollX, 0f, maxScrollX()) : 0f;
        scrollY = scrollVertical ? clamp(scrollY, 0f, maxScrollY()) : 0f;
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

    @Override
    void paintOverlay(PaintContext context) {
        if (!showScrollbar || context.visibleBounds().isEmpty()) return;
        UiRect visible = context.visibleBounds();
        UiTheme theme = context.theme();
        PaintCanvas canvas = context.canvas();

        if (scrollVertical && maxScrollY() > 0f && bounds.height() > 0) {
            int trackLeft = Math.max(visible.left(), bounds.right() - SCROLLBAR_THICKNESS);
            int trackRight = Math.min(visible.right(), bounds.right());
            if (trackRight > trackLeft) {
                canvas.fillRect(trackLeft, visible.top(), trackRight, visible.bottom(), theme.scrollbarTrack());
                float ratio = (float) bounds.height() / (float) Math.max(1, contentHeight);
                int thumbH = Math.max(12, Math.round(bounds.height() * ratio));
                int travel = Math.max(0, bounds.height() - thumbH);
                int thumbTop = bounds.top() + Math.round((scrollY / maxScrollY()) * travel);
                int clampedTop = Math.max(visible.top(), thumbTop);
                int clampedBottom = Math.min(visible.bottom(), thumbTop + thumbH);
                if (clampedBottom > clampedTop) {
                    canvas.fillRect(trackLeft, clampedTop, trackRight, clampedBottom, theme.scrollbarThumb());
                }
            }
        }
        if (scrollHorizontal && maxScrollX() > 0f && bounds.width() > 0) {
            int trackTop = Math.max(visible.top(), bounds.bottom() - SCROLLBAR_THICKNESS);
            int trackBottom = Math.min(visible.bottom(), bounds.bottom());
            if (trackBottom > trackTop) {
                canvas.fillRect(visible.left(), trackTop, visible.right(), trackBottom, theme.scrollbarTrack());
                float ratio = (float) bounds.width() / (float) Math.max(1, contentWidth);
                int thumbW = Math.max(12, Math.round(bounds.width() * ratio));
                int travel = Math.max(0, bounds.width() - thumbW);
                int thumbLeft = bounds.left() + Math.round((scrollX / maxScrollX()) * travel);
                int clampedLeft = Math.max(visible.left(), thumbLeft);
                int clampedRight = Math.min(visible.right(), thumbLeft + thumbW);
                if (clampedRight > clampedLeft) {
                    canvas.fillRect(clampedLeft, trackTop, clampedRight, trackBottom, theme.scrollbarThumb());
                }
            }
        }
    }

    private static float clamp(float value, float min, float max) {
        if (!Float.isFinite(value)) return min;
        return Math.max(min, Math.min(max, value));
    }
}
