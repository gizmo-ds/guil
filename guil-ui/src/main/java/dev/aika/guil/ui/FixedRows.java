package dev.aika.guil.ui;

import dev.aika.guil.Align;
import dev.aika.guil.BoxSizing;
import dev.aika.guil.Display;
import dev.aika.guil.FlexDirection;
import dev.aika.guil.FlexWrap;
import dev.aika.guil.Justify;
import dev.aika.guil.Layout;
import dev.aika.guil.Length;
import dev.aika.guil.Node;
import dev.aika.guil.Position;

/** Fixed-height row geometry shared by virtual viewports. */
final class FixedRows {
    static final int DEFAULT_OVERSCAN = 1;
    private final int height;

    FixedRows(int height) {
        if (height <= 0) throw new IllegalArgumentException("rowHeight must be positive");
        this.height = height;
    }

    int height() { return height; }

    void configureRow(Node layout) {
        layout.style(layout.style().toBuilder().boxSizing(BoxSizing.BORDER_BOX).position(Position.STATIC)
            .height(height).minHeight(height).maxHeight(height).margin(0).flexBasis(height)
            .flexGrow(0).flexShrink(0).build());
    }

    static void configureContent(Node content, float gap) {
        content.style(content.style().toBuilder()
            .display(Display.FLEX).flexDirection(FlexDirection.COLUMN).flexWrap(FlexWrap.NO_WRAP)
            .gap(gap).alignItems(Align.START).alignContent(Justify.START).justifyContent(Justify.START).build());
    }

    void configureWindow(ScrollView viewport, float pitch) {
        configureContent(viewport.childContainerLayout(), Math.max(0, pitch - height));
    }

    static int offset(int index, float pitch) { return Math.round(index * pitch); }

    // Percentage gaps resolve against the content width, not the height of the mounted slice.
    void syncGap(ScrollView viewport, float pitch) {
        Node content = viewport.childContainerLayout();
        float gap = pitch - height;
        if (content.style().gapY().pixels() != gap) {
            configureContent(content, gap);
            viewport.markDirty();
        }
    }

    float pitch(Length gap, Layout content) {
        float width = content == null ? 0 : Math.max(0, content.width() - content.padding().horizontalSum());
        float resolved = gap.resolve(width);
        return height + (Float.isFinite(resolved) ? Math.max(0, resolved) : 0);
    }

    double extent(int count, float pitch) {
        double extent = count == 0 ? 0 : height + (count - 1) * (double) pitch;
        if (extent > Integer.MAX_VALUE) throw new IllegalArgumentException("Virtual list total height exceeds supported layout extent");
        return extent;
    }

    int contentHeight(int count, float pitch, Layout content) {
        double total = extent(count, pitch) + content.padding().verticalSum();
        if (total > Integer.MAX_VALUE) throw new IllegalArgumentException("Virtual list total height exceeds supported layout extent");
        return (int) Math.round(total);
    }

    int first(int count, float pitch, long start, int overscan) {
        long index = (long) Math.floor(start / (double) pitch);
        return (int) Math.max(0, Math.min(count, index) - overscan);
    }

    int end(int count, float pitch, long bottom, int overscan) {
        long index = (long) Math.ceil(bottom / (double) pitch);
        return (int) Math.min(count, Math.max(0, index) + overscan);
    }
}
