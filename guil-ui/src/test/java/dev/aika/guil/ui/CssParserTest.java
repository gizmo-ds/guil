package dev.aika.guil.ui;

import dev.aika.guil.Align;
import dev.aika.guil.FlexWrap;
import dev.aika.guil.GridTemplate;
import dev.aika.guil.Length;
import dev.aika.guil.Position;
import dev.aika.guil.Track;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CssParserTest {
    @Test
    void parsesLinearCalcInBoxSizesShorthandsAndTrackLimits() {
        UiStyle.Builder builder = UiStyle.builder();
        new CssParser().parseDeclarations("width: fit-content(calc(50% - 10px)); padding: calc(5px + 10%) 2px;"
            + "grid-template-columns: fit-content(100px) fit-content(calc(10% + 5px)) 1fr").accept(builder);
        var style = builder.build().layoutStyle();

        assertEquals(Length.fitContent(Length.calc(-10, 50)), style.width());
        assertEquals(Length.calc(5, 10), style.paddingTop());
        assertEquals(Length.px(2), style.paddingLeft());
        assertEquals(GridTemplate.of(GridTemplate.track(Track.fitContent(Length.px(100))),
            GridTemplate.track(Track.fitContent(Length.calc(5, 10))), GridTemplate.track(Track.fr(1))),
            style.columnTemplate());
        assertThrows(IllegalArgumentException.class, () -> CssParser.parseLength("calc(10% * 5px)"));
    }

    @Test
    void parsesFixedPositionAndExplicitUnsafeAlignment() {
        UiStyle.Builder builder = UiStyle.builder();
        new CssParser().parseDeclarations("position: fixed; justify-self: unsafe end").accept(builder);
        var style = builder.build().layoutStyle();

        assertEquals(Position.FIXED, style.position());
        assertEquals(Align.UNSAFE_END, style.justifySelf());
    }

    @Test
    void parsesBoxSizingKeywordsAndContentFlexBasis() {
        CssParser parser = new CssParser();
        UiStyle.Builder builder = UiStyle.builder();
        parser.parseDeclarations("width: fit-content(30%); height: stretch; flex-basis: content").accept(builder);
        var style = builder.build().layoutStyle();

        assertEquals(Length.fitContent(Length.percent(30)), style.width());
        assertEquals(Length.stretch(), style.height());
        assertEquals(Length.content(), style.flexBasis());
        assertEquals(Length.minContent(), CssParser.parseLength("min-content"));
        assertEquals("fit-content(0.0%)", CssParser.parseLength("fit-content(0%)").toString());
        assertThrows(IllegalArgumentException.class, () -> parser.parseDeclarations("width: content"));
        assertThrows(IllegalArgumentException.class, () -> parser.parseDeclarations("margin: min-content"));
    }

    @Test
    void parsesBalancedFlexWrappingAndLineCount() {
        CssParser parser = new CssParser();
        UiStyle.Builder builder = UiStyle.builder();
        parser.parseDeclarations("flex-wrap: balance wrap-reverse; flex-line-count: 3").accept(builder);

        assertEquals(FlexWrap.BALANCE_REVERSE, builder.build().layoutStyle().flexWrap());
        assertEquals(3, builder.build().layoutStyle().flexLineCount());
        assertThrows(IllegalArgumentException.class, () -> parser.parseDeclarations("flex-line-count: 0"));
    }

    @Test
    void inlineDeclarationsApplyLayoutAndVisualStylesToAComponent() {
        CssParser parser = new CssParser();
        UiNode component = Ui.row().style(parser.parseDeclarations("width: 80px; height: 10px; gap: 2px 4px;"
            + " padding: 1px 3px; color: #abc; background-color: #11223344;"));

        assertEquals(Length.px(80), component.style().layoutStyle().width());
        assertEquals(Length.px(10), component.style().layoutStyle().height());
        assertEquals(Length.px(4), component.style().layoutStyle().gapX());
        assertEquals(Length.px(2), component.style().layoutStyle().gapY());
        assertEquals(Length.px(3), component.style().layoutStyle().paddingLeft());
        assertEquals(0xffaabbcc, component.style().textColor());
        assertEquals(0x44112233, component.style().backgroundColor());

        component.layout.computeLayout(100, 40);
        assertEquals(80, component.layoutSnapshot().width());
        assertEquals(10, component.layoutSnapshot().height());
    }

    @Test
    void registeredCustomPropertiesCanBeReadByComponentRenderingCode() {
        CssParser parser = new CssParser().register("fill-color", CssParser::parseColor);
        UiNode healthBar = Ui.custom().style(parser.parseDeclarations("fill-color: #d44;"));

        Integer fill = healthBar.style().property("fill-color", Integer.class);
        assertEquals(0xffdd4444, fill);

        UiStyle copy = healthBar.style().toBuilder().build();
        assertEquals(fill, copy.property("fill-color", Integer.class));
    }

    @Test
    void customPropertiesCanUseTypedStyleSetters() {
        CssParser parser = new CssParser().register("progress", Float::parseFloat,
            (style, progress) -> style.property("progress", Math.max(0f, Math.min(1f, progress))));
        UiStyle.Builder builder = UiStyle.builder();
        parser.parseDeclarations("progress: 1.5").accept(builder);

        assertEquals(1f, builder.build().property("progress", Float.class));
    }

    @Test
    void parsesInlineColorFormatsAndTransparent() {
        assertEquals(0xffaabbcc, CssParser.parseColor("#abc"));
        assertEquals(0x44112233, CssParser.parseColor("#1234"));
        assertEquals(0xff112233, CssParser.parseColor("#112233"));
        assertEquals(0x44112233, CssParser.parseColor("#11223344"));
        assertEquals(0, CssParser.parseColor("transparent"));
    }

    @Test
    void commentsAndQuotedSemicolonsDoNotBreakCustomValues() {
        CssParser parser = new CssParser().register("label", value -> value);
        UiStyle.Builder builder = UiStyle.builder();
        parser.parseDeclarations("/* lead */ label: \"one;two\"; /* trailing */").accept(builder);

        assertEquals("\"one;two\"", builder.build().property("label", String.class));
    }

    @Test
    void reportsUnknownPropertiesAndInvalidValuesWithLineAndColumn() {
        IllegalArgumentException unknown = assertThrows(IllegalArgumentException.class,
            () -> new CssParser().parseDeclarations("\nunknown-color: #fff;"));
        assertTrue(unknown.getMessage().contains("Unknown CSS property 'unknown-color'"));
        assertTrue(unknown.getMessage().contains("line 2, column 1"), unknown.getMessage());

        IllegalArgumentException invalid = assertThrows(IllegalArgumentException.class,
            () -> new CssParser().parseDeclarations("width: 4em;"));
        assertTrue(invalid.getMessage().contains("Invalid value for 'width'"));
        assertTrue(invalid.getMessage().contains("line 1, column 1"), invalid.getMessage());
    }

    @Test
    void rejectsInvalidCustomPropertyRegistrations() {
        assertThrows(IllegalArgumentException.class, () -> new CssParser().register("not a property", String::strip));
        assertThrows(NullPointerException.class, () -> new CssParser().register("value", null));
    }

    @Test
    void customValuesAreStoredInTheStyleSnapshot() {
        CssParser parser = new CssParser().register("opaque-color", value -> value);
        UiStyle.Builder builder = UiStyle.builder();
        parser.parseDeclarations("opaque-color: #123;").accept(builder);
        UiStyle style = builder.build();
        builder.property("opaque-color", "#456");

        assertEquals("#123", style.property("opaque-color", String.class));
        assertThrows(ClassCastException.class, () -> style.property("opaque-color", Integer.class));
    }
}
