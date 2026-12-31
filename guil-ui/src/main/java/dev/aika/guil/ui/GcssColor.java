package dev.aika.guil.ui;

import java.util.List;
import java.util.Locale;

/** Absolute GCSS sRGB colors. Context-dependent currentColor is resolved by the consuming property. */
final class GcssColor {
    private GcssColor() { }

    static int parse(String value) {
        if (value.startsWith("#")) return hex(value);
        String color = value.toLowerCase(Locale.ROOT);
        if (color.equals("transparent")) return 0;
        int open = color.indexOf('(');
        if (open < 0) return 0xff000000 | named(color);
        if (!color.endsWith(")")) throw new IllegalArgumentException("Unclosed color function: " + value);
        boolean hsl = switch (color.substring(0, open)) {
            case "rgb", "rgba" -> false;
            case "hsl", "hsla" -> true;
            default -> throw new IllegalArgumentException("Unsupported color function: " + value);
        };
        String args = color.substring(open + 1, color.length() - 1);
        boolean legacy = args.indexOf(',') >= 0;
        String first, second, third;
        double alpha = 1;
        if (legacy) {
            String[] channels = args.split(",", -1);
            if (channels.length != 3 && channels.length != 4) throw invalid(value);
            first = channels[0].strip();
            second = channels[1].strip();
            third = channels[2].strip();
            if (channels.length == 4) alpha = component(channels[3].strip(), 1, true);
            // Legacy RGB cannot mix percentages and numbers. Legacy HSL requires percentages.
            boolean percent = hsl || first.endsWith("%");
            if (second.endsWith("%") != percent || third.endsWith("%") != percent) throw invalid(value);
        } else {
            int slash = args.indexOf('/');
            if (slash >= 0) {
                alpha = component(args.substring(slash + 1).strip(), 1, false);
                args = args.substring(0, slash);
            }
            List<String> channels = GcssParser.splitValues(args);
            if (channels.size() != 3) throw invalid(value);
            first = channels.get(0);
            second = channels.get(1);
            third = channels.get(2);
        }
        int result = channel(alpha) << 24;
        if (!hsl) {
            return result | channel(component(first, 255, legacy)) << 16
                | channel(component(second, 255, legacy)) << 8 | channel(component(third, 255, legacy));
        }
        double hue = !legacy && first.equals("none") ? 0 : hue(first);
        double saturation = component(second, 100, legacy);
        double lightness = component(third, 100, legacy);
        double amplitude = saturation * Math.min(lightness, 1 - lightness);
        return result | hslChannel(hue, lightness, amplitude) << 16
            | hslChannel(hue + 8, lightness, amplitude) << 8 | hslChannel(hue + 4, lightness, amplitude);
    }

    private static IllegalArgumentException invalid(String value) {
        return new IllegalArgumentException("Invalid color components: " + value);
    }

    /** Formats packed ARGB in CSS channel order. */
    static String hex(int argb, boolean alpha) {
        int rgba = Integer.rotateLeft(argb, 8);
        StringBuilder text = new StringBuilder(9).append('#');
        for (int shift = 28; shift >= (alpha ? 0 : 8); shift -= 4) {
            text.append("0123456789ABCDEF".charAt((rgba >>> shift) & 15));
        }
        return text.toString();
    }

    private static int hex(String value) {
        int digits = value.length() - 1;
        if (digits != 3 && digits != 4 && digits != 6 && digits != 8) {
            throw new IllegalArgumentException("Expected 3, 4, 6, or 8 hex digits: " + value);
        }
        int rgba = 0;
        for (int i = 1; i <= digits; i++) {
            char c = value.charAt(i);
            int nibble = Character.digit(c, 16);
            if (c > 127 || nibble < 0) throw invalid(value);
            rgba = (rgba << 4) | nibble;
        }
        if (digits == 6) return 0xff000000 | rgba;
        if (digits == 8) return Integer.rotateRight(rgba, 8);
        if (digits == 3) rgba = (rgba << 4) | 0xf;
        // Spread RGBA nibbles into ARGB bytes; multiplying by 0x11 duplicates each digit.
        int argb = (rgba & 0xf) << 24 | (rgba & 0xf000) << 4 | (rgba & 0xf00) | (rgba & 0xf0) >> 4;
        return argb * 0x11;
    }

    private static double component(String token, int scale, boolean legacy) {
        if (!legacy && token.equals("none")) return 0;
        if (token.endsWith("%")) {
            scale = 100;
            token = token.substring(0, token.length() - 1);
        }
        return Math.max(0, Math.min(1, GcssParser.decimal(token) / scale));
    }

    private static int channel(double amount) { return (int) Math.round(amount * 255); }

    private static double hue(String token) {
        double degrees;
        if (token.endsWith("turn")) degrees = (GcssParser.decimal(token.substring(0, token.length() - 4)) % 1) * 360;
        else if (token.endsWith("grad")) degrees = GcssParser.decimal(token.substring(0, token.length() - 4)) * 0.9;
        else if (token.endsWith("rad")) degrees = Math.toDegrees(GcssParser.decimal(token.substring(0, token.length() - 3)) % (2 * Math.PI));
        else if (token.endsWith("deg")) degrees = GcssParser.decimal(token.substring(0, token.length() - 3));
        else degrees = GcssParser.decimal(token);
        return ((degrees % 360 + 360) % 360) / 30;
    }

    // CSS Color 4, HSL to sRGB: three samples on the same twelve-step hue wheel.
    private static int hslChannel(double hue, double lightness, double amplitude) {
        double k = hue % 12;
        return channel(lightness - amplitude * Math.max(-1, Math.min(1, Math.min(k - 3, 9 - k))));
    }

    private static int named(String name) {
        return switch (name) {
            case "aliceblue" -> 0xf0f8ff;
            case "antiquewhite" -> 0xfaebd7;
            case "aqua", "cyan" -> 0x00ffff;
            case "aquamarine" -> 0x7fffd4;
            case "azure" -> 0xf0ffff;
            case "beige" -> 0xf5f5dc;
            case "bisque" -> 0xffe4c4;
            case "black" -> 0x000000;
            case "blanchedalmond" -> 0xffebcd;
            case "blue" -> 0x0000ff;
            case "blueviolet" -> 0x8a2be2;
            case "brown" -> 0xa52a2a;
            case "burlywood" -> 0xdeb887;
            case "cadetblue" -> 0x5f9ea0;
            case "chartreuse" -> 0x7fff00;
            case "chocolate" -> 0xd2691e;
            case "coral" -> 0xff7f50;
            case "cornflowerblue" -> 0x6495ed;
            case "cornsilk" -> 0xfff8dc;
            case "crimson" -> 0xdc143c;
            case "darkblue" -> 0x00008b;
            case "darkcyan" -> 0x008b8b;
            case "darkgoldenrod" -> 0xb8860b;
            case "darkgray", "darkgrey" -> 0xa9a9a9;
            case "darkgreen" -> 0x006400;
            case "darkkhaki" -> 0xbdb76b;
            case "darkmagenta" -> 0x8b008b;
            case "darkolivegreen" -> 0x556b2f;
            case "darkorange" -> 0xff8c00;
            case "darkorchid" -> 0x9932cc;
            case "darkred" -> 0x8b0000;
            case "darksalmon" -> 0xe9967a;
            case "darkseagreen" -> 0x8fbc8f;
            case "darkslateblue" -> 0x483d8b;
            case "darkslategray", "darkslategrey" -> 0x2f4f4f;
            case "darkturquoise" -> 0x00ced1;
            case "darkviolet" -> 0x9400d3;
            case "deeppink" -> 0xff1493;
            case "deepskyblue" -> 0x00bfff;
            case "dimgray", "dimgrey" -> 0x696969;
            case "dodgerblue" -> 0x1e90ff;
            case "firebrick" -> 0xb22222;
            case "floralwhite" -> 0xfffaf0;
            case "forestgreen" -> 0x228b22;
            case "fuchsia", "magenta" -> 0xff00ff;
            case "gainsboro" -> 0xdcdcdc;
            case "ghostwhite" -> 0xf8f8ff;
            case "gold" -> 0xffd700;
            case "goldenrod" -> 0xdaa520;
            case "gray", "grey" -> 0x808080;
            case "green" -> 0x008000;
            case "greenyellow" -> 0xadff2f;
            case "honeydew" -> 0xf0fff0;
            case "hotpink" -> 0xff69b4;
            case "indianred" -> 0xcd5c5c;
            case "indigo" -> 0x4b0082;
            case "ivory" -> 0xfffff0;
            case "khaki" -> 0xf0e68c;
            case "lavender" -> 0xe6e6fa;
            case "lavenderblush" -> 0xfff0f5;
            case "lawngreen" -> 0x7cfc00;
            case "lemonchiffon" -> 0xfffacd;
            case "lightblue" -> 0xadd8e6;
            case "lightcoral" -> 0xf08080;
            case "lightcyan" -> 0xe0ffff;
            case "lightgoldenrodyellow" -> 0xfafad2;
            case "lightgray", "lightgrey" -> 0xd3d3d3;
            case "lightgreen" -> 0x90ee90;
            case "lightpink" -> 0xffb6c1;
            case "lightsalmon" -> 0xffa07a;
            case "lightseagreen" -> 0x20b2aa;
            case "lightskyblue" -> 0x87cefa;
            case "lightslategray", "lightslategrey" -> 0x778899;
            case "lightsteelblue" -> 0xb0c4de;
            case "lightyellow" -> 0xffffe0;
            case "lime" -> 0x00ff00;
            case "limegreen" -> 0x32cd32;
            case "linen" -> 0xfaf0e6;
            case "maroon" -> 0x800000;
            case "mediumaquamarine" -> 0x66cdaa;
            case "mediumblue" -> 0x0000cd;
            case "mediumorchid" -> 0xba55d3;
            case "mediumpurple" -> 0x9370db;
            case "mediumseagreen" -> 0x3cb371;
            case "mediumslateblue" -> 0x7b68ee;
            case "mediumspringgreen" -> 0x00fa9a;
            case "mediumturquoise" -> 0x48d1cc;
            case "mediumvioletred" -> 0xc71585;
            case "midnightblue" -> 0x191970;
            case "mintcream" -> 0xf5fffa;
            case "mistyrose" -> 0xffe4e1;
            case "moccasin" -> 0xffe4b5;
            case "navajowhite" -> 0xffdead;
            case "navy" -> 0x000080;
            case "oldlace" -> 0xfdf5e6;
            case "olive" -> 0x808000;
            case "olivedrab" -> 0x6b8e23;
            case "orange" -> 0xffa500;
            case "orangered" -> 0xff4500;
            case "orchid" -> 0xda70d6;
            case "palegoldenrod" -> 0xeee8aa;
            case "palegreen" -> 0x98fb98;
            case "paleturquoise" -> 0xafeeee;
            case "palevioletred" -> 0xdb7093;
            case "papayawhip" -> 0xffefd5;
            case "peachpuff" -> 0xffdab9;
            case "peru" -> 0xcd853f;
            case "pink" -> 0xffc0cb;
            case "plum" -> 0xdda0dd;
            case "powderblue" -> 0xb0e0e6;
            case "purple" -> 0x800080;
            case "rebeccapurple" -> 0x663399;
            case "red" -> 0xff0000;
            case "rosybrown" -> 0xbc8f8f;
            case "royalblue" -> 0x4169e1;
            case "saddlebrown" -> 0x8b4513;
            case "salmon" -> 0xfa8072;
            case "sandybrown" -> 0xf4a460;
            case "seagreen" -> 0x2e8b57;
            case "seashell" -> 0xfff5ee;
            case "sienna" -> 0xa0522d;
            case "silver" -> 0xc0c0c0;
            case "skyblue" -> 0x87ceeb;
            case "slateblue" -> 0x6a5acd;
            case "slategray", "slategrey" -> 0x708090;
            case "snow" -> 0xfffafa;
            case "springgreen" -> 0x00ff7f;
            case "steelblue" -> 0x4682b4;
            case "tan" -> 0xd2b48c;
            case "teal" -> 0x008080;
            case "thistle" -> 0xd8bfd8;
            case "tomato" -> 0xff6347;
            case "turquoise" -> 0x40e0d0;
            case "violet" -> 0xee82ee;
            case "wheat" -> 0xf5deb3;
            case "white" -> 0xffffff;
            case "whitesmoke" -> 0xf5f5f5;
            case "yellow" -> 0xffff00;
            case "yellowgreen" -> 0x9acd32;
            default -> throw new IllegalArgumentException("Unknown GCSS color: " + name);
        };
    }
}
