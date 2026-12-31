package dev.aika.guil.ui;

import dev.aika.guil.Align;
import dev.aika.guil.FlexWrap;
import dev.aika.guil.GridTemplate;
import dev.aika.guil.Length;
import dev.aika.guil.Position;
import dev.aika.guil.Size;
import dev.aika.guil.TextAlign;
import dev.aika.guil.Track;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GcssParserTest {
    private static UiRuntime mount(UiNode root) {
        return new UiRuntime(scope -> root, () -> text -> Size.ZERO, 100, 40);
    }

    private static UiStyle inline(String gcss) {
        UiNode node = Ui.row().style(gcss);
        try (UiRuntime runtime = mount(Ui.column(node))) {
            runtime.layout();
            return node.style();
        }
    }

    @Test
    void parsesLinearCalcInBoxSizesShorthandsAndTrackLimits() {
        var style = inline("width: fit-content(calc(50% - 10px)); padding: calc(5px + 10%) 2px;"
            + "grid-template-columns: fit-content(100px) fit-content(calc(10% + 5px)) 1fr").layoutStyle();

        assertEquals(Length.fitContent(Length.calc(-10, 50)), style.width());
        assertEquals(Length.calc(5, 10), style.paddingTop());
        assertEquals(Length.px(2), style.paddingLeft());
        assertEquals(GridTemplate.of(GridTemplate.track(Track.fitContent(Length.px(100))),
            GridTemplate.track(Track.fitContent(Length.calc(5, 10))), GridTemplate.track(Track.fr(1))),
            style.columnTemplate());
        assertThrows(IllegalArgumentException.class, () -> GcssParser.parseLength("calc(10% * 5px)"));
    }

    @Test
    void parsesFixedPositionAndExplicitUnsafeAlignment() {
        var style = inline("position: fixed; justify-self: unsafe end").layoutStyle();
        assertEquals(Position.FIXED, style.position());
        assertEquals(Align.UNSAFE_END, style.justifySelf());
    }

    @Test
    void parsesBoxSizingKeywordsAndContentFlexBasis() {
        var style = inline("width: fit-content(30%); height: stretch; flex-basis: content").layoutStyle();
        assertEquals(Length.fitContent(Length.percent(30)), style.width());
        assertEquals(Length.stretch(), style.height());
        assertEquals(Length.content(), style.flexBasis());
        assertEquals(Length.minContent(), GcssParser.parseLength("min-content"));
        assertEquals("fit-content(0.0%)", GcssParser.parseLength("fit-content(0%)").toString());
        GcssParser parser = new GcssParser().strict(true);
        assertThrows(IllegalArgumentException.class, () -> parser.parseDeclarations("width: content"));
        assertThrows(IllegalArgumentException.class, () -> parser.parseDeclarations("margin: min-content"));
    }

    @Test
    void parsesBalancedFlexWrappingAndLineCount() {
        var style = inline("flex-wrap: balance wrap-reverse; flex-line-count: 3").layoutStyle();
        assertEquals(FlexWrap.BALANCE_REVERSE, style.flexWrap());
        assertEquals(3, style.flexLineCount());
        assertThrows(IllegalArgumentException.class, () -> new GcssParser().strict(true).parseDeclarations("flex-line-count: 0"));
    }

    @Test
    void inlineDeclarationsApplyLayoutAndVisualStylesToAComponent() {
        UiNode component = Ui.row().style("width: 80px; height: 10px; gap: 2px 4px;"
            + "padding: 1px 3px; color: #abc; background-color: #11223344;");
        try (UiRuntime runtime = mount(Ui.column(component))) {
            runtime.layout();
            assertEquals(Length.px(80), component.style().layoutStyle().width());
            assertEquals(Length.px(10), component.style().layoutStyle().height());
            assertEquals(Length.px(4), component.style().layoutStyle().gapX());
            assertEquals(Length.px(2), component.style().layoutStyle().gapY());
            assertEquals(Length.px(3), component.style().layoutStyle().paddingLeft());
            assertEquals(0xffaabbcc, component.style().textColor());
            assertEquals(0x44112233, component.style().backgroundColor());
            assertEquals(80, component.layoutSnapshot().width());
            assertEquals(10, component.layoutSnapshot().height());
        }
    }

    @Test
    void shorthandsAndLonghandsKeepTheirOwnPriorities() {
        var computed = inline("border-left-width: 1px !important; border-width: 2px 3px 4px; border-right-width: 5px;"
            + "aspect-ratio: 16 / 9; scrollbar-width: 6px; text-align: center; text-align: -webkit-right !important");
        var style = computed.layoutStyle();
        assertEquals(Length.px(1), style.borderLeft());
        assertEquals(Length.px(2), style.borderTop());
        assertEquals(Length.px(4), style.borderBottom());
        assertEquals(Length.px(5), style.borderRight());
        assertEquals(16f / 9, style.aspectRatio().orElseThrow());
        assertEquals(6, style.scrollbarWidth());
        assertEquals(TextAlign.AUTO, style.textAlign());
        assertEquals(TextHorizontalAlign.CENTER, computed.property("text-align", TextHorizontalAlign.class));
    }

    @Test
    void removedTextSyntaxIsDiagnosedAndSkippedOrRejectedInStrictMode() {
        var diagnostics = new ArrayList<GcssDiagnostic>();
        var parser = new GcssParser().onDiagnostic(diagnostics::add);
        var strict = new GcssParser().strict(true);
        for (String declaration : List.of("font: italic bold 20px/1.5 Wide", "font: inherit",
            "font-size: xx-small", "font-size: x-small", "font-size: small", "font-size: medium", "font-size: large",
            "font-size: x-large", "font-size: xx-large", "font-size: xxx-large", "font-size: larger", "font-size: smaller",
            "text-align: -webkit-left", "text-align: -webkit-center", "text-align: -webkit-right",
            "text-shadow: 0 0 0", "text-shadow: 1px 2px 3px red", "text-shadow: red 0 0 2px",
            "text-shadow: 1px 2px, 3px 4px", "text-shadow: 1px red 2px",
            "text-decoration-style: zigzag", "text-decoration-style: solid dashed", "text-decoration-line: overline wavy",
            "text-decoration-line: none overline", "text-decoration: overline overline", "text-decoration: underline zigzag",
            "text-decoration: double dotted overline", "text-decoration: solid solid underline", "text-decoration: none underline")) {
            diagnostics.clear();
            var kept = parser.parseDeclarations("font-size: 12px; " + declaration + " !important; color: red");
            assertEquals(List.of("font-size", "color"), kept.stream().map(GcssDeclaration::name).toList(), declaration);
            assertEquals(1, diagnostics.size(), declaration);
            assertThrows(IllegalArgumentException.class, () -> strict.parseDeclarations(declaration), declaration);
        }
    }

    @Test
    void independentTextPropertiesKeepRelativeLengthsAndAliases() {
        var style = inline("font-size: calc(1em + 4px); font-weight: bolder; text-shadow: rgb(1, 2, 3) -0.5em 0;"
            + "text-decoration: underline solid from-font; text-decoration-color: blue");
        assertEquals(20f, style.property("font-size", Float.class));
        assertEquals(700, style.property("font-weight", Integer.class));
        assertEquals(new GcssTypography.Shadow(-10, 0, 0xff010203), style.property("text-shadow", GcssTypography.Shadow.class));
        assertEquals(1f, style.property("text-decoration-thickness", Float.class));
        assertEquals(0xff0000ff, style.property("text-decoration-color", Integer.class));
        assertEquals("solid", style.property("text-decoration-style", String.class));
        var other = inline("font-weight: lighter; text-decoration-line: none; text-decoration-thickness: auto");
        assertEquals(300, other.property("font-weight", Integer.class));
        assertEquals(0, other.property("text-decoration-line", Integer.class));
        assertEquals(1f, other.property("text-decoration-thickness", Float.class));
    }

    @Test
    void parsesDecorationStylesInShorthandAndLonghands() {
        for (String pattern : List.of("solid", "double", "dotted", "dashed", "wavy")) {
            var shorthand = inline("text-decoration: underline overline " + pattern);
            assertEquals(5, shorthand.property("text-decoration-line", Integer.class));
            assertEquals(pattern, shorthand.property("text-decoration-style", String.class));
            var longhands = inline("text-decoration-line: overline; text-decoration-style: " + pattern);
            assertEquals(4, longhands.property("text-decoration-line", Integer.class));
            assertEquals(pattern, longhands.property("text-decoration-style", String.class));
        }
    }

    @Test
    void decorationIsInheritedUnlessResetByShorthand() {
        UiNode child = Ui.custom();
        UiNode reset = Ui.custom().style("text-decoration: none");
        try (UiRuntime runtime = mount(Ui.column(child, reset).style("text-decoration: overline wavy"))) {
            runtime.layout();
            assertEquals(4, child.style().property("text-decoration-line", Integer.class));
            assertEquals("wavy", child.style().property("text-decoration-style", String.class));
            assertEquals(0, reset.style().property("text-decoration-line", Integer.class));
            assertEquals("solid", reset.style().property("text-decoration-style", String.class));
        }
    }

    @Test
    void typedPropertiesInheritAndResetIndependentlyOfThePresenceOfAMatchingRule() {
        GcssProperty<Integer> fill = GcssProperty.builder("Fill-Color", GcssParser::parseColor)
            .initial(0xff000000).inherited(true).build();
        var sheet = new GcssParser().register(fill).parse("""
            .parent { --red: #d44; fill-color: var(--red) }
            .reset { fill-color: initial }
            .unset { fill-color: unset }
            """);
        UiNode child = Ui.custom();
        UiNode reset = Ui.custom().addClass("reset");
        UiNode unset = Ui.custom().addClass("unset");
        UiNode root = Ui.column(child, reset, unset).addClass("parent").styleSheet(sheet);
        try (UiRuntime runtime = mount(root)) {
            runtime.layout();
            assertEquals(0xffdd4444, child.style().property("fill-color", Integer.class));
            assertEquals(0xff000000, reset.style().property("fill-color", Integer.class));
            assertEquals(0xffdd4444, unset.style().property("fill-color", Integer.class));
            assertEquals(0xffdd4444, child.style().toBuilder().build().property("fill-color", Integer.class));
        }
    }

    @Test
    void customDecodersCanNormalizeValuesWithoutMutatingOtherProperties() {
        var progress = GcssProperty.builder("progress", value -> Math.max(0f, Math.min(1f, Float.parseFloat(value))))
            .initial(0f).affects(GcssProperty.Impact.LAYOUT).build();
        var sheet = new GcssParser().register(progress).parse(".bar { progress: 1.5 } .empty { progress: var(--bad) }");
        UiNode bar = Ui.custom().addClass("bar");
        UiNode empty = Ui.custom().addClass("empty");
        try (UiRuntime runtime = mount(Ui.row(bar, empty).styleSheet(sheet))) {
            runtime.layout();
            assertEquals(1f, bar.style().property("progress", Float.class));
            assertEquals(0f, empty.style().property("progress", Float.class));
        }
    }

    @Test
    void parsesInlineColorFormatsAndTransparent() {
        assertEquals(0xffaabbcc, GcssParser.parseColor("#abc"));
        assertEquals(0x44112233, GcssParser.parseColor("#1234"));
        assertEquals(0xff112233, GcssParser.parseColor("#112233"));
        assertEquals(0x44112233, GcssParser.parseColor("#11223344"));
        assertEquals(0, GcssParser.parseColor("transparent"));
    }

    @Test
    void decodesNamedAndFunctionalColorsAndClampsChannelsBeforeRounding() {
        assertEquals(0xff663399, GcssParser.parseColor(" RebeccaPurple "));
        assertEquals(0xff008000, GcssParser.parseColor("green"));
        assertEquals(0xff2f4f4f, GcssParser.parseColor("darkslategrey"));
        assertEquals(0xff00ffff, GcssParser.parseColor("aqua"));
        assertEquals(0x80ff0080, GcssParser.parseColor("rgb(100%, 0%, 50%, .5)"));
        assertEquals(0xe6010203, GcssParser.parseColor("rgba(1, 2, 3, 0.9)"));
        assertEquals(0x40ff0080, GcssParser.parseColor("RGB(400 -10% 50%/25%)"));
        assertEquals(0xff00ff00, GcssParser.parseColor("rgba(none 255 0 / 120%)"));
        assertEquals(0xff0080ff, GcssParser.parseColor("hsl(210, 100%, 50%)"));
        assertEquals(0x80ff00ff, GcssParser.parseColor("hsla(-60deg, 100%, 50%, 50%)"));
        assertEquals(0x4000ffff, GcssParser.parseColor("hsl(1.5turn 100% 50% / .25)"));
        assertEquals(0xff00ffff, GcssParser.parseColor("hsla(200grad 100 50)"));
        assertEquals(0xff00ffff, GcssParser.parseColor("hsl(3.141592653589793rad 100% 50%)"));
        assertEquals(0x00808080, GcssParser.parseColor("hsl(none none 50% / none)"));
    }

    @Test
    void rejectsMixedColorGrammarsAndMalformedNumbers() {
        for (String value : List.of("#ABCDE", "#GGG", "rgb(255, 0 0)", "rgb(100%, 0, 0)", "rgb(1, 2, 3 / .5)",
            "rgb(1, 2, 3,)", "rgb(1 2 3 .5)", "rgb(1 2 3 / 1 / 2)", "rgb(1. 2 3)", "rgb(NaN 0 0)",
            "hsl(20%, 30%, 10%)", "hsl(120, 100, 50)", "hsl(0 0 0 / 5px)", "rgb(1 2 3)junk", "currentColor")) {
            assertThrows(IllegalArgumentException.class, () -> GcssParser.parseColor(value), value);
        }
    }

    @Test
    void currentColorOnColorInheritsEvenAfterVariableSubstitution() {
        UiNode direct = Ui.row().style("color: red; color: currentColor");
        UiNode viaVariable = Ui.row().style("color: blue; color: var(--ink)");
        UiNode root = Ui.column(direct, viaVariable).style("--ink: CURRENTcolor; color: rgb(10 20 30 / 50%)");
        try (UiRuntime runtime = mount(root)) {
            runtime.layout();
            assertEquals(0x800a141e, direct.style().textColor());
            assertEquals(0x800a141e, viaVariable.style().textColor());
        }
    }

    @Test
    void splitsValuesOnlyAtTopLevelWhitespace() {
        assertEquals(List.of("1px", "rgb(2 3 4 / .5)", "'a b'", "[a b]", "calc(1px + 2%)"),
            GcssParser.splitValues(" 1px/**/rgb(2 3 4 / .5)  'a b' [a b]\n calc(1px + 2%)"));
    }

    @Test
    void parsesOnlyTopLevelPriorityAndRealVarFunctions() {
        var label = GcssProperty.builder("label", String::strip).initial("").build();
        var declarations = new GcssParser().register(label).parseDeclarations("""
            /* lead */ LABEL: "one;two var(--x) !important"; /* trailing */
            label: var(--missing, f(1, 'two;)', !important), var(--other, three)) ! /* ok */ IMPORTANT;
            label: notvar(--x) var(--missing,)end;
            """);
        assertFalse(declarations.get(0).important());
        assertEquals("\"one;two var(--x) !important\"", declarations.get(0).value(GcssVariables.EMPTY).property("label", String.class));
        assertTrue(declarations.get(1).important());
        assertEquals("f(1, 'two;)', !important), three", declarations.get(1).value(GcssVariables.EMPTY).property("label", String.class));
        assertEquals("notvar(--x) end", declarations.get(2).value(GcssVariables.EMPTY).property("label", String.class));
    }

    @Test
    void variablePriorityDoesNotStripNestedPunctuationOrApplyToTheConsumer() {
        var data = GcssProperty.builder("data", String::strip).initial("").build();
        var sheet = new GcssParser().register(data).parse("""
            .item {
                --block: { text: '!important'; flags: [a, b] } !important;
                --block: ignored;
                data: var(--block);
                color: var(--missing, INHERIT);
            }
            """);
        UiNode item = Ui.row().addClass("item");
        try (UiRuntime runtime = mount(Ui.column(item).style("color: #abc").styleSheet(sheet))) {
            runtime.layout();
            assertEquals("{ text: '!important'; flags: [a, b] }", item.style().property("data", String.class));
            assertEquals(0xffaabbcc, item.style().textColor());
        }
    }

    @Test
    void inheritedVariablesAreComputedInTheirDefiningScope() {
        UiNode child = Ui.row().style("""
            --size: 4px; --reset: initial; --keep: unset; --Size: inherit;
            width: var(--alias); height: var(--size); gap: var(--keep) var(--Size);
            padding: var(--reset, var(--absent, calc(10% + var(--size)) 3px));
            """);
        UiNode root = Ui.column(child).style("--alias: var(--size); --size: 10px; --Size: 5px; --reset: 1px; --keep: 2px");
        try (UiRuntime runtime = mount(root)) {
            runtime.layout();
            var style = child.style().layoutStyle();
            assertEquals(Length.px(10), style.width());
            assertEquals(Length.px(4), style.height());
            assertEquals(Length.px(5), style.gapX());
            assertEquals(Length.px(2), style.gapY());
            assertEquals(Length.calc(4, 10), style.paddingTop());
            assertEquals(Length.px(3), style.paddingLeft());
        }
    }

    @Test
    void fallbackEdgesParticipateInCyclesButDownstreamFallbacksStillWork() {
        var style = inline("""
            --valid: 9px; --self: var(--valid, var(--self));
            --a: var(--valid, var(--b)); --b: var(--c); --c: var(--a, 20px);
            --external: var(--a, var(--self, 3px));
            width: var(--external); height: var(--b, 5px); gap: var(--self, 2px) var(--c, 7px);
            """).layoutStyle();
        assertEquals(Length.px(3), style.width());
        assertEquals(Length.px(5), style.height());
        assertEquals(Length.px(2), style.gapY());
        assertEquals(Length.px(7), style.gapX());
    }

    @Test
    void invalidComputedValuesDoNotResurrectPreviousDeclarationsOrFuseTokens() {
        var style = inline("""
            --number: 5; --empty: ; --not-a-color: 10px;
            width: 20px; width: var(--number)px; height: 10px; height: var(--empty, 30px);
            background-color: #fff; background-color: var(--not-a-color, #ddd);
            """);
        assertEquals(Length.AUTO, style.layoutStyle().width());
        assertEquals(Length.AUTO, style.layoutStyle().height());
        assertNull(style.backgroundColor());
    }

    @Test
    void recoverySkipsOneInvalidDeclarationIncludingNestedPunctuation() {
        var diagnostics = new ArrayList<GcssDiagnostic>();
        var declarations = new GcssParser().onDiagnostic(diagnostics::add).parseDeclarations(
            "\ufeffcolor: red;\r\n  unknown: f('x;y}', {width: 22px;});\n"
                + "width: 7px; width: bad !important; bogus; color: var(oops); height: 9px;");
        assertEquals(List.of("color", "width", "height"), declarations.stream().map(GcssDeclaration::name).toList());
        assertEquals(4, diagnostics.size());
        assertEquals(2, diagnostics.get(0).line());
        assertEquals(3, diagnostics.get(0).column());
        assertTrue(diagnostics.get(0).message().contains("unknown"));
        assertEquals(3, diagnostics.get(1).line());
        assertEquals(13, diagnostics.get(1).column());
        assertTrue(diagnostics.get(1).message().contains("Invalid value for 'width'"));
    }

    @Test
    void stylesheetRecoveryPreservesCascadeAndNextRuleAtMissingSemicolonOrEof() {
        var sheet = new GcssParser().parse(".item {color:red; color:rgb(1 2); width:7px; mystery: x}"
            + ".item {width: broken !important; height: 9px; /* unclosed");
        UiNode item = Ui.row().addClass("item");
        try (UiRuntime runtime = mount(Ui.column(item).styleSheet(sheet))) {
            runtime.layout();
            assertEquals(0xffff0000, item.style().textColor());
            assertEquals(Length.px(7), item.style().layoutStyle().width());
            assertEquals(Length.px(9), item.style().layoutStyle().height());
        }
    }

    @Test
    void strictStylesheetReportsAnErrorOnlyOnceAndCanReturnToRecovery() {
        var diagnostics = new ArrayList<GcssDiagnostic>();
        var parser = new GcssParser().strict(true).onDiagnostic(diagnostics::add);
        var error = assertThrows(IllegalArgumentException.class, () -> parser.parse(".item {\n color: wrong; width: bad }"));
        assertEquals(1, diagnostics.size());
        assertEquals(2, diagnostics.get(0).line());
        assertEquals(2, diagnostics.get(0).column());
        assertEquals(error.getMessage(), diagnostics.get(0).message());
        assertEquals("height", parser.strict(false).parseDeclarations("width: bad; height: 1px").get(0).name());
    }

    @Test
    void reportsUnknownPropertiesAndInvalidValuesWithLineAndColumn() {
        IllegalArgumentException unknown = assertThrows(IllegalArgumentException.class,
            () -> new GcssParser().strict(true).parseDeclarations("\nunknown-color: #fff;"));
        assertTrue(unknown.getMessage().contains("Unknown GCSS property 'unknown-color'"));
        assertTrue(unknown.getMessage().contains("line 2, column 1"), unknown.getMessage());

        IllegalArgumentException invalid = assertThrows(IllegalArgumentException.class,
            () -> new GcssParser().strict(true).parseDeclarations("width: 4bogus;"));
        assertTrue(invalid.getMessage().contains("Invalid value for 'width'"));
        assertTrue(invalid.getMessage().contains("line 1, column 1"), invalid.getMessage());
    }

    @Test
    void rejectsMalformedReferencesPrioritiesAndObsoleteStateNames() {
        GcssParser parser = new GcssParser().strict(true);
        for (String gcss : new String[]{"--: x", "color: var(x)", "color: var(--a, var(b))", "color: var(--x",
            "color: #123 !urgent", "--x: 3px !important !important", "hover-background-color: #000",
            "pressed-background-color: #000", "disabled-background-color: #000", "disabled-text-color: #000"}) {
            assertThrows(IllegalArgumentException.class, () -> parser.parseDeclarations(gcss), gcss);
        }
    }

    @Test
    void rejectsInvalidCustomPropertyRegistrations() {
        assertThrows(IllegalArgumentException.class, () -> GcssProperty.builder("not a property", String::strip));
        assertThrows(IllegalArgumentException.class, () -> GcssProperty.builder("--reserved", String::strip));
        assertThrows(IllegalArgumentException.class, () -> GcssProperty.builder("WIDTH", String::strip));
        assertThrows(IllegalArgumentException.class, () -> GcssProperty.builder("Border-Radius", String::strip));
        assertThrows(NullPointerException.class, () -> GcssProperty.builder("value", null));
        var parser = new GcssParser().register(GcssProperty.builder("data", String::strip).initial("").build());
        assertThrows(IllegalArgumentException.class,
            () -> parser.register(GcssProperty.builder("DATA", Integer::parseInt).initial(0).build()));
    }

    @Test
    void customValuesAreStoredInTheStyleSnapshot() {
        var property = GcssProperty.builder("opaque-color", String::strip).initial("transparent").build();
        var declaration = new GcssParser().register(property).parseDeclarations("opaque-color: #123;").get(0);
        UiStyle style = declaration.value(GcssVariables.EMPTY);
        UiStyle changed = style.toBuilder().property("opaque-color", "#456").build();
        assertEquals("#456", changed.property("opaque-color", String.class));
        assertEquals("#123", style.property("opaque-color", String.class));
        assertThrows(ClassCastException.class, () -> style.property("opaque-color", Integer.class));
    }
}
