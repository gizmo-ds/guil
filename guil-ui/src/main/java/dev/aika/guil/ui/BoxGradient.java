package dev.aika.guil.ui;

import dev.aika.guil.Length;

import java.util.ArrayList;
import java.util.List;

/** A linear gradient in CSS coordinates (zero points up, angles turn clockwise). */
record BoxGradient(double dx, double dy, boolean corner, List<Stop> stops) {
    private record Stop(GcssBox.Ink ink, Length position) { }

    static BoxGradient parse(String token) {
        if (!token.endsWith(")")) throw new IllegalArgumentException("Expected linear-gradient(...)");
        GcssSource source = new GcssSource(token.substring("linear-gradient(".length(), token.length() - 1));
        String first = source.readUntil(",");
        double dx = 0;
        double dy = 1;
        boolean corner = false;
        List<Stop> stops = new ArrayList<>();
        List<String> heading = GcssParser.splitValues(first);
        boolean direction = false;
        if (!heading.isEmpty() && heading.get(0).equals("to")) {
            direction = true;
            if (heading.size() < 2 || heading.size() > 3) throw new IllegalArgumentException("Invalid gradient direction");
            dy = 0;
            for (int i = 1; i < heading.size(); i++) {
                String side = heading.get(i);
                if (dx == 0 && side.equals("left")) dx = -1;
                else if (dx == 0 && side.equals("right")) dx = 1;
                else if (dy == 0 && side.equals("top")) dy = -1;
                else if (dy == 0 && side.equals("bottom")) dy = 1;
                else throw new IllegalArgumentException("Invalid gradient side: " + side);
            }
            corner = dx != 0 && dy != 0;
        } else if (first.endsWith("deg") || first.endsWith("rad") || first.endsWith("turn") || first.equals("0")) {
            direction = true;
            double radians = angle(first);
            dx = Math.sin(radians);
            dy = -Math.cos(radians);
            if (Math.abs(dx) < 1e-12) dx = 0;
            if (Math.abs(dy) < 1e-12) dy = 0;
        } else addStop(heading, stops);
        int count = direction ? 0 : 1;
        while (source.take(',')) {
            addStop(GcssParser.splitValues(source.readUntil(",")), stops);
            count++;
        }
        if (count < 2) throw new IllegalArgumentException("Expected two gradient stops");
        return new BoxGradient(dx, dy, corner, List.copyOf(stops));
    }

    private static double angle(String value) {
        if (value.equals("0")) return 0;
        int unit = value.endsWith("turn") || value.endsWith("grad") ? 4 : 3;
        double number = Double.parseDouble(value.substring(0, value.length() - unit));
        double radians = switch (value.substring(value.length() - unit)) {
            case "grad" -> Math.PI * (number / 200);
            case "deg" -> Math.toRadians(number);
            case "turn" -> number * (2 * Math.PI);
            default -> number;
        };
        if (!Double.isFinite(radians)) throw new IllegalArgumentException("Invalid gradient angle");
        return radians;
    }

    private static void addStop(List<String> tokens, List<Stop> stops) {
        if (tokens.isEmpty() || tokens.size() > 3) throw new IllegalArgumentException("Invalid color stop");
        GcssBox.Ink color = GcssBox.ink(tokens.get(0));
        if (tokens.size() == 1) stops.add(new Stop(color, null));
        else for (int i = 1; i < tokens.size(); i++) stops.add(new Stop(color, GcssBox.length(tokens.get(i), false)));
    }

    /** Fix up decreasing, omitted, and mixed-unit stops against the original, unclipped box. */
    private double[] positions(double size) {
        double[] positions = new double[stops.size()];
        int previous = -1;
        for (int i = 0; i < positions.length; i++) {
            Length pos = stops.get(i).position;
            if (pos != null) positions[i] = pos.pixels() + size * pos.percent() / 100;
            else if (i == positions.length - 1) positions[i] = size;
            else if (i != 0) continue;
            if (previous >= 0) {
                positions[i] = Math.max(positions[previous], positions[i]);
                double step = (positions[i] - positions[previous]) / (i - previous);
                for (int j = previous + 1; j < i; j++) positions[j] = positions[previous] + step * (j - previous);
            }
            previous = i;
        }
        return positions;
    }

    void paint(PaintCanvas canvas, BoxShape shape, UiRect clip, int current) {
        UiRect bounds = shape.bounds();
        double x = dx;
        double y = dy;
        if (corner) {
            double diagonal = Math.hypot(bounds.width(), bounds.height());
            x *= bounds.height() / diagonal;
            y *= bounds.width() / diagonal;
        }
        double size = Math.abs(x) * bounds.width() + Math.abs(y) * bounds.height();
        double[] positions = positions(size);
        double start = (size + x * (1 - bounds.width()) + y * (1 - bounds.height())) * .5;
        if (y == 0 && !shape.rounded()) {
            for (int col = clip.left(); col < clip.right(); col++) {
                int color = sample(start + (col - bounds.left()) * x, positions, current);
                if ((color >>> 24) != 0) canvas.fillRect(col, clip.top(), col + 1, clip.bottom(), color);
            }
            return;
        }
        for (int row = clip.top(); row < clip.bottom(); row++) {
            int left = Math.max(clip.left(), shape.left(row));
            int right = Math.min(clip.right(), shape.right(row));
            if (left >= right) continue;
            double offset = start + (row - bounds.top()) * y;
            int color = sample(offset + (left - bounds.left()) * x, positions, current);
            if (x != 0) {
                for (int col = left + 1; col < right; col++) {
                    int next = sample(offset + (col - bounds.left()) * x, positions, current);
                    if (color == next) continue;
                    if ((color >>> 24) != 0) canvas.fillRect(left, row, col, row + 1, color);
                    left = col;
                    color = next;
                }
            }
            if ((color >>> 24) != 0) canvas.fillRect(left, row, right, row + 1, color);
        }
    }

    private int sample(double offset, double[] positions, int current) {
        int index = 0;
        while (index < positions.length && positions[index] <= offset) index++;
        if (index == 0) return stops.get(0).ink.resolve(current);
        int a = stops.get(index - 1).ink.resolve(current);
        if (index == positions.length) return a;
        int b = stops.get(index).ink.resolve(current);
        if (a == b) return a;
        double t = (offset - positions[index - 1]) / (positions[index] - positions[index - 1]);
        return interpolate(a, b, t);
    }

    static int interpolate(int a, int b, double t) {
        double wa = (a >>> 24) * (1 - t);
        double wb = (b >>> 24) * t;
        double alpha = wa + wb;
        if (alpha < .5) return 0;
        return (int) Math.round(alpha) << 24 | channel(a >>> 16, b >>> 16, wa, wb, alpha) << 16
            | channel(a >>> 8, b >>> 8, wa, wb, alpha) << 8 | channel(a, b, wa, wb, alpha);
    }

    private static int channel(int a, int b, double wa, double wb, double alpha) {
        return (int) Math.round(((a & 255) * wa + (b & 255) * wb) / alpha);
    }
}
