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
    private float mountedPitch = Float.NaN;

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
        Map<K, Entry<T, K>> previous = new HashMap<>();
        for (Entry<T, K> entry : items) {
            if (retained.containsKey(entry.key())) previous.put(entry.key(), entry);
        }
        for (T item : snapshot) {
            K itemKey = Objects.requireNonNull(key.apply(item), "list item key must not be null");
            if (seen.putIfAbsent(itemKey, Boolean.TRUE) != null) {
                throw new IllegalArgumentException("Duplicate list item key: " + itemKey);
            }
            next.add(new Entry<>(item, itemKey));
        }
        itemExtent(snapshot.size(), rowPitch());
        Map<K, UiNode> stillPresent = new HashMap<>();
        for (Entry<T, K> entry : next) {
            UiNode row = retained.get(entry.key());
            if (row == null) continue;
            stillPresent.put(entry.key(), row);
            Entry<T, K> oldEntry = previous.get(entry.key());
            if (oldEntry != null && !Objects.equals(oldEntry.item(), entry.item())) {
                updater.accept(entry.item(), row.children.get(0));
            }
        }
        retained.clear();
        retained.putAll(stillPresent);
        items = List.copyOf(next);
        first = end = -1;
        if (runtime != null) runtime.markLayoutDirty();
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
        if (runtime != null) runtime.afterGeometry(this::refreshWindow);
    }

    @Override
    int measuredContentHeight(Layout content) {
        float extent = itemExtent(items.size(), rowPitch()) + content.padding().top() + content.padding().bottom();
        if (extent > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Virtual list total height exceeds supported layout extent");
        }
        return Math.round(extent);
    }

    private void refreshWindow() {
        int total = items.size();
        UiRect visible = visibleBounds();
        boolean hasVisibleArea = !visible.isEmpty();
        float pitch = rowPitch();
        int paddingTop = childContainerLayout().hasLayout()
            ? Math.round(childContainerLayout().layout().padding().top()) : 0;
        long originY = (long) bounds().top() + childOriginOffsetY() + paddingTop;
        long firstVisibleRow = hasVisibleArea
            ? (long) Math.floor(((long) visible.top() - originY) / (double) pitch)
            : 0;
        long afterVisibleRow = hasVisibleArea
            ? (long) Math.ceil(((long) visible.bottom() - originY) / (double) pitch)
            : 0;
        int visibleStart = (int) Math.max(0, Math.min((long) total, firstVisibleRow));
        int visibleEnd = (int) Math.max(0, Math.min((long) total, afterVisibleRow));
        int nextFirst = hasVisibleArea ? Math.max(0, visibleStart - 1) : 0;
        int nextEnd = hasVisibleArea && visibleEnd < total ? visibleEnd + 1 : visibleEnd;
        if (nextFirst == first && nextEnd == end && Float.floatToIntBits(pitch) == Float.floatToIntBits(mountedPitch)) return;

        List<UiNode> mounted = new ArrayList<>(Math.max(2, nextEnd - nextFirst + 2));
        Map<K, UiNode> nextRetained = new HashMap<>();
        float gap = Math.max(0f, pitch - rowHeight);
        float topHeight = hasVisibleArea ? nextFirst * pitch : 0f;
        topSpacer.style(style -> style.height(topHeight));
        mounted.add(topSpacer);
        for (int index = nextFirst; index < nextEnd; index++) {
            Entry<T, K> entry = items.get(index);
            T item = entry.item();
            K itemKey = entry.key();
            float rowMargin = index < total - 1 ? gap : 0f;
            UiNode row = retained.get(itemKey);
            if (row == null) {
                UiNode node = Objects.requireNonNull(builder.apply(item), "item builder returned null");
                row = UiNode.container(false, node).style(style -> style
                    .height(rowHeight).fillWidth().flexShrink(0)
                    .margin(0, 0, rowMargin, 0));
            } else {
                Length desiredMargin = Length.px(rowMargin);
                if (!row.style.layoutStyle().marginBottom().equals(desiredMargin)) {
                    row.style(style -> style.margin(Length.ZERO, Length.ZERO, desiredMargin, Length.ZERO));
                }
            }
            nextRetained.put(itemKey, row);
            mounted.add(row);
        }
        int omittedBottom = total - nextEnd;
        float bottomHeight = hasVisibleArea ? itemExtent(omittedBottom, pitch)
            : itemExtent(total, pitch);
        bottomSpacer.style(style -> style.height(bottomHeight));
        mounted.add(bottomSpacer);
        setChildren(mounted);
        retained.clear();
        retained.putAll(nextRetained);
        first = nextFirst;
        end = nextEnd;
        mountedPitch = pitch;
    }

    /** Virtual rows are fixed-height; percentage gaps resolve against the content inline size. */
    private float rowPitch() {
        Length gap = style.layoutStyle().gapY();
        float resolved = switch (gap.kind()) {
            case PX -> gap.pixels();
            case PERCENT -> contentInlineSize() * gap.percent() / 100f;
            case CALC -> gap.pixels() + contentInlineSize() * gap.percent() / 100f;
            case AUTO -> 0f;
        };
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
        var layout = childContainerLayout().layout();
        return Math.max(0f, layout.width() - layout.padding().left() - layout.padding().right());
    }

    private record Entry<T, K>(T item, K key) { }
}
