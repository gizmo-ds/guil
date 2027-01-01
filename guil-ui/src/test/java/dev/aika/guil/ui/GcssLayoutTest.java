package dev.aika.guil.ui;

import dev.aika.guil.Align;
import dev.aika.guil.FlexDirection;
import dev.aika.guil.FlexWrap;
import dev.aika.guil.GridTemplate;
import dev.aika.guil.Justify;
import dev.aika.guil.Length;
import dev.aika.guil.Size;
import dev.aika.guil.Track;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GcssLayoutTest {
    private static final UiHost HOST = () -> text -> new Size(text.length() * 8, 16);

    @Test
    void logicalAndPhysicalEdgesCompeteAfterInheritedDirectionAndVariableResolution() {
        UiNode child = Ui.row().id("item");
        UiNode root = Ui.column(child).style("--dir: rtl; --pads: 8px 12px; direction: var(--dir)")
            .styleSheet(GcssStyleSheet.parse("""
                #item { padding-inline: var(--pads); margin-inline-start: 9px; margin-right: 4px;
                        margin-block: 2px 3px; inset-inline: 5px auto; inset-block-end: 7px;
                        inline-size: 44px; max-inline-size: 80px; min-block-size: 12px; block-size: 20px; }
                row { padding-right: 1px; padding-left: 3px !important; width: 22px; }
                """));
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 200, 100)) {
            var rtl = child.style().layoutStyle();
            assertEquals(Length.px(8), rtl.paddingRight());
            assertEquals(Length.px(3), rtl.paddingLeft());
            assertEquals(Length.px(4), rtl.marginRight());
            assertEquals(Length.px(2), rtl.marginTop());
            assertEquals(Length.px(3), rtl.marginBottom());
            assertEquals(Length.px(5), rtl.insetRight());
            assertEquals(Length.AUTO, rtl.insetLeft());
            assertEquals(Length.px(7), rtl.insetBottom());
            assertEquals(Length.px(44), rtl.width());
            assertEquals(Length.px(80), rtl.maxWidth());
            assertEquals(Length.px(12), rtl.minHeight());
            assertEquals(Length.px(20), rtl.height());
            root.style("--dir: ltr; --pads: 8px 12px; direction: var(--dir)");
            var ltr = child.style().layoutStyle();
            assertEquals(Length.px(12), ltr.paddingRight());
            assertEquals(Length.px(9), ltr.marginLeft());
            assertEquals(Length.px(5), ltr.insetLeft());
            assertEquals(Length.AUTO, ltr.insetRight());
        }
    }

    @Test
    void flexAndPlacementLonghandsCompeteSeparatelyAndRespectWideKeywords() {
        UiNode item = Ui.row().style("""
            --triple: 2 3 25%; flex: var(--triple); flex-shrink: 4;
            flex-flow: wrap-reverse column; place-items: safe center end;
            place-content: space-between space-around; place-self: center; justify-self: start;
            """);
        UiNode root = Ui.column(item).style("flex: 4 1 42px; padding: 10px 11px");
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 200, 100)) {
            var style = item.style().layoutStyle();
            assertEquals(2, style.flexGrow());
            assertEquals(4, style.flexShrink());
            assertEquals(Length.percent(25), style.flexBasis());
            assertEquals(FlexDirection.COLUMN, style.flexDirection());
            assertEquals(FlexWrap.WRAP_REVERSE, style.flexWrap());
            assertEquals(Align.SAFE_CENTER, style.alignItems());
            assertEquals(Align.END, style.justifyItems());
            assertEquals(Align.CENTER, style.alignSelf());
            assertEquals(Align.START, style.justifySelf());
            assertEquals(Justify.SPACE_BETWEEN, style.alignContent());
            assertEquals(Justify.SPACE_AROUND, style.justifyContent());
            item.style("flex: inherit; padding-inline: inherit; padding-inline-end: initial");
            assertEquals(Length.px(42), item.style().layoutStyle().flexBasis());
            assertEquals(4, item.style().layoutStyle().flexGrow());
            assertEquals(Length.px(11), item.style().layoutStyle().paddingLeft());
            assertEquals(Length.ZERO, item.style().layoutStyle().paddingRight());
            item.style("flex: none");
            assertEquals(0, item.style().layoutStyle().flexShrink());
            assertEquals(Length.AUTO, item.style().layoutStyle().flexBasis());
            item.style("flex: 2");
            assertEquals(1, item.style().layoutStyle().flexShrink());
            assertEquals(Length.percent(0), item.style().layoutStyle().flexBasis());
        }
    }

    @Test
    void gridRepeatPreservesAutoFitAndBalancedTrackFunctions() {
        GridTemplate expected = GridTemplate.of(GridTemplate.repeat(2, GridTemplate.of(
            GridTemplate.track(Track.minmax(Track.px(40), Track.fr(1))), GridTemplate.track(Track.percent(12)))),
            GridTemplate.track(Track.auto()));
        UiNode grid = Ui.row().style("""
            display: grid; grid-template-columns: repeat(2, minmax(max(20px, 40px), 1fr) 12%) auto;
            grid-template-rows: repeat(auto-fit, minmax(20px, 1fr));
            """);
        try (UiRuntime runtime = new UiRuntime(scope -> grid, HOST, 240, 100)) {
            assertEquals(expected, grid.style().layoutStyle().columnTemplate());
            assertEquals(GridTemplate.of(GridTemplate.autoFit(GridTemplate.of(
                GridTemplate.track(Track.minmax(Track.px(20), Track.fr(1)))))), grid.style().layoutStyle().rowTemplate());
        }
        for (String invalid : new String[]{"repeat(0, 1fr)", "repeat(2, repeat(3, 1px))", "minmax(1fr, 10px)",
            "repeat(auto-fill, 1fr)", "1fr repeat(auto-fit, 2px)", "minmax(0, minmax(0, 1fr))",
            "minmax(1px, 2px, 3px)", "minmax(1px)", "minmax(0, fit-content(5px))", "fit-content(-1%)",
            "-1fr", "1e99fr", "1ffr", "1 fr", "0x1p0fr"}) {
            assertThrows(IllegalArgumentException.class, () -> new GcssParser().strict(true).parse(
                "row { grid-template-columns: " + invalid + " }"));
        }
    }

    @Test
    void namedGridAreasSpanTracksAndReflowAcrossMediaChanges() {
        UiNode main = Ui.row().style("grid-area: Main");
        UiNode small = Ui.row().style("grid-area: main");
        UiNode free = Ui.row();
        UiNode grid = Ui.row(main, small, free).id("grid").styleSheet(GcssStyleSheet.parse("""
            #grid { display: grid; place-items: stretch; grid-template-columns: 30px 40px 50px;
                    grid-template-rows: 10px 20px 30px;
                    grid-template-areas: ". . ." ". Main Main" "main Main Main"; }
            @media (max-width: 120px) {
                #grid { grid-template-areas: "Main Main ." "Main Main ." ". . main"; }
            }
            """));
        try (UiRuntime runtime = new UiRuntime(scope -> grid, HOST, 160, 60)) {
            assertEquals(new UiRect(30, 10, 120, 60), main.bounds());
            assertEquals(new UiRect(0, 30, 30, 60), small.bounds());
            assertEquals(new UiRect(0, 0, 30, 10), free.bounds());
            runtime.resize(120, 60);
            runtime.layout();
            assertEquals(new UiRect(0, 0, 70, 30), main.bounds());
            assertEquals(new UiRect(70, 30, 120, 60), small.bounds());
            assertEquals(new UiRect(70, 0, 120, 10), free.bounds());
            runtime.resize(160, 60);
            runtime.layout();
            assertEquals(new UiRect(30, 10, 120, 60), main.bounds());
            assertEquals(new UiRect(0, 0, 30, 10), free.bounds());
        }
    }

    @Test
    void gridAreaAndTemplateResetIndependently() {
        UiNode item = Ui.row().id("item");
        UiNode grid = Ui.row(item).id("grid").styleSheet(GcssStyleSheet.parse("""
            #grid { display: grid; grid-template-columns: 30px 40px; grid-template-areas: ". end"; }
            #item { grid-area: end; }
            """));
        try (UiRuntime runtime = new UiRuntime(scope -> grid, HOST, 70, 40)) {
            assertEquals(30, item.bounds().left());
            item.style("grid-area: auto");
            runtime.layout();
            assertEquals(0, item.bounds().left());
            item.style("grid-area: end");
            runtime.layout();
            assertEquals(30, item.bounds().left());
            grid.style("grid-template-areas: none");
            runtime.layout();
            var cleared = grid.style().layoutStyle();
            assertTrue(cleared.gridAreas().isEmpty());
            assertEquals(0, cleared.gridTemplateAreaRowCount());
            assertEquals(0, cleared.gridTemplateAreaColumnCount());
            // Removing the template leaves the item's named placement in the implicit grid.
            assertEquals(70, item.bounds().left());
            item.style("grid-area: auto");
            runtime.layout();
            assertEquals(0, item.bounds().left());
        }
    }

    @Test
    void invalidAreaTemplatesAndNumericGridAreaShorthandAreRejected() {
        for (String invalid : new String[]{"grid-template-areas: \"a a\" \"a .\"",
            "grid-template-areas: 'a . a'", "grid-template-areas: 'a' '.' 'a'", "grid-template-areas: ' '",
            "grid-template-areas: a b", "grid-template-areas: 'a b' 'c'", "grid-area: 1 / 2 / 3 / 4"}) {
            assertThrows(IllegalArgumentException.class, () -> new GcssParser().strict(true).parse(
                "row { " + invalid + " }"), invalid);
        }
    }

    @Test
    void mixedMathResolvesAgainstContainingBlockNotViewport() {
        Length length = GcssParser.parseLength("calc(clamp(10px, 50% - 5px, 60px) * 2 + 1px)");
        assertEquals(21, length.resolve(20));
        assertEquals(91, length.resolve(100));
        assertEquals(121, length.resolve(300));
        assertEquals(91, Length.fitContent(length).resolve(100));
        assertEquals(length, GcssParser.parseLength("calc(clamp(10px, 50% - 5px, 60px) * 2 + 1px)"));
        assertNotEquals(length, GcssParser.parseLength("calc(clamp(10px, 50% - 5px, 61px) * 2 + 1px)"));
        assertEquals(Length.calc(8, 25), GcssParser.parseLength("calc((50% + 2 * 8px) / 2)"));
        for (String invalid : new String[]{"calc(2px * 3px)", "calc(20% / 0)", "min(2, 3px)",
            "clamp(1px, 2px)", "calc(5px+2px)", "min(10px,)"}) {
            assertThrows(IllegalArgumentException.class, () -> GcssParser.parseLength(invalid));
        }
    }

    @Test
    void lengthParsingValidatesNumbersAndBoundsExpressionSize() {
        assertEquals(Length.px(-15), GcssParser.parseLength(" -1.5E1PX "));
        assertEquals(GridTemplate.of(GridTemplate.track(Track.fr(0.5f))), GcssLayout.tracks("5E-1Fr"));
        assertEquals(Length.px(1), GcssParser.parseLength("calc(".repeat(32) + "1px" + ")".repeat(32)));
        assertEquals(Length.px(255), GcssParser.parseLength("calc(" + "1px + ".repeat(254) + "1px)"));
        for (String value : new String[]{null, "", "12", "1fr", "1e99px", "10 px", "(10px)", "fit-content(auto)",
            "fit-content(-1px)", "calc(2)", "calc(".repeat(33) + "1px" + ")".repeat(33),
            "calc(" + "1px + ".repeat(255) + "1px)"}) {
            assertThrows(IllegalArgumentException.class, () -> GcssParser.parseLength(value), value);
        }
    }

    @Test
    void relativeUnitsAreRecomputedAfterViewportAndFontChanges() {
        UiNode child = Ui.row().style("""
            --w: calc(1rem + 2em + 10vw); width: var(--w); height: 10vh;
            padding-block: 5vmin 5vmax; font-size: 0.5em;
            """);
        UiNode root = Ui.column(child).style("font-size: 20px");
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 400, 200)) {
            var initial = child.style().layoutStyle();
            assertEquals(Length.px(80), initial.width());
            assertEquals(Length.px(20), initial.height());
            assertEquals(Length.px(10), initial.paddingTop());
            assertEquals(Length.px(20), initial.paddingBottom());
            runtime.resize(200, 300);
            runtime.layout();
            var resized = child.style().layoutStyle();
            assertEquals(Length.px(60), resized.width());
            assertEquals(Length.px(30), resized.height());
            assertEquals(Length.px(15), resized.paddingBottom());
            root.style("font-size: 30px");
            assertEquals(Length.px(80), child.style().layoutStyle().width());
        }
    }

    @Test
    void nestedLengthsAndTracksUseCurrentMetrics() {
        try (var scope = GcssUnits.enter(new GcssUnits.Context(20, 12, 7, 400, 200, false))) {
            String limit = "FIT-content(calc(max(1em, 1rem + 2ch) + min(10vw, 15vh) + 25%))";
            Length expected = Length.calc(56, 25);
            assertEquals(Length.fitContent(expected), GcssParser.parseLength(limit));
            String track = "minmax(clamp(1em, 10vmin + 1ch, 10vmax), calc(50% - 1rem))";
            assertEquals(GridTemplate.of(GridTemplate.track(Track.minmax(Track.px(27), Track.calc(Length.calc(-12, 50)))),
                GridTemplate.track(Track.fitContent(expected))), GcssLayout.tracks(track + " " + limit));
            assertThrows(IllegalArgumentException.class, () -> GcssUnits.length(limit));
        }
    }

    @Test
    void nestedResolutionRestoresTheOuterMetrics() {
        try (var outer = GcssUnits.enter(new GcssUnits.Context(20, 12, 7, 100, 200, true))) {
            try (var inner = GcssUnits.enter(new GcssUnits.Context(10, 8, 4, 200, 100, false))) {
                assertEquals(Length.px(22), GcssParser.parseLength("calc(1em + 1rem + 1ch)"));
            }
            assertEquals(Length.px(39), GcssParser.parseLength("calc(1em + 1rem + 1ch)"));
        }
    }
}
