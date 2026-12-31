package dev.aika.guil.ui;

import dev.aika.guil.Length;

/** Half-open integer spans sampled at pixel centers. The CSS overlap factor is shared by all corners. */
record BoxShape(UiRect bounds, Corner tl, Corner tr, Corner br, Corner bl) {
    private static final Corner SQUARE = new Corner(0, 0);

    record Corner(double x, double y) {
        Corner inset(int horizontal, int vertical) {
            if (this == SQUARE || horizontal >= x || vertical >= y) return SQUARE;
            return new Corner(x - horizontal, y - vertical);
        }

        Corner scale(double ratio) { return this == SQUARE ? this : new Corner(x * ratio, y * ratio); }

        int indent(double distance) {
            if (distance >= y) return 0;
            double t = 1 - distance / y;
            return (int) Math.round(x * (1 - Math.sqrt(1 - t * t)));
        }
    }

    static BoxShape of(UiStyle style, UiRect bounds) {
        return fit(bounds, corner(style, bounds, 0), corner(style, bounds, 1), corner(style, bounds, 2), corner(style, bounds, 3));
    }

    static BoxShape rounded(UiRect bounds, double radius) {
        double fitted = Math.min(radius, Math.min(bounds.width(), bounds.height()) / 2.0);
        Corner corner = fitted <= 0 ? SQUARE : new Corner(fitted, fitted);
        return new BoxShape(bounds, corner, corner, corner, corner);
    }

    /** The radius shared by four circular corners, or zero for square, elliptical or unequal corners. */
    double uniformRadius() {
        return tl.x == tl.y && tl.equals(tr) && tl.equals(br) && tl.equals(bl) ? tl.x : 0;
    }

    private static Corner corner(UiStyle style, UiRect bounds, int i) {
        GcssBox.Radius radius = style.property(GcssBox.RADII.get(i), GcssBox.Radius.class);
        if (radius == null) return SQUARE;
        double x = resolve(radius.x(), bounds.width());
        double y = resolve(radius.y(), bounds.height());
        return x <= 0 || y <= 0 ? SQUARE : new Corner(x, y);
    }

    static double resolve(Length length, int size) { return length.pixels() + size * (length.percent() / 100.0); }

    private static BoxShape fit(UiRect bounds, Corner tl, Corner tr, Corner br, Corner bl) {
        if (bounds.isEmpty()) return new BoxShape(bounds, SQUARE, SQUARE, SQUARE, SQUARE);
        double horizontal = Math.max(tl.x + tr.x, bl.x + br.x);
        double vertical = Math.max(tl.y + bl.y, tr.y + br.y);
        if (horizontal <= bounds.width() && vertical <= bounds.height()) return new BoxShape(bounds, tl, tr, br, bl);
        double factor = Math.min(bounds.width() / horizontal, bounds.height() / vertical);
        return new BoxShape(bounds, tl.scale(factor), tr.scale(factor), br.scale(factor), bl.scale(factor));
    }

    BoxShape inset(int top, int right, int bottom, int left) {
        if ((top | right | bottom | left) == 0) return this;
        UiRect inner = new UiRect(bounds.left() + left, bounds.top() + top, bounds.right() - right, bounds.bottom() - bottom);
        return fit(inner, tl.inset(left, top), tr.inset(right, top), br.inset(right, bottom), bl.inset(left, bottom));
    }

    BoxShape expand(int amount) { return inset(-amount, -amount, -amount, -amount); }

    BoxShape translate(int x, int y) {
        return (x | y) == 0 ? this : new BoxShape(bounds.translate(x, y), tl, tr, br, bl);
    }

    boolean rounded() { return tl != SQUARE || tr != SQUARE || br != SQUARE || bl != SQUARE; }

    boolean covers(int row) { return row >= bounds.top() && row < bounds.bottom() && bounds.left() < bounds.right(); }

    int left(int row) {
        double top = row + .5 - bounds.top();
        return bounds.left() + (top < tl.y ? tl.indent(top) : bl.indent(bounds.bottom() - row - .5));
    }

    int right(int row) {
        double top = row + .5 - bounds.top();
        return bounds.right() - (top < tr.y ? tr.indent(top) : br.indent(bounds.bottom() - row - .5));
    }
}
