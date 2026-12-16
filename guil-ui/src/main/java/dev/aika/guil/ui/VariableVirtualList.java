package dev.aika.guil.ui;

import dev.aika.guil.Align;
import dev.aika.guil.Display;
import dev.aika.guil.FlexDirection;
import dev.aika.guil.FlexWrap;
import dev.aika.guil.Justify;
import dev.aika.guil.Layout;
import dev.aika.guil.Length;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/** Vertical virtual list that measures mounted rows at the available content width. */
public final class VariableVirtualList<T, K> extends ScrollView {
    private static final class Item<T, K> {
        final T value;
        final K key;
        final int estimate;
        float height;

        Item(T value, K key, int estimate) {
            this.value = value;
            this.key = key;
            this.estimate = estimate;
            height = estimate;
        }
    }

    private static final class Row<T> {
        T value;
        final UiNode wrapper;

        Row(T value, UiNode child) {
            this.value = value;
            wrapper = UiNode.container(false, child);
        }
    }

    private final ToIntFunction<T> estimate;
    private final Function<T, K> key;
    private final Function<T, UiNode> builder;
    private final BiConsumer<T, UiNode> updater;
    private final UiNode top = UiNode.container(false);
    private final UiNode bottom = UiNode.container(false);
    private Map<K, Row<T>> retained = new HashMap<>();
    private List<Item<T, K>> items = List.of();
    private Map<K, Integer> positions = Map.of();
    private HeightIndex heights = new HeightIndex(items, item -> item.height);
    private int first = -1;
    private int end;
    private float measuredWidth = -1;
    private float mountedGap;
    private boolean spacersDirty;
    private boolean stickToBottom;
    private boolean follow;
    private float previousMax;
    private float previousScroll;
    private K anchor;
    private double anchorOffset;
    private boolean measuringWindow;

    private VariableVirtualList(ToIntFunction<T> estimate, Function<T, K> key,
                                Function<T, UiNode> builder, BiConsumer<T, UiNode> updater) {
        super(false, true);
        this.estimate = Objects.requireNonNull(estimate, "estimatedHeight");
        this.key = Objects.requireNonNull(key, "key");
        this.builder = Objects.requireNonNull(builder, "itemBuilder");
        this.updater = updater;
        replaceChildren(top, bottom);
    }

    VariableVirtualList(List<T> source, ToIntFunction<T> estimate, Function<T, K> key,
                        Function<T, UiNode> builder) {
        this(estimate, key, builder, null);
        itemsChanged(Objects.requireNonNull(source, "items"));
    }

    VariableVirtualList(ReadOnlyState<List<T>> source, ToIntFunction<T> estimate, Function<T, K> key,
                        Function<T, UiNode> builder, BiConsumer<T, UiNode> updater) {
        this(estimate, key, builder, Objects.requireNonNull(updater, "itemUpdater"));
        bind(Objects.requireNonNull(source, "items"), this::itemsChanged);
    }

    /** Start at the bottom and follow updates while scrolled to the bottom. Scrolling up pauses following. */
    public VariableVirtualList<T, K> stickToBottom(boolean enabled) {
        checkMutation();
        stickToBottom = enabled;
        if (enabled) scrollTo(0, maxScrollY());
        return this;
    }

    private void itemsChanged(List<T> values) {
        if (values == null) values = List.of();
        if (values.size() == items.size() && updateValues(values)) return;
        var next = new ArrayList<Item<T, K>>(values.size());
        var indices = new HashMap<K, Integer>();
        for (T value : values) {
            K id = Objects.requireNonNull(key.apply(value), "list item key must not be null");
            if (indices.put(id, next.size()) != null) throw new IllegalArgumentException("Duplicate list item key: " + id);
            Integer oldIndex = positions.get(id);
            var old = oldIndex == null ? null : items.get(oldIndex);
            if (old != null && Objects.equals(old.value, value)) {
                next.add(old);
            } else {
                next.add(newItem(value, id));
            }
        }
        HeightIndex index = new HeightIndex(next, item -> item.height);
        checkedHeight(index.extent(mountedGap));
        items = next;
        positions = indices;
        heights = index;
        first = -1;
        markDirty();
        retained.keySet().retainAll(indices.keySet());
        updateRows(items);
    }

    private Item<T, K> newItem(T value, K id) {
        int height = estimate.applyAsInt(value);
        if (height <= 0) throw new IllegalArgumentException("estimatedHeight must be positive");
        return new Item<>(value, id, height);
    }

    // Streaming edits still require comparing the source snapshot, but only changed rows
    // need estimates and tree updates. Validate all replacements before committing them.
    private boolean updateValues(List<T> values) {
        var changed = new ArrayList<Item<T, K>>();
        int i = 0;
        for (T value : values) {
            var old = items.get(i++);
            if (old.value == value) continue;
            if (!old.key.equals(key.apply(value))) return false;
            if (!Objects.equals(old.value, value)) changed.add(newItem(value, old.key));
        }
        if (changed.isEmpty()) return true;
        double extent = heights.extent(mountedGap);
        for (var item : changed) extent += (double) item.height - items.get(positions.get(item.key)).height;
        checkedHeight(extent);
        for (var item : changed) {
            int index = positions.get(item.key);
            var old = items.set(index, item);
            heights.add(index, (double) item.height - old.height);
            if (index < first || index >= end) spacersDirty = true;
        }
        markDirty();
        updateRows(changed);
        return true;
    }

    private void updateRows(List<Item<T, K>> updates) {
        if (retained.isEmpty()) return;
        Throwable failure = null;
        for (var item : updates) {
            Row<T> row = retained.get(item.key);
            if (row == null || Objects.equals(row.value, item.value)) continue;
            try {
                updater.accept(item.value, row.wrapper.children.get(0));
                row.value = item.value;
            } catch (RuntimeException | Error ex) {
                if (failure == null) failure = ex;
                else if (failure != ex) failure.addSuppressed(ex);
            }
        }
        UiRuntime.rethrow(failure);
    }

    @Override
    void syncLayoutStyle() {
        super.syncLayoutStyle();
        var content = childContainerLayout();
        content.style(content.style().toBuilder().display(Display.FLEX).flexDirection(FlexDirection.COLUMN)
            .flexWrap(FlexWrap.NO_WRAP).gap(0).alignItems(Align.START)
            .alignContent(Justify.START).justifyContent(Justify.START).build());
    }

    private float gap() {
        Length length = style.layoutStyle().gapY();
        return switch (length.kind()) {
            case PX -> Math.max(0, length.pixels());
            case PERCENT, CALC -> Math.max(0, length.pixels() + measuredWidth * length.percent() / 100f);
            default -> 0;
        };
    }

    private static int checkedHeight(double height) {
        if (height > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Virtual list total height exceeds supported layout extent");
        }
        return (int) Math.round(height);
    }

    @Override
    void onInvalidateTextMetrics() { measuredWidth = Float.NaN; }

    @Override
    int measuredContentHeight(Layout content) {
        float width = Math.max(0, content.width() - content.padding().left() - content.padding().right());
        if (width != measuredWidth) {
            if (measuredWidth != -1) {
                for (var item : items) item.height = item.estimate;
                heights = new HeightIndex(items, item -> item.height);
                spacersDirty = true;
            }
            measuredWidth = width;
        }
        // Key lookup also works after a reorder, before the new window replaces the old children.
        if (isEffectivelyVisible()) {
            for (var entry : retained.entrySet()) {
                int i = positions.get(entry.getKey());
                var item = items.get(i);
                float actual = entry.getValue().wrapper.layoutSnapshot().height();
                if (actual != item.height) {
                    heights.add(i, (double) actual - item.height);
                    item.height = actual;
                }
            }
        }
        return checkedHeight(heights.extent(gap()) + content.padding().top() + content.padding().bottom());
    }

    @Override
    void beforeChildBounds() {
        // ScrollView clamps during this pass. Detect explicit scrolling before that clamp.
        if (scrollY() != previousScroll) anchor = null;
        follow = stickToBottom && scrollY() >= previousMax;
        super.beforeChildBounds();
    }

    @Override
    void onAfterLayout() {
        if (runtime != null) runtime.afterGeometry(this);
    }

    @Override
    void onGeometryReady() {
        float gap = gap();
        int size = items.size();
        int start = 0, stop = 0;
        Layout content = childContainerLayout().layout();
        double inset = content.y() + content.padding().top();
        if (follow) scrollTo(0, maxScrollY());
        else if (anchor != null) {
            Integer index = positions.get(anchor);
            if (index != null) scrollTo(0, (float) (heights.offset(index, gap) + inset - anchorOffset));
        }
        previousScroll = scrollY();
        previousMax = maxScrollY();
        if (!visibleBounds.isEmpty()) {
            double origin = bounds().top() + (double) childOriginOffsetY() + Math.round(content.padding().top());
            int visible = heights.firstVisible(visibleBounds.top() - origin, gap);
            start = Math.max(0, visible - 1);
            stop = Math.min(size, heights.endVisible(visibleBounds.bottom() - origin, gap) + 1);
            anchor = visible < size ? items.get(visible).key : null;
            anchorOffset = heights.offset(visible, gap) + inset - scrollY();
        }
        // If estimates were too tall, grow in batches until the viewport is filled, then trim.
        if (measuringWindow && first >= 0 && start < end && stop > first) {
            int batch = Math.max(1, end - first);
            long expanded = 2L * batch;
            if (stop > end) stop = Math.max(stop, (int) Math.min(size, start + expanded));
            if (start < first) start = Math.min(start, (int) Math.max(0L, stop - expanded));
        }
        measuringWindow = false;
        if (first == start && end == stop && mountedGap == gap && !spacersDirty) return;

        var mounted = new ArrayList<UiNode>(stop - start + 2);
        var rows = new HashMap<K, Row<T>>();
        top.style(spacer((float) heights.offset(start, gap)));
        mounted.add(top);
        for (int i = start; i < stop; i++) {
            var item = items.get(i);
            Row<T> row = retained.get(item.key);
            if (row == null) {
                row = new Row<>(item.value, Objects.requireNonNull(builder.apply(item.value), "item builder returned null"));
                measuringWindow = true;
            }
            if (first == -1 || mountedGap != gap || row.wrapper.parent == null) {
                float margin = i + 1 < size ? gap : 0;
                row.wrapper.style(s -> s.fillWidth().flexShrink(0).margin(0, 0, margin, 0));
            }
            rows.put(item.key, row);
            mounted.add(row.wrapper);
        }
        bottom.style(spacer((float) (heights.extent(gap) - heights.offset(stop, gap))));
        mounted.add(bottom);
        replaceChildren(mounted);
        retained = rows;
        first = start;
        end = stop;
        mountedGap = gap;
        spacersDirty = false;
    }

    private static UiStyle spacer(float height) {
        // The total and prefix sums can round differently across zero-height rows.
        return UiStyle.builder().height(Math.max(0f, height)).fillWidth().flexShrink(0).build();
    }
}
