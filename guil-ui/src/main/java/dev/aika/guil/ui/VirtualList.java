package dev.aika.guil.ui;

import dev.aika.guil.Align;
import dev.aika.guil.Display;
import dev.aika.guil.FlexDirection;
import dev.aika.guil.FlexWrap;
import dev.aika.guil.LayoutStyle;
import dev.aika.guil.Justify;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Function;

/** Fixed-height vertical list that mounts only rows intersecting its viewport (plus one row of overscan). */
final class VirtualList<T, K> extends ScrollView {
    private final int rowHeight;
    private final Function<T, K> key;
    private final Function<T, UiNode> builder;
    private final BiConsumer<T, UiNode> updater;
    private final UiNode topSpacer = spacer(0);
    private final UiNode bottomSpacer = spacer(0);
    private final Map<K, UiNode> retained = new HashMap<>();
    private List<Entry<T, K>> items = List.of();
    private int first = -1;
    private int end = -1;

    VirtualList(State<List<T>> items, int rowHeight, Function<T, K> key,
                Function<T, UiNode> builder, BiConsumer<T, UiNode> updater) {
        super(false, true, spacer(0), spacer(0));
        if (rowHeight <= 0) throw new IllegalArgumentException("rowHeight must be positive");
        this.rowHeight = rowHeight;
        this.key = Objects.requireNonNull(key, "key must not be null");
        this.builder = Objects.requireNonNull(builder, "builder must not be null");
        this.updater = Objects.requireNonNull(updater, "updater must not be null");
        setChildren(topSpacer, bottomSpacer);
        bind(Objects.requireNonNull(items, "items must not be null"), this::itemsChanged);
    }

    private static UiNode spacer(int height) {
        return UiNode.container(false).style(style -> style.height(height).fillWidth());
    }

    private void itemsChanged(List<T> nextItems) {
        List<T> snapshot = nextItems == null ? List.of() : List.copyOf(nextItems);
        List<Entry<T, K>> next = new ArrayList<>(snapshot.size());
        Map<K, Boolean> seen = new HashMap<>();
        for (T item : snapshot) {
            K itemKey = Objects.requireNonNull(key.apply(item), "list item key must not be null");
            if (seen.putIfAbsent(itemKey, Boolean.TRUE) != null) {
                throw new IllegalArgumentException("Duplicate list item key: " + itemKey);
            }
            next.add(new Entry<>(item, itemKey));
        }
        long extent = (long) snapshot.size() * rowHeight;
        if (extent > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Virtual list total height exceeds supported layout extent");
        }
        items = List.copyOf(next);
        first = end = -1;
        refreshWindow(true);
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
            .padding(0)
            .alignItems(Align.START)
            .alignContent(Justify.START)
            .justifyContent(Justify.START)
            .build());
    }

    @Override
    void onAfterLayout() {
        if (runtime != null) runtime.afterGeometry(() -> refreshWindow(false));
    }

    private void refreshWindow(boolean updateExisting) {
        int total = items.size();
        UiRect visible = visibleBounds();
        boolean hasVisibleArea = !visible.isEmpty();
        long originY = (long) bounds().top() + childOriginOffsetY();
        long firstVisibleRow = hasVisibleArea
            ? Math.floorDiv((long) visible.top() - originY, rowHeight)
            : 0;
        long afterVisibleRow = hasVisibleArea
            ? ceilDiv((long) visible.bottom() - originY, rowHeight)
            : 0;
        int visibleStart = (int) Math.max(0, Math.min((long) total, firstVisibleRow));
        int visibleEnd = (int) Math.max(0, Math.min((long) total, afterVisibleRow));
        int nextFirst = hasVisibleArea ? Math.max(0, visibleStart - 1) : 0;
        int nextEnd = hasVisibleArea && visibleEnd < total ? visibleEnd + 1 : visibleEnd;
        if (nextFirst == first && nextEnd == end) return;

        List<UiNode> mounted = new ArrayList<>(Math.max(2, nextEnd - nextFirst + 2));
        Map<K, UiNode> nextRetained = new HashMap<>();
        topSpacer.style(style -> style.height((int) ((long) nextFirst * rowHeight)));
        mounted.add(topSpacer);
        for (int index = nextFirst; index < nextEnd; index++) {
            Entry<T, K> entry = items.get(index);
            T item = entry.item();
            K itemKey = entry.key();
            UiNode row = retained.get(itemKey);
            if (row == null) {
                UiNode node = Objects.requireNonNull(builder.apply(item), "item builder returned null");
                row = UiNode.container(false, node).style(style -> style
                    .height(rowHeight).fillWidth().flexShrink(0));
            } else if (updateExisting) {
                updater.accept(item, row.children.get(0));
            }
            nextRetained.put(itemKey, row);
            mounted.add(row);
        }
        bottomSpacer.style(style -> style.height((total - nextEnd) * rowHeight));
        mounted.add(bottomSpacer);
        setChildren(mounted);
        retained.clear();
        retained.putAll(nextRetained);
        first = nextFirst;
        end = nextEnd;
    }

    private static long ceilDiv(long value, long divisor) {
        return -Math.floorDiv(-value, divisor);
    }

    private record Entry<T, K>(T item, K key) { }
}
