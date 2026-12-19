package dev.aika.guil.markdown;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MarkdownThemeTest {
    @Test
    void derivedThemeChangesOnlyTheRequestedStyle() {
        var original = MarkdownTheme.builder().blockGap(0).headingScale(1.5f).headingColor(0xFFABCDEF)
            .linkColor(0xFF112233).codeColor(0xFF445566).codeBackground(0xFF778899).quoteBarColor(0xFFAABBCC)
            .headingGap(2, 7).tableCellPadding(3, 8)
            .tableBorderColor(0xFF123456).tableHeaderBackground(0xFF654321).tableCellMaxWidth(180).build();
        var builder = original.toBuilder();
        var copy = builder.linkColor(0xFF00AAFF).build();
        builder.linkColor(0);

        assertEquals(0xFF112233, original.linkColor());
        assertEquals(0xFF00AAFF, copy.linkColor());
        assertEquals(original.blockGap(), copy.blockGap());
        assertEquals(original.headingScale(), copy.headingScale());
        assertEquals(original.headingGap(2), copy.headingGap(2));
        assertEquals(original.tableCellPaddingX(), copy.tableCellPaddingX());
        assertEquals(original.tableCellPaddingY(), copy.tableCellPaddingY());
        assertEquals(original.headingColor(), copy.headingColor());
        assertEquals(original.codeColor(), copy.codeColor());
        assertEquals(original.codeBackground(), copy.codeBackground());
        assertEquals(original.quoteBarColor(), copy.quoteBarColor());
        assertEquals(original.tableBorderColor(), copy.tableBorderColor());
        assertEquals(original.tableHeaderBackground(), copy.tableHeaderBackground());
        assertEquals(original.tableCellMaxWidth(), copy.tableCellMaxWidth());

        var cleared = copy.toBuilder().headingColor(null).linkColor(null).codeColor(null).codeBackground(null)
            .quoteBarColor(null).tableBorderColor(null).tableHeaderBackground(null).tableCellMaxWidth(null).build();
        assertNull(cleared.headingColor());
        assertNull(cleared.linkColor());
        assertNull(cleared.codeColor());
        assertNull(cleared.codeBackground());
        assertNull(cleared.quoteBarColor());
        assertNull(cleared.tableBorderColor());
        assertNull(cleared.tableHeaderBackground());
        assertNull(cleared.tableCellMaxWidth());
        assertEquals(8, cleared.tableCellPaddingX());
        assertEquals(180f, copy.tableCellMaxWidth());
    }

    @Test
    void listMarkersSurviveThemeCopiesAndBuilderReuse() {
        var builder = MarkdownTheme.builder().bulletMarker("-").taskMarkers("□", "■");
        var copy = builder.build().toBuilder().blockGap(1).build();
        builder.bulletMarker("+").taskMarkers("[ ]", "[x]");
        assertEquals("-", copy.bulletMarker());
        assertEquals("□", copy.taskMarker(false));
        assertEquals("■", copy.taskMarker(true));
        assertThrows(NullPointerException.class, builder.bulletMarker(null)::build);
        assertThrows(NullPointerException.class, builder.bulletMarker("-").taskMarkers(null, "x")::build);
        assertThrows(NullPointerException.class, builder.taskMarkers("o", null)::build);
    }

    @Test
    void tableDefaultsAreIndependentOfQuoteAndCodeStyles() {
        var theme = MarkdownTheme.builder().quoteBarColor(0xFFFF0000).codeBackground(0xFF0000FF).build();
        assertNull(theme.tableBorderColor());
        assertNull(theme.tableHeaderBackground());
        assertNull(theme.tableCellMaxWidth());
        for (float width : new float[]{0, -1, Float.NaN, Float.POSITIVE_INFINITY}) {
            assertThrows(IllegalArgumentException.class, () -> theme.toBuilder().tableCellMaxWidth(width).build());
        }
    }

    @Test
    void levelOverridesAreIndependentOfLinearPresetAndBuilderReuse() {
        var original = MarkdownTheme.builder().headingScale(2).build();
        assertEquals(1.8f, original.headingScale(2));
        assertEquals(1.2f, original.headingScale(5));
        var builder = original.toBuilder().headingScale(2, 2).headingScale(6, 2);
        var custom = builder.build();
        var reset = builder.headingScale(1).build();
        assertEquals(1.8f, original.headingScale(2));
        assertEquals(2, custom.headingScale(2));
        assertEquals(1.6f, custom.headingScale(3));
        assertEquals(2, custom.headingScale(6));
        assertEquals(1, reset.headingScale(2));
        assertEquals(1, reset.headingScale(6));
    }

    @Test
    void themeValidatesSpacingAndScaleAtBuildTime() {
        assertThrows(IllegalArgumentException.class, MarkdownTheme.builder().headingGap(1, -1)::build);
        assertThrows(IllegalArgumentException.class, MarkdownTheme.builder().tableCellPadding(Float.NaN, 0)::build);
        assertThrows(IllegalArgumentException.class, MarkdownTheme.builder().tableCellPadding(0, -1)::build);
        var builder = MarkdownTheme.builder().blockGap(-1);
        assertThrows(IllegalArgumentException.class, builder::build);
        assertThrows(IllegalArgumentException.class, builder.blockGap(Float.NaN)::build);
        assertThrows(IllegalArgumentException.class, builder.blockGap(0).headingScale(0.5f)::build);
        assertThrows(IllegalArgumentException.class, builder.headingScale(Float.POSITIVE_INFINITY)::build);
        assertThrows(IllegalArgumentException.class, builder.headingScale(1).headingScale(3, Float.NaN)::build);
        assertThrows(IllegalArgumentException.class, builder.headingScale(3, 0.5f)::build);
        assertThrows(IllegalArgumentException.class, () -> builder.headingScale(0, 2));
        assertThrows(IllegalArgumentException.class, () -> MarkdownTheme.DEFAULT.headingScale(7));
    }
}
