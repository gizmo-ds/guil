package dev.aika.guil.graph;

/**
 * The complete polyline before clipping, from output to input in the decorator's canvas coordinates.
 * The editor reuses this view. Only read it during {@link GraphTheme.WireDecorator#paint}.
 */
public sealed interface WireRoute permits WireCurve {
    record Point(double x, double y) { }

    int pointCount();
    double x(int index);
    double y(int index);
    double zoom();

    /** Total length in viewport units, including offscreen segments. */
    double length();

    /** Interpolates by distance along the polyline, from 0 (output) to 1 (input). */
    Point pointAt(double fraction);
}
