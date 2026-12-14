package dev.aika.guil.ui;

import dev.aika.guil.Align;
import dev.aika.guil.Display;
import dev.aika.guil.FlexDirection;
import dev.aika.guil.FlexWrap;
import dev.aika.guil.Justify;
import dev.aika.guil.Layout;
import dev.aika.guil.LayoutStyle;
import dev.aika.guil.Length;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;

/** Fixed-height vertical list that mounts only rows intersecting its viewport (plus one row of overscan). */
final class VirtualList<T, K> extends ScrollView {
    private final int rowHeight;
    private final Function<T, K> key;
    private final Function<T, UiNode> builder;
    private final BiConsumer<T, UiNode> updater;
    private final UiNode topSpacer = spacer();
    private final UiNode bottomSpacer = spacer();
    private Map<K, Object[]> retained = new HashMap<>();
    private List<T> itemValues = List.of();
    private List<K> itemKeys = List.of();
    private int first = -1;
    private int end = -1;
    private float mountedPitch = Float.NaN;

    VirtualList(ReadOnlyState<List<T>> items, int rowHeight, Function<T, K> key,
                Function<T, UiNode> builder, BiConsumer<T, UiNode> updater) {
        super(false, true);
        if (rowHeight <= 0) throw new IllegalArgumentException("rowHeight must be positive");
        this.rowHeight = rowHeight;
        this.key = Objects.requireNonNull(key, "key must not be null");
        this.builder = Objects.requireNonNull(builder, "builder must not be null");
        this.updater = Objects.requireNonNull(updater, "updater must not be null");
        replaceChildren(topSpacer, bottomSpacer);
        bind(Objects.requireNonNull(items, "items must not be null"), this::itemsChanged);
    }

    private static UiNode spacer() {
        return UiNode.container(false).style(spacerStyle(0f));
    }

    private static UiStyle spacerStyle(float height) {
        return UiStyle.builder().height(height).fillWidth().build();
    }

    private void itemsChanged(List<T> nextItems) {
        int size = nextItems == null ? 0 : nextItems.size();
        List<T> nextValues = new ArrayList<>(size);
        List<K> nextKeys = new ArrayList<>(size);
        Set<K> seen = new HashSet<>(size * 2);
        if (nextItems != null) {
            for (T item : nextItems) {
                K itemKey = Objects.requireNonNull(key.apply(item), "list item key must not be null");
                if (!seen.add(itemKey)) throw new IllegalArgumentException("Duplicate list item key: " + itemKey);
                nextValues.add(item);
                nextKeys.add(itemKey);
            }
        }
        itemExtent(size, rowPitch());
        Map<K, Object[]> kept = new HashMap<>();
        if (!retained.isEmpty()) {
            for (int i = 0; i < size; i++) {
                K itemKey = nextKeys.get(i);
                Object[] row = retained.get(itemKey);
                if (row != null) kept.put(itemKey, row);
            }
        }
        retained = kept;
        itemValues = nextValues;
        itemKeys = nextKeys;
        first = end = -1;
        markDirty();
        if (!kept.isEmpty()) {
            Throwable failure = null;
            for (int i = 0; i < size; i++) {
                Object[] row = kept.get(nextKeys.get(i));
                if (row == null) continue;
                T item = nextValues.get(i);
                if (!Objects.equals(row[0], item)) {
                    try {
                        updater.accept(item, ((UiNode) row[1]).children.get(0));
                        row[0] = item;
                    } catch (RuntimeException | Error ex) {
                        if (failure == null) failure = ex;
                        else if (failure != ex) failure.addSuppressed(ex);
                    }
                }
            }
            UiRuntime.rethrow(failure);
        }
    }

    @Override
    void syncLayoutStyle() {
        super.syncLayoutStyle();
        LayoutStyle inner = childContainerLayout().style();
        childContainerLayout().style(inner.toBuilder()
            .display(Display.FLEX)
            .flexDirection(FlexDirection.COLUMN)
            .flexWrap(FlexWrap.NO_WRAP)
            .gap(0)
            .alignItems(Align.START)
            .alignContent(Justify.START)
            .justifyContent(Justify.START)
            .build());
    }

    @Override
    void onAfterLayout() {
        if (runtime != null) runtime.afterGeometry(this);
    }

    @Override
    void onGeometryReady() { refreshWindow(); }

    @Override
    int measuredContentHeight(Layout content) {
        float extent = itemExtent(itemValues.size(), rowPitch()) + content.padding().top() + content.padding().bottom();
        if (extent > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Virtual list total height exceeds supported layout extent");
        }
        return Math.round(extent);
    }

    private void refreshWindow() {
        int total = itemValues.size();
        UiRect visible = visibleBounds;
        boolean hasVisibleArea = !visible.isEmpty();
        float pitch = rowPitch();
        int paddingTop = childContainerLayout().hasLayout()
            ? Math.round(childContainerLayout().layout().padding().top()) : 0;
        long originY = (long) bounds().top() + childOriginOffsetY() + paddingTop;
        int visibleStart = hasVisibleArea
            ? (int) Math.max(0, Math.min(total, (long) Math.floor(((long) visible.top() - originY) / (double) pitch)))
            : 0;
        int visibleEnd = hasVisibleArea
            ? (int) Math.max(0, Math.min(total, (long) Math.ceil(((long) visible.bottom() - originY) / (double) pitch)))
            : 0;
        int nextFirst = hasVisibleArea ? Math.max(0, visibleStart - 1) : 0;
        int nextEnd = hasVisibleArea && visibleEnd < total ? visibleEnd + 1 : visibleEnd;
        if (nextFirst == first && nextEnd == end && Float.floatToIntBits(pitch) == Float.floatToIntBits(mountedPitch)) return;

        List<UiNode> mounted = new ArrayList<>(Math.max(2, nextEnd - nextFirst + 2));
        Map<K, Object[]> nextRetained = new HashMap<>();
        float gap = Math.max(0f, pitch - rowHeight);
        topSpacer.style(spacerStyle(hasVisibleArea ? nextFirst * pitch : 0f));
        mounted.add(topSpacer);
        for (int index = nextFirst; index < nextEnd; index++) {
            T item = itemValues.get(index);
            K itemKey = itemKeys.get(index);
            float rowMargin = index < total - 1 ? gap : 0f;
            Object[] existing = retained.get(itemKey);
            UiNode wrapper;
            if (existing == null) {
                UiNode node = Objects.requireNonNull(builder.apply(item), "item builder returned null");
                wrapper = UiNode.container(false, node).style(UiStyle.builder()
                    .height(rowHeight).fillWidth().flexShrink(0)
                    .margin(0, 0, rowMargin, 0).build());
                existing = new Object[]{item, wrapper};
            } else {
                if (Objects.equals(existing[0], item)) existing[0] = item;
                wrapper = (UiNode) existing[1];
                Length desiredMargin = Length.px(rowMargin);
                if (!wrapper.style.layoutStyle().marginBottom().equals(desiredMargin)) {
                    wrapper.style(wrapper.style.toBuilder().margin(Length.ZERO, Length.ZERO, desiredMargin, Length.ZERO).build());
                }
            }
            nextRetained.put(itemKey, existing);
            mounted.add(wrapper);
        }
        float bottomHeight = itemExtent(hasVisibleArea ? total - nextEnd : total, pitch);
        bottomSpacer.style(spacerStyle(bottomHeight));
        mounted.add(bottomSpacer);
        replaceChildren(mounted);
        retained = nextRetained;
        first = nextFirst;
        end = nextEnd;
        mountedPitch = pitch;
    }

    /** Virtual rows are fixed-height; percentage gaps resolve against the content inline size. */
    private float rowPitch() {
        Length gap = style.layoutStyle().gapY();
        Length.Kind kind = gap.kind();
        float resolved;
        if (kind == Length.Kind.PX) resolved = gap.pixels();
        else if (kind == Length.Kind.PERCENT) resolved = contentInlineSize() * gap.percent() / 100f;
        else if (kind == Length.Kind.CALC) resolved = gap.pixels() + contentInlineSize() * gap.percent() / 100f;
        else resolved = 0f;
        return rowHeight + Math.max(0f, resolved);
    }

    private float itemExtent(int count, float pitch) {
        if (count <= 0) return 0f;
        double extent = (double) count * rowHeight + (double) (count - 1) * (pitch - rowHeight);
        if (extent > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Virtual list total height exceeds supported layout extent");
        }
        return (float) extent;
    }

    private float contentInlineSize() {
        if (!childContainerLayout().hasLayout()) return 0f;
        Layout layout = childContainerLayout().layout();
        return Math.max(0f, layout.width() - layout.padding().left() - layout.padding().right());
    }
}
