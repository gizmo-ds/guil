package dev.aika.guil.internal;

import java.util.Arrays;

/**
 * Minimal growable primitive {@code int} list used by the layout engine.
 * Replaces the former fastutil dependency so GUIL has no third-party runtime dependencies.
 */
public final class IntArrayList {
    private int[] data;
    private int size;

    public IntArrayList() {
        this(10);
    }

    public IntArrayList(int capacity) {
        if (capacity < 0) {
            throw new IllegalArgumentException("capacity must be non-negative: " + capacity);
        }
        this.data = new int[capacity];
    }

    public int size() {
        return size;
    }

    public boolean isEmpty() {
        return size == 0;
    }

    public void add(int value) {
        if (size == data.length) {
            data = Arrays.copyOf(data, Math.max(4, data.length + (data.length >> 1) + 1));
        }
        data[size++] = value;
    }

    public int getInt(int index) {
        checkIndex(index);
        return data[index];
    }

    public int set(int index, int value) {
        checkIndex(index);
        int old = data[index];
        data[index] = value;
        return old;
    }

    public void clear() {
        size = 0;
    }

    /** Sorts the elements in ascending natural order. */
    public void sort() {
        Arrays.sort(data, 0, size);
    }

    /** Removes elements in {@code [from, to)}. */
    public void removeElements(int from, int to) {
        if (from < 0 || to > size || from > to) {
            throw new IndexOutOfBoundsException("Invalid range [" + from + ", " + to + ") for size " + size);
        }
        System.arraycopy(data, to, data, from, size - to);
        size -= to - from;
    }

    private void checkIndex(int index) {
        if (index < 0 || index >= size) {
            throw new IndexOutOfBoundsException("Index " + index + " out of bounds for size " + size);
        }
    }
}
