package dev.aika.guil.ui;

import java.util.List;
import java.util.Locale;

/** Dispatch for property families shared by validation and computed values. */
final class GcssFeatures {
    private GcssFeatures() { }

    static boolean supports(String name) {
        return switch (name) {
            case "cursor", "visibility", "pointer-events", "z-index" -> true;
            default -> GcssLayout.supports(name) || GcssBox.supports(name)
                || GcssTypography.supports(name) || GcssEffects.supports(name);
        };
    }

    static List<String> longhands(String name) {
        if (GcssLayout.supports(name)) return GcssLayout.longhands(name);
        if (GcssBox.supports(name)) return GcssBox.longhands(name);
        if (GcssTypography.supports(name)) return GcssTypography.longhands(name);
        if (GcssEffects.supports(name)) return GcssEffects.longhands(name);
        return null;
    }

    static void decode(String name, String value, UiStyle.Builder builder) {
        if (GcssLayout.supports(name)) GcssLayout.decode(name, value, builder);
        else if (GcssBox.supports(name)) GcssBox.decode(name, value, builder);
        else if (GcssTypography.supports(name)) GcssTypography.decode(name, value, builder);
        else if (GcssEffects.supports(name)) GcssEffects.decode(name, value, builder);
        else {
            String keyword = value.toLowerCase(Locale.ROOT);
            Object decoded = switch (name) {
                case "cursor" -> switch (keyword) {
                    case "auto" -> null;
                    case "default" -> CursorShape.DEFAULT;
                    case "pointer" -> CursorShape.POINTER;
                    case "text" -> CursorShape.TEXT;
                    case "grab" -> CursorShape.GRAB;
                    case "grabbing" -> CursorShape.GRABBING;
                    case "ew-resize", "col-resize", "e-resize", "w-resize" -> CursorShape.RESIZE_EW;
                    case "ns-resize", "row-resize", "n-resize", "s-resize" -> CursorShape.RESIZE_NS;
                    case "not-allowed", "no-drop" -> CursorShape.DISABLED;
                    default -> throw new IllegalArgumentException("Unsupported cursor: " + value);
                };
                case "visibility" -> option(keyword, "visible", "hidden");
                case "pointer-events" -> option(keyword, "auto", "none");
                case "z-index" -> keyword.equals("auto") ? null : Integer.valueOf(keyword);
                default -> throw new IllegalArgumentException("Unknown GCSS property: " + name);
            };
            builder.property(name, decoded);
        }
    }

    private static String option(String value, String a, String b) {
        if (a.equals(value) || b.equals(value)) return value;
        throw new IllegalArgumentException("Expected " + a + " or " + b);
    }
}
