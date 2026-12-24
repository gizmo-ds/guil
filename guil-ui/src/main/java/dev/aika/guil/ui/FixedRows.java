package dev.aika.guil.ui;

import dev.aika.guil.Align;
import dev.aika.guil.Display;
import dev.aika.guil.FlexDirection;
import dev.aika.guil.FlexWrap;
import dev.aika.guil.Justify;
import dev.aika.guil.Layout;
import dev.aika.guil.Length;
import dev.aika.guil.Node;

/** Fixed-height row geometry, with one extra mounted row on either side of the viewport. */
record FixedRows(int height) {
    FixedRows {
        if (height <= 0) throw new IllegalArgumentException("rowHeight must be positive");
    }

    static void configureContent(Node content, float gap) {
        content.style(content.style().toBuilder()
            .display(Display.FLEX).flexDirection(FlexDirection.COLUMN).flexWrap(FlexWrap.NO_WRAP)
            .gap(gap).alignItems(Align.START).alignContent(Justify.START).justifyContent(Justify.START).build());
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

    int first(int count, float pitch, long start) {
        long index = (long) Math.floor(start / (double) pitch);
        return (int) Math.max(0, Math.min(count, index) - 1);
    }

    int end(int count, float pitch, long bottom) {
        long index = (long) Math.ceil(bottom / (double) pitch);
        return (int) Math.min(count, Math.max(0, index) + 1);
    }
}
