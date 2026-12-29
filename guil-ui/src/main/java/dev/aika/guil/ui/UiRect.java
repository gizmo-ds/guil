package dev.aika.guil.ui;

/**
 * Integer logical-pixel rectangle using half-open edges {@code [left, right) x [top, bottom)}.
 * The API that supplies or accepts it defines the coordinate space, such as layout or viewport.
 */
public record UiRect(int left, int top, int right, int bottom) {
    public static final UiRect EMPTY = new UiRect(0, 0, 0, 0);

    public int width() {
        return Math.max(0, right - left);
    }

    public int height() {
        return Math.max(0, bottom - top);
    }

    public boolean isEmpty() {
        return right <= left || bottom <= top;
    }

    public boolean contains(double x, double y) {
        return !isEmpty() && x >= left && x < right && y >= top && y < bottom;
    }

    boolean contains(UiRect rect) {
        return rect.left >= left && rect.top >= top && rect.right <= right && rect.bottom <= bottom;
    }

    public UiRect intersect(UiRect other) {
        int l = Math.max(left, other.left);
        int t = Math.max(top, other.top);
        int r = Math.max(l, Math.min(right, other.right));
        int b = Math.max(t, Math.min(bottom, other.bottom));
        if (l == left && t == top && r == right && b == bottom) return this;
        if (l == other.left && t == other.top && r == other.right && b == other.bottom) return other;
        return new UiRect(l, t, r, b);
    }

    public UiRect translate(int dx, int dy) {
        return new UiRect(left + dx, top + dy, right + dx, bottom + dy);
    }
}
