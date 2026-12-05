package dev.aika.guil.internal;

/**
 * Minimal fixed-size primitive {@code byte} array wrapper used by the grid occupancy matrix.
 * Replaces the former fastutil dependency so GUIL has no third-party runtime dependencies.
 */
public final class ByteArrayList {
    private final byte[] data;

    /** Creates a zero-filled list with exactly {@code size} elements. */
    public ByteArrayList(int size) {
        if (size < 0) {
            throw new IllegalArgumentException("size must be non-negative: " + size);
        }
        this.data = new byte[size];
    }

    public int size() {
        return data.length;
    }

    public boolean isEmpty() {
        return data.length == 0;
    }

    public byte getByte(int index) {
        return data[index];
    }

    public byte set(int index, byte value) {
        byte old = data[index];
        data[index] = value;
        return old;
    }
}
