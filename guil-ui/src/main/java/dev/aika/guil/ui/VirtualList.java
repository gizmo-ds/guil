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
    private Map<K, MountedRow<T>> retained = new HashMap<>();
    private List<Entry<T, K>> items = List.of();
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
        setChildren(topSpacer, bottomSpacer);
        bind(Objects.requireNonNull(items, "items must not be null"), this::itemsChanged);
    }

    private static UiNode spacer() {
        return UiNode.container(false).style(style -> style.height(0).fillWidth());
    }

    private void itemsChanged(List<T> nextItems) {
        List<Entry<T, K>> next = new ArrayList<>(nextItems == null ? 0 : nextItems.size());
        Set<K> seen = new HashSet<>();
        if (nextItems != null) {
            for (T item : nextItems) {
                K itemKey = Objects.requireNonNull(key.apply(item), "list item key must not be null");
                if (!seen.add(itemKey)) throw new IllegalArgumentException("Duplicate list item key: " + itemKey);
                next.add(new Entry<>(item, itemKey));
            }
        }
        itemExtent(next.size(), rowPitch());
        Map<K, MountedRow<T>> kept = new HashMap<>();
        for (Entry<T, K> entry : next) {
            MountedRow<T> row = retained.get(entry.key());
            if (row == null) continue;
            if (!Objects.equals(row.item(), entry.item())) {
                updater.accept(entry.item(), row.wrapper().children.get(0));
            }
            kept.put(entry.key(), new MountedRow<>(entry.item(), row.wrapper()));
        }
        retained = kept;
        items = next;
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
        if (runtime != null) runtime.afterGeometry(this);
    }

    @Override
    void onGeometryReady() { refreshWindow();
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
        Map<K, MountedRow<T>> nextRetained = new HashMap<>();
        float gap = Math.max(0f, pitch - rowHeight);
        topSpacer.style(style -> style.height(hasVisibleArea ? nextFirst * pitch : 0f));
        mounted.add(topSpacer);
        for (int index = nextFirst; index < nextEnd; index++) {
            Entry<T, K> entry = items.get(index);
            float rowMargin = index < total - 1 ? gap : 0f;
            MountedRow<T> existing = retained.get(entry.key());
            UiNode wrapper;
            if (existing == null) {
                UiNode node = Objects.requireNonNull(builder.apply(entry.item()), "item builder returned null");
                wrapper = UiNode.container(false, node).style(style -> style
                    .height(rowHeight).fillWidth().flexShrink(0)
                    .margin(0, 0, rowMargin, 0));
            } else {
                wrapper = existing.wrapper();
                Length desiredMargin = Length.px(rowMargin);
                if (!wrapper.style.layoutStyle().marginBottom().equals(desiredMargin)) {
                    wrapper.style(style -> style.margin(Length.ZERO, Length.ZERO, desiredMargin, Length.ZERO));
                }
            }
            nextRetained.put(entry.key(), new MountedRow<>(entry.item(), wrapper));
            mounted.add(wrapper);
        }
        float bottomHeight = itemExtent(hasVisibleArea ? total - nextEnd : total, pitch);
        bottomSpacer.style(style -> style.height(bottomHeight));
        mounted.add(bottomSpacer);
        setChildren(mounted);
        retained = nextRetained;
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
        Layout layout = childContainerLayout().layout();
        return Math.max(0f, layout.width() - layout.padding().left() - layout.padding().right());
    }

    private record Entry<T, K>(T item, K key) { }
    private record MountedRow<T>(T item, UiNode wrapper) { }
}
