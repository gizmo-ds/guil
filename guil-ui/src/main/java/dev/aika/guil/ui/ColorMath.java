package dev.aika.guil.ui;

/** HSV in degrees and unit fractions, with independent 8-bit alpha. */
final class ColorMath {
    private ColorMath() { }

    static int argb(double hue, double saturation, double brightness, int alpha) {
        double sector = hue / 60;
        return alpha << 24 | channel(sector + 5, saturation, brightness) << 16
            | channel(sector + 3, saturation, brightness) << 8 | channel(sector + 1, saturation, brightness);
    }

    // Each channel follows the same six-sector hue wheel, offset by two sectors.
    private static int channel(double sector, double saturation, double brightness) {
        double k = sector % 6;
        double amount = Math.max(0, Math.min(1, Math.min(k, 4 - k)));
        return (int) Math.round(255 * brightness * (1 - saturation * amount));
    }

    static double hue(int argb, double fallback) {
        int r = argb >> 16 & 255;
        int g = argb >> 8 & 255;
        int b = argb & 255;
        int max = Math.max(r, Math.max(g, b));
        double range = max - Math.min(r, Math.min(g, b));
        if (range == 0) return fallback;
        double sector = max == r ? (g - b) / range : max == g ? 2 + (b - r) / range : 4 + (r - g) / range;
        return 60 * (sector < 0 ? sector + 6 : sector);
    }

    static double saturation(int argb, double fallback) {
        int r = argb >> 16 & 255;
        int g = argb >> 8 & 255;
        int b = argb & 255;
        int max = Math.max(r, Math.max(g, b));
        return max == 0 ? fallback : (max - Math.min(r, Math.min(g, b))) / (double) max;
    }

    static double brightness(int argb) {
        return Math.max(argb >> 16 & 255, Math.max(argb >> 8 & 255, argb & 255)) / 255.0;
    }

    static void checker(PaintCanvas canvas, UiRect bounds) {
        if (bounds.isEmpty()) return;
        canvas.fillRect(bounds.left(), bounds.top(), bounds.right(), bounds.bottom(), 0xffeeeeee);
        int tile = 4;
        for (int y = 0; y < bounds.height(); y += tile) {
            int top = bounds.top() + y;
            for (int x = (y / tile % 2) * tile; x < bounds.width(); x += 2 * tile) {
                int left = bounds.left() + x;
                canvas.fillRect(left, top, Math.min(left + tile, bounds.right()), Math.min(top + tile, bounds.bottom()),
                    0xffaaaaaa);
            }
        }
    }
}
