package dev.aika.guil.ui;

import java.util.Arrays;
import java.util.Objects;

/** Scan converts a swept square brush, merging coverage before blending. */
final class Polyline {
    private Polyline() { }

    static void stroke(PaintCanvas canvas, double[] xy, int count, double width, int argb) {
        Objects.requireNonNull(xy, "xy");
        if (count < 0 || count > xy.length / 2 || !Double.isFinite(width) || width <= 0) {
            throw new IllegalArgumentException("Invalid point count or stroke width");
        }
        long size = Math.max(1, Math.round(width));
        long offset = size / 2;
        for (int i = 0; i < count * 2; i++) {
            double value = xy[i];
            if (!Double.isFinite(value) || Math.round(value) < Integer.MIN_VALUE + offset
                    || Math.round(value) > Integer.MAX_VALUE - (size - offset)) {
                throw new IllegalArgumentException("Stroke outside integer canvas range");
            }
        }
        if (count < 2) return;

        int top = Integer.MAX_VALUE;
        int bottom = Integer.MIN_VALUE;
        for (int i = 1; i < count * 2; i += 2) {
            top = Math.min(top, (int) (Math.round(xy[i]) - offset));
            bottom = Math.max(bottom, (int) (Math.round(xy[i]) - offset + size));
        }
        long[] spans = new long[count - 1];
        for (int y = top; y < bottom; ) {
            int next = bottom;
            int used = 0;
            for (int i = 2; i < count * 2; i += 2) {
                int a = xy[i - 1] <= xy[i + 1] ? i - 2 : i;
                int b = a == i ? i - 2 : i;
                long start = Math.round(xy[a + 1]) - offset;
                long end = Math.round(xy[b + 1]) - offset;
                if (y < start) {
                    next = Math.min(next, (int) start);
                    continue;
                }
                if (y >= end + size) continue;
                // Axis-aligned segments have constant coverage until the next boundary.
                next = Math.min(next, (int) (end + size));
                long x0 = Math.round(xy[a]) - offset;
                long x1 = Math.round(xy[b]) - offset;
                long left = Math.min(x0, x1);
                long right = Math.max(x0, x1) + size;
                if (start != end && x0 != x1) {
                    next = y + 1;
                    double slope = (double) (x1 - x0) / (end - start);
                    // Shallow lines share an exact half-row boundary between adjacent runs.
                    boolean shallow = Math.abs(slope) > 1;
                    double pad = shallow ? 0.5 : 0;
                    double first = x0 + slope * (y - start - size + 1 - pad);
                    double last = x0 + slope * (y - start + pad);
                    left = Math.max(left, Math.round(Math.min(first, last) + pad));
                    right = Math.min(right, Math.round(Math.max(first, last) - pad) + size);
                }
                // Signed left in the high word makes a primitive sort order spans by start.
                spans[used++] = (left << 32) | (right & 0xffffffffL);
            }
            Arrays.sort(spans, 0, used);
            for (int i = 0; i < used; ) {
                int left = (int) (spans[i] >> 32);
                int right = (int) spans[i++];
                while (i < used && (spans[i] >> 32) <= right) {
                    right = Math.max(right, (int) spans[i++]);
                }
                canvas.fillRect(left, y, right, next, argb);
            }
            y = next;
        }
    }
}
