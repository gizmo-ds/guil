package dev.aika.guil.internal;

import dev.aika.guil.AvailableSpace;
import dev.aika.guil.Contain;
import dev.aika.guil.Edges;
import dev.aika.guil.Length;
import dev.aika.guil.Overflow;
import dev.aika.guil.Size;

/**
 * Numerical, resolution, rounding, and content-size helpers matching Taffy v0.12.2 semantics.
 */
public final class FloatMath {

    private FloatMath() {
    }

    public static boolean isDefined(float value) {
        return !Float.isNaN(value);
    }

    public static float round(float value) {
        return (float) Math.floor(value + 0.5f);
    }

    public static float f32Max(float a, float b) {
        if (Float.isNaN(a)) return b;
        if (Float.isNaN(b)) return a;
        return Math.max(a, b);
    }

    public static float f32Min(float a, float b) {
        if (Float.isNaN(a)) return b;
        if (Float.isNaN(b)) return a;
        return Math.min(a, b);
    }

    public static float or(float primary, float fallback) {
        return Float.isNaN(primary) ? fallback : primary;
    }

    public static float maybeMin(float lhs, float rhs) {
        if (Float.isNaN(lhs)) return Float.NaN;
        if (Float.isNaN(rhs)) return lhs;
        return Math.min(lhs, rhs);
    }

    public static float maybeMax(float lhs, float rhs) {
        if (Float.isNaN(lhs)) return Float.NaN;
        if (Float.isNaN(rhs)) return lhs;
        return Math.max(lhs, rhs);
    }

    public static float maybeClamp(float base, float min, float max) {
        if (Float.isNaN(base)) return Float.NaN;
        float v = base;
        if (!Float.isNaN(max)) v = Math.min(v, max);
        if (!Float.isNaN(min)) v = Math.max(v, min);
        return v;
    }

    public static float maybeAdd(float lhs, float rhs) {
        if (Float.isNaN(lhs)) return Float.NaN;
        if (Float.isNaN(rhs)) return lhs;
        return lhs + rhs;
    }

    public static float maybeSub(float lhs, float rhs) {
        if (Float.isNaN(lhs)) return Float.NaN;
        if (Float.isNaN(rhs)) return lhs;
        return lhs - rhs;
    }

    public static float maybeResolve(Length len, float context) {
        Length.Kind k = len.kind();
        if (k == Length.Kind.PX) return len.pixels();
        if (k == Length.Kind.AUTO) return Float.NaN;
        if (Float.isNaN(context)) return Float.NaN;
        if (k == Length.Kind.PERCENT) return context * (len.percent() / 100.0f);
        if (k == Length.Kind.CALC) return len.pixels() + context * (len.percent() / 100.0f);
        return Float.NaN;
    }

    public static float resolveOrZero(Length len, float context) {
        float v = maybeResolve(len, or(context, 0.0f));
        return Float.isNaN(v) ? 0.0f : v;
    }

    public static Edges resolveEdgesOrZero(
        Length top,
        Length right,
        Length bottom,
        Length left,
        float context
    ) {
        if (top == Length.ZERO && right == Length.ZERO && bottom == Length.ZERO && left == Length.ZERO) {
            return Edges.ZERO;
        }
        return new Edges(
            resolveOrZero(top, context),
            resolveOrZero(right, context),
            resolveOrZero(bottom, context),
            resolveOrZero(left, context)
        );
    }

    public static float applyAspectRatioWidth(float width, float height, float aspectRatio) {
        if (!Float.isNaN(aspectRatio) && Float.isNaN(width) && !Float.isNaN(height)) {
            return height * aspectRatio;
        }
        return width;
    }

    public static float applyAspectRatioHeight(float width, float height, float aspectRatio) {
        if (!Float.isNaN(aspectRatio) && !Float.isNaN(width) && Float.isNaN(height)) {
            return width / aspectRatio;
        }
        return height;
    }

    public static float arAddW(float rawW, float rawH, float ar, float adjW) {
        return maybeAdd(applyAspectRatioWidth(rawW, rawH, ar), adjW);
    }

    public static float arAddH(float rawW, float rawH, float ar, float adjH) {
        return maybeAdd(applyAspectRatioHeight(rawW, rawH, ar), adjH);
    }

    public static float intoOption(AvailableSpace avs) {
        return avs instanceof AvailableSpace.Definite d ? d.value() : Float.NaN;
    }

    public static AvailableSpace fromOption(float opt, AvailableSpace fallback) {
        return Float.isNaN(opt) ? fallback : AvailableSpace.available(opt);
    }

    public static AvailableSpace maybeSet(AvailableSpace avs, float opt) {
        return Float.isNaN(opt) ? avs : AvailableSpace.available(opt);
    }

    public static AvailableSpace maybeMin(AvailableSpace avs, float rhs) {
        if (Float.isNaN(rhs)) return avs;
        return avs instanceof AvailableSpace.Definite d
            ? AvailableSpace.available(Math.min(d.value(), rhs))
            : AvailableSpace.available(rhs);
    }

    public static AvailableSpace maybeMax(AvailableSpace avs, float rhs) {
        if (Float.isNaN(rhs)) return avs;
        return avs instanceof AvailableSpace.Definite d
            ? AvailableSpace.available(Math.max(d.value(), rhs))
            : avs;
    }

    public static AvailableSpace maybeAdd(AvailableSpace avs, float rhs) {
        if (Float.isNaN(rhs)) return avs;
        return avs instanceof AvailableSpace.Definite d
            ? AvailableSpace.available(d.value() + rhs)
            : avs;
    }

    public static AvailableSpace maybeSub(AvailableSpace avs, float rhs) {
        if (Float.isNaN(rhs)) return avs;
        return avs instanceof AvailableSpace.Definite d
            ? AvailableSpace.available(d.value() - rhs)
            : avs;
    }

    public static AvailableSpace maybeClamp(AvailableSpace avs, float min, float max) {
        if (avs instanceof AvailableSpace.Definite d) {
            return AvailableSpace.available(maybeClamp(d.value(), min, max));
        }
        return avs;
    }

    public static boolean isScrollContainer(Overflow overflow) {
        return overflow == Overflow.HIDDEN || overflow == Overflow.SCROLL;
    }

    public static float automaticMinSize(Overflow overflow) {
        return isScrollContainer(overflow) ? 0.0f : Float.NaN;
    }

    public static Size computeContentSizeContribution(
        float locX,
        float locY,
        float sizeW,
        float sizeH,
        float contentW,
        float contentH,
        MutableStyle style
    ) {
        boolean propagate = style.contain == Contain.NONE;
        float contribW = propagate && style.overflowX == Overflow.VISIBLE ? f32Max(sizeW, contentW) : sizeW;
        float contribH = propagate && style.overflowY == Overflow.VISIBLE ? f32Max(sizeH, contentH) : sizeH;
        if (contribW > 0.0f && contribH > 0.0f) {
            return new Size(
                f32Max(locX + contribW, 0.0f) - f32Min(locX, 0.0f),
                f32Max(locY + contribH, 0.0f) - f32Min(locY, 0.0f)
            );
        }
        return Size.ZERO;
    }
}
