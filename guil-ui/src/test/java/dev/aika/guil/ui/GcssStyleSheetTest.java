package dev.aika.guil.ui;

import dev.aika.guil.Length;
import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GcssStyleSheetTest {
    private static UiRuntime mount(UiNode root) {
        return new UiRuntime(scope -> root, () -> text -> new Size(text.length(), 10), 120, 80);
    }

    private static UiStyle computedStyle(UiNode node, GcssStyleSheet sheet) {
        try (UiRuntime runtime = mount(node.styleSheet(sheet))) {
            return node.style();
        }
    }

    @Test
    void sheetGettersDistinguishGlobalAndLocalSheetsFromTheCascade() {
        var global = GcssStyleSheet.parse("button { color: red; }");
        var local = GcssStyleSheet.parse("button { color: blue; }");
        var button = Ui.button("Save");
        var root = Ui.column(button).styleSheet(local);
        try (UiRuntime runtime = mount(root)) {
            assertNull(runtime.styleSheet());
            runtime.applyTheme(runtime.theme(), global);
            assertSame(global, runtime.styleSheet());
            assertSame(local, root.styleSheet());
            assertNull(button.styleSheet());
            assertEquals(0xff0000ff, button.style().textColor());
            root.styleSheet(null);
            assertNull(root.styleSheet());
            assertSame(global, runtime.styleSheet());
            assertEquals(0xffff0000, button.style().textColor());
            runtime.styleSheet(null);
            assertNull(runtime.styleSheet());
        }
    }

    @Test
    void gcssIdentityTracksAttributeWritesAndRestoresTheBuiltInType() {
        var node = Ui.button("Save").styleType("action").attribute("id", "save")
            .attribute("class", "primary primary pending");
        assertEquals("action", node.styleType());
        assertEquals("save", node.id());
        assertTrue(node.hasClass("primary"));
        var snapshot = node.classes();
        assertThrows(UnsupportedOperationException.class, () -> snapshot.remove("primary"));
        node.styleType(null).id(null).removeClass("pending").toggleClass("primary", false).addClass("ready");
        assertEquals("button", node.styleType());
        assertNull(node.id());
        assertFalse(node.hasClass("primary"));
        assertEquals(Set.of("ready"), node.classes());
        assertEquals(Set.of("primary", "pending"), snapshot);
        node.attribute("class", null);
        assertTrue(node.classes().isEmpty());
    }

    @Test
    void appliesMatchingRulesBySpecificityAndSourceOrder() {
        GcssStyleSheet sheet = GcssStyleSheet.parse("""
            button#save.primary { color: #555555; }
            #save { color: #444444; background-color: #abcdef; }
            button.primary { color: #333333; }
            .primary { color: #222222; }
            button { color: #111111; }
            * { color: #010203; }
            """);
        UiStyle style = computedStyle(Ui.button("Save").id("save").addClass("primary"), sheet);

        assertEquals(0xff555555, style.textColor());
        assertEquals(0xffabcdef, style.backgroundColor());
    }

    @Test
    void selectorGroupsUseTheStrongestSelectorThatActuallyMatches() {
        GcssStyleSheet sheet = GcssStyleSheet.parse("""
            #save { color: #111111; background-color: #333333; }
            .primary, #other { color: #222222; }
            #save, .primary { background-color: #444444; }
            """);
        UiStyle style = computedStyle(Ui.button("Save").id("save").addClass("primary"), sheet);

        assertEquals(0xff111111, style.textColor());
        assertEquals(0xff444444, style.backgroundColor());
    }

    @Test
    void laterRulesWinWhenSpecificityTiesAcrossDifferentIndexKeys() {
        UiNode target = Ui.button("Save").addClass("primary");
        UiNode root = Ui.column(target).styleType("panel").addClass("actions").styleSheet(GcssStyleSheet.parse("""
            panel .primary { color: #111111; background-color: #333333; }
            .actions button { color: #222222; background-color: #444444; }
            panel > .primary { background-color: #555555; }
            """));
        try (UiRuntime runtime = mount(root)) {
            assertEquals(0xff222222, target.style().textColor());
            assertEquals(0xff555555, target.style().backgroundColor());
        }
    }

    @Test
    void descendantsRetryEarlierAncestorsWhenTheNearestChildChainFails() {
        UiNode target = Ui.button("Save").id("save");
        UiNode nested = Ui.column(Ui.row(target)).styleType("panel");
        UiNode direct = Ui.column(nested).styleType("panel");
        UiNode root = Ui.column(direct).id("app").styleSheet(GcssStyleSheet.parse("""
            #app > panel button#save { background-color: #123456; }
            #app > panel > button#save { background-color: #222222; }
            #save { background-color: #333333; }
            """));
        try (UiRuntime runtime = mount(root)) {
            assertEquals(0xff123456, target.style().backgroundColor());
            root.id("other");
            assertEquals(0xff333333, target.style().backgroundColor());
        }
    }

    @Test
    void localRootIncludesTheSheetOwnerAndStopsAtItsBoundary() {
        UiNode target = Ui.button("Save").addClass("primary", "large");
        UiNode scoped = Ui.column(target).styleSheet(GcssStyleSheet.parse("""
            :root { background-color: #111111; }
            :root>button.primary.large { background-color: #222222; }
            #outside button, #outside > :root, #outside :root > button { background-color: #333333; }
            """));
        UiNode sibling = Ui.button("Cancel").addClass("primary", "large");
        UiNode outer = Ui.column(scoped, sibling).id("outside");
        try (UiRuntime runtime = mount(outer)) {
            assertEquals(0xff111111, scoped.style().backgroundColor());
            assertEquals(0xff222222, target.style().backgroundColor());
            assertNull(sibling.style().backgroundColor());
            target.removeClass("large");
            assertNull(target.style().backgroundColor());
        }
    }

    @Test
    void placeholderRulesMatchSeparatelyAndRespectCompoundStates() {
        TextField input = Ui.textField();
        UiNode root = Ui.column(input).styleSheet(GcssStyleSheet.parse("""
            input { color: #111111; }
            input::placeholder { color: #222222; }
            ::placeholder { color: #333333; }
            :root:focus-within > input:focus:focus-visible::placeholder { color: #444444; }
            """));
        try (UiRuntime runtime = mount(root)) {
            assertEquals(0xff222222, input.style().placeholderColor());
            assertTrue(runtime.focus(input, true));
            assertEquals(0xff444444, input.style().placeholderColor());
            assertEquals(0xff111111, input.style().textColor());
            assertTrue(runtime.focus(input, false));
            assertEquals(0xff222222, input.style().placeholderColor());
        }
    }

    @Test
    void attributeOperatorsTrackChangesAcrossAdjacentSiblings() {
        UiNode item = Ui.row().attribute("id-tag", "mod:iron_sword").attribute("tags", "a\tRare  b");
        UiNode label = Ui.row();
        UiNode root = Ui.column(item, label).styleSheet(new GcssParser().strict(true).parse("""
            [id-tag^="mod:"][id-tag$=_sword][id-tag*=iron][tags~=Rare] + row { background: blue; }
            [id-tag^="MOD:" i][id-tag$=SWORD I][id-tag*=IrOn i][tags~=rare i] + row { color: red; }
            [tags~=Ra], [tags~="Rare  b"], [id-tag$=longer_than_the_tag i] { color: blue; }
            """));
        try (UiRuntime runtime = mount(root)) {
            assertNull(item.style().textColor());
            assertEquals(0xff0000ff, label.style().backgroundColor());
            assertEquals(0xffff0000, label.style().textColor());
            item.attribute("tags", "rare");
            assertNull(label.style().backgroundColor());
            assertEquals(0xffff0000, label.style().textColor());
            item.attribute("id-tag", null);
            assertNull(label.style().textColor());
        }
    }

    @Test
    void attributeFlagsFoldOnlyAsciiAndDashMatchesRequireABoundary() {
        UiNode target = Ui.row().attribute("lang", "zh-CN").attribute("title", "\u00C4BC");
        try (UiRuntime runtime = mount(Ui.column(target))) {
            var parser = new GcssParser().strict(true);
            for (String selector : List.of("[lang|=zh]", "[lang|=ZH-CN i]", "[lang|=ZH I]",
                    "[title='\u00C4bc' i]", "[title='\u00C4BC' s]", "[title='\u00C4BC' S]")) {
                runtime.styleSheet(parser.parse(selector + " { color: red; }"));
                assertEquals(0xffff0000, target.style().textColor(), selector);
            }
            for (String selector : List.of("[lang|=z]", "[lang|=ZH s]", "[title='\u00E4bc' i]", "[title='\u00C4bc' S]",
                    "[title^='']", "[title$='']", "[title*='' i]", "[title~='']")) {
                runtime.styleSheet(parser.parse(selector + " { color: red; }"));
                assertNull(target.style().textColor(), selector);
            }
        }
    }

    @Test
    void matchesPresentAndExactAttributesAndReactsToRemoval() {
        UiNode target = Ui.row().attribute("tokens", "alpha + beta ~ gamma").attribute("lang", "en-US").attribute("flag", "");
        UiNode root = Ui.column(target).styleSheet(new GcssParser().strict(true).parse("""
            [flag][tokens = 'alpha + beta ~ gamma'][lang=en-US] { background-color: #123456; }
            [tokens=alpha], [lang="EN-us"] { color: red; }
            [flag=""] { border-color: blue; }
            """));
        try (UiRuntime runtime = mount(root)) {
            assertEquals(0xff123456, target.style().backgroundColor());
            assertNull(target.style().textColor());
            assertEquals(0xff0000ff, target.style().borderColor());
            target.attribute("flag", "yes");
            assertNull(target.style().borderColor());
            assertEquals(0xff123456, target.style().backgroundColor());
            target.attribute("flag", null);
            assertNull(target.style().backgroundColor());
        }
    }

    @Test
    void functionalPseudoClassesUseMaximumSpecificityOrZeroAndTrackNestedCombinators() {
        UiNode target = Ui.button("Save").id("save").addClass("primary");
        UiNode root = Ui.column(target).addClass("panel").styleSheet(GcssStyleSheet.parse("""
            .primary { background-color: #112233; }
            :where(#save) { background-color: #ff0000; }
            :is(#other, .panel > button):not(#forbidden, .hidden) { color: #223344; }
            button#save.primary { color: #334455; }
            """));
        try (UiRuntime runtime = mount(root)) {
            assertEquals(0xff112233, target.style().backgroundColor());
            assertEquals(0xff223344, target.style().textColor());
            target.addClass("hidden");
            assertEquals(0xff334455, target.style().textColor());
            target.removeClass("hidden");
            root.removeClass("panel");
            assertEquals(0xff334455, target.style().textColor());
        }
    }

    @Test
    void structuralSelectorsRecomputeOnReorderAndChildMutation() {
        UiNode first = Ui.row(), second = Ui.column(), third = Ui.row();
        UiNode root = Ui.column(first, second, third).styleSheet(GcssStyleSheet.parse("""
            :root > :first-child:empty { background-color: #010203; }
            :root > :nth-child(even):nth-child(-n + 2) { background-color: #112233; }
            :root > :last-child:nth-child(odd):nth-of-type(2n) { background-color: #445566; }
            :root > :only-child { color: #778899; }
            """));
        try (UiRuntime runtime = mount(root)) {
            assertEquals(0xff010203, first.style().backgroundColor());
            assertEquals(0xff112233, second.style().backgroundColor());
            assertEquals(0xff445566, third.style().backgroundColor());
            first.add(Ui.row());
            assertNull(first.style().backgroundColor());
            root.replaceChildren(third, second, first);
            assertEquals(0xff445566, first.style().backgroundColor());
            assertEquals(0xff010203, third.style().backgroundColor());
            root.replaceChildren(third);
            assertEquals(0xff778899, third.style().textColor());
        }
    }

    @Test
    void siblingChainsRetryCandidatesAndObservePrecedingStateAndAttributeChanges() {
        TextField source = Ui.textField().placeholder("Hint");
        UiNode target = Ui.row().addClass("target");
        UiNode root = Ui.column(source, Ui.row(), Ui.row(), target).styleSheet(GcssStyleSheet.parse("""
            :is(input:placeholder-shown) + row ~ .target { background-color: #123456; }
            [flag] ~ .target { color: #abcdef; }
            """));
        try (UiRuntime runtime = mount(root)) {
            assertEquals(0xff123456, target.style().backgroundColor());
            source.text("typed");
            assertNull(target.style().backgroundColor());
            source.attribute("flag", "");
            assertEquals(0xffabcdef, target.style().textColor());
            source.text("");
            assertEquals(0xff123456, target.style().backgroundColor());
            source.placeholder("");
            assertNull(target.style().backgroundColor());
        }
    }

    @Test
    void generalSiblingFollowsNestedPointerAndFocusPathsIndependently() {
        Button first = Ui.button("one").style(s -> s.size(30, 10));
        Button second = Ui.button("two").style(s -> s.size(30, 10));
        UiNode middle = Ui.row().addClass("target").style(s -> s.height(10));
        UiNode last = Ui.row().addClass("target").style(s -> s.height(10));
        UiNode root = Ui.column(Ui.column(first), middle, Ui.column(second), last).styleSheet(GcssStyleSheet.parse("""
            column:hover ~ .target { color: red; }
            column:focus-within ~ .target { background: blue; }
            column:not(:hover) ~ .target { border-color: green; }
            """));
        try (UiRuntime runtime = mount(root)) {
            runtime.mouseMove(1, first.bounds().top() + 1);
            assertTrue(runtime.focus(second));
            assertEquals(0xffff0000, middle.style().textColor());
            assertEquals(0xffff0000, last.style().textColor());
            assertNull(middle.style().backgroundColor());
            assertEquals(0xff0000ff, last.style().backgroundColor());
            assertNull(middle.style().borderColor());
            assertNotNull(last.style().borderColor());

            runtime.mouseMove(1, second.bounds().top() + 1);
            assertTrue(runtime.focus(first));
            assertNull(middle.style().textColor());
            assertEquals(0xffff0000, last.style().textColor());
            assertEquals(0xff0000ff, middle.style().backgroundColor());
            assertNotNull(middle.style().borderColor());
            runtime.mouseMove(1, last.bounds().top() + 1);
            runtime.focus(null);
            assertNull(last.style().textColor());
            assertNull(last.style().backgroundColor());
        }
    }

    @Test
    void combinedSheetsTrackNestedStateAcrossChildAndSiblingCombinators() {
        UiNode label = Ui.row().addClass("label");
        UiNode badge = Ui.row().addClass("badge");
        UiNode card = Ui.column(label, badge).id("card");
        UiNode next = Ui.row().addClass("next");
        UiNode root = Ui.column(card, next).styleSheet(GcssStyleSheet.combine(
            GcssStyleSheet.parse(":is(#card:hover > .label) + .badge { color: red; }"),
            GcssStyleSheet.parse("@media (min-width: 100px) { #card:hover + .next { color: blue; } }")));
        try (UiRuntime runtime = mount(root)) {
            card.gcssState(GcssData.HOVER, true);
            assertEquals(0xffff0000, badge.style().textColor());
            assertEquals(0xff0000ff, next.style().textColor());
            card.gcssState(GcssData.HOVER, false);
            assertNull(badge.style().textColor());
            assertNull(next.style().textColor());
            runtime.resize(80, 60);
            card.gcssState(GcssData.HOVER, true);
            assertEquals(0xffff0000, badge.style().textColor());
            assertNull(next.style().textColor());
        }
    }

    @Test
    void scopedSiblingSelectorsCannotCrossTheSheetBoundary() {
        UiNode target = Ui.row().styleSheet(GcssStyleSheet.parse("""
            .outside ~ :root, .outside + :root { background-color: #123456; }
            """));
        try (UiRuntime runtime = mount(Ui.column(Ui.row().addClass("outside"), target))) {
            assertNull(target.style().backgroundColor());
        }
    }

    @Test
    void virtualAndChildPartsMatchOwnerWithoutLeakingOntoOtherNodes() {
        UiNode label = Ui.row();
        UiNode owner = Ui.column(label).registerParts("thumb").addClass("control");
        label.partOf(owner, "label");
        owner.styleSheet(GcssStyleSheet.parse("""
            .control::part(thumb) { background-color: #123456; }
            .control::part(label) { background-color: #abcdef; }
            """));
        try (UiRuntime runtime = mount(owner)) {
            assertNull(owner.style().backgroundColor());
            assertEquals(0xff123456, owner.partStyle("thumb").backgroundColor());
            assertEquals(0xffabcdef, label.style().backgroundColor());
            owner.removeClass("control");
            assertNull(owner.partStyle("thumb").backgroundColor());
            assertNull(label.style().backgroundColor());
        }
    }

    @Test
    void nestedMediaRulesUseViewportDimensionsAndKeepSourceOrderOnResize() {
        UiNode target = Ui.row().styleSheet(GcssStyleSheet.parse("""
            row { background-color: #123456; }
            @media screen and (min-width: 120px) {
                row { background-color: #445566; }
                @media (max-height: 80px), (height: 100px) {
                    row { background-color: #abcdef; }
                }
            }
            @media (width: 150px) and (height: 80px) { row { background-color: #fedcba; } }
            """));
        try (UiRuntime runtime = mount(target)) {
            assertEquals(0xffabcdef, target.style().backgroundColor());
            runtime.resize(119, 80);
            assertEquals(0xff123456, target.style().backgroundColor());
            runtime.resize(150, 81);
            assertEquals(0xff445566, target.style().backgroundColor());
            runtime.resize(150, 100);
            assertEquals(0xffabcdef, target.style().backgroundColor());
            runtime.resize(150, 80);
            assertEquals(0xfffedcba, target.style().backgroundColor());
        }
    }

    @Test
    void sharedMotionQueriesMatchEachRuntimeIncludingOpacityAndStateDependencies() {
        var parser = new GcssParser().strict(true);
        var sheet = GcssStyleSheet.combine(parser.parse("""
            row { opacity: 1; }
            @media (prefers-reduced-motion: no-preference) { row { color: blue; } }
            """), parser.parse("""
            @media screen and (min-width: 120px) and (prefers-reduced-motion: reduce) {
                @media (height: 80px), (height: 100px) {
                    row { color: red; }
                    row:hover { background-color: red; }
                    row { opacity: .5; }
                }
            }
            """));
        UiNode a = Ui.row().styleSheet(sheet), b = Ui.row().styleSheet(sheet);
        try (var first = mount(a); var second = mount(b)) {
            first.motionPreference(MotionPreference.REDUCED);
            assertEquals(0xffff0000, a.style().textColor());
            assertEquals(0xff0000ff, b.style().textColor());
            assertEquals(.5, a.style().property("opacity", Double.class));
            assertEquals(1.0, b.style().property("opacity", Double.class));
            assertEquals(0, sheet.stateImpact(b, b, GcssData.HOVER));
            a.gcssState(GcssData.HOVER, true);
            assertEquals(0xffff0000, a.style().backgroundColor());
            first.resize(119, 80);
            assertNull(a.style().textColor());
            assertNull(a.style().backgroundColor());
            assertEquals(1.0, a.style().property("opacity", Double.class));
            second.motionPreference(MotionPreference.OFF);
            assertEquals(0xffff0000, b.style().textColor());
            first.motionPreference(MotionPreference.FULL);
            assertEquals(0xff0000ff, a.style().textColor());
            assertEquals(1.0, a.style().property("opacity", Double.class));
            assertEquals(.5, b.style().property("opacity", Double.class));
        }
        assertThrows(IllegalArgumentException.class,
            () -> parser.parse("@media (prefers-reduced-motion: off) { row { color: blue; } }"));
    }

    @Test
    void globalViewportRulesUpdateMainTreeAndOverlay() {
        UiNode main = Ui.row();
        UiNode popup = Ui.row();
        try (UiRuntime runtime = mount(main); UiOverlay ignored = runtime.showOverlay(popup, 0, 0)) {
            runtime.styleSheet(GcssStyleSheet.parse("@media (min-width: 150px) { row { background-color: red; } }"));
            assertNull(main.style().backgroundColor());
            assertNull(popup.style().backgroundColor());
            runtime.resize(150, 80);
            assertEquals(0xffff0000, main.style().backgroundColor());
            assertEquals(0xffff0000, popup.style().backgroundColor());
        }
    }

    @Test
    void mediaTransitionsOverrideEarlierDurationsOnlyInMatchingViewports() {
        GcssStyleSheet sheet = new GcssParser().strict(true).parse("""
            row { transition: opacity 1s linear; }
            @media (max-width: 100px) {
                row { transition-duration: 200ms; }
            }
            """);
        UiNode target = Ui.row().styleSheet(sheet);
        try (UiRuntime runtime = mount(target)) {
            assertEquals(List.of(1_000_000_000L), target.style().property("transition-duration", List.class));
            runtime.resize(100, 80);
            assertEquals(List.of(200_000_000L), target.style().property("transition-duration", List.class));
            assertEquals(List.of("opacity"), target.style().property("transition-property", List.class));
            runtime.resize(101, 80);
            assertEquals(List.of(1_000_000_000L), target.style().property("transition-duration", List.class));
        }
    }

    @Test
    void malformedSelectorsAndUnsupportedRulesAreIsolatedWithinTheirBlock() {
        UiStyle style = computedStyle(Ui.row(), GcssStyleSheet.parse("""
            @import 'ignored';
            @unknown { row { color: #ff0000; } }
            @media (width: invalid) { row { color: #ff0000; } }
            @media (min-width: 100px) {
                row, :unknown { color: #ff0000; }
                row { background-color: #123456; }
            }
            } row { padding: 3px; }
            """));
        assertNull(style.textColor());
        assertEquals(0xff123456, style.backgroundColor());
        assertEquals(Length.px(3), style.layoutStyle().paddingLeft());
        assertThrows(IllegalArgumentException.class,
            () -> new GcssParser().strict(true).parse("@media (width: invalid) { row { color: red; } }"));
    }

    @Test
    void preservesDeclarationOrderAcrossShorthandAndLonghand() {
        GcssStyleSheet sheet = GcssStyleSheet.parse("""
            button { padding: 1px 2px; padding-left: 9px; }
            button { padding-left: 7px; padding: 3px 4px; }
            """);
        UiStyle style = computedStyle(Ui.button("Save"), sheet);
        assertEquals(Length.px(4), style.layoutStyle().paddingLeft());
    }

    @Test
    void unmatchedSelectorsLeaveDefaultsAlone() {
        UiStyle style = computedStyle(Ui.row(), GcssStyleSheet.parse("button { color: #ffffff; }"));
        assertNull(style.textColor());
    }

    @Test
    void universalRuleMatchesNodesWithoutClassesOrIds() {
        GcssStyleSheet sheet = GcssStyleSheet.parse("* { color: #111111; } button { color: #222222; }");
        assertEquals(0xff111111, computedStyle(Ui.row(), sheet).textColor());
    }

    @Test
    void removedSelectorsRejectInStrictModeAndSkipTheWholeRuleByDefault() {
        for (String selector : List.of(
                "[role^ =a]", "[role!=a]", "[role~=]", "[role i]", "[role=a x]", "[role='a' i s]")) {
            String gcss = "@media screen {\nrow, " + selector + " { color: red; }\nrow { background: blue; } }";
            assertThrows(IllegalArgumentException.class, () -> new GcssParser().strict(true).parse(gcss), selector);
            var diagnostics = new java.util.ArrayList<GcssDiagnostic>();
            var sheet = new GcssParser().onDiagnostic(diagnostics::add).parse(gcss);
            assertEquals(1, diagnostics.size(), selector);
            assertEquals(2, diagnostics.get(0).line(), selector);
            UiStyle style = computedStyle(Ui.row(), sheet);
            assertNull(style.textColor(), selector);
            assertEquals(0xff0000ff, style.backgroundColor(), selector);
        }
    }

    @Test
    void rejectsInvalidCompoundsCombinatorsGroupsAndPseudoElements() {
        for (String selector : List.of("button#first#second", "button#", ".-", "panel >", "> button", "panel >> button",
                "panel + ~ button", "button,", ",button", "button,,panel", "button:pressed", "input:placeholder",
                "button::part()", ":is(button,)", "button[role*=]", ":nth-child(2n+-2)", ":not(::part(icon))",
                "input::before", "input::placeholder:focus", "input::placeholder.foo", "input::placeholder button")) {
            IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> new GcssParser().strict(true).parse("\n" + selector + " { color: #fff; }"), selector);
            assertTrue(error.getMessage().contains("line 2, column 1"), error.getMessage());
        }
    }

    @Test
    void reportsStrayClosingBraceAtSelectorStart() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
            () -> new GcssParser().strict(true).parse("/* preface */\n}\nbutton { color: #ffffff; }"));

        assertTrue(error.getMessage().contains("Unexpected '}'"));
        assertTrue(error.getMessage().contains("line 2, column 1"), error.getMessage());
    }

    @Test
    void parsesUtf8StyleSheetFromPath(@TempDir Path directory) throws Exception {
        for (String name : List.of("theme.gcss", "theme.css")) {
            Path file = directory.resolve(name);
            Files.writeString(file, "/* 保存 */ button#save.primary { background-color: #123456; }");
            UiStyle style = computedStyle(Ui.button("Save").id("save").addClass("primary"), new GcssParser().parse(file));
            assertEquals(0xff123456, style.backgroundColor(), name);
        }
    }

    @Test
    void cascadesManyMatchingRulesBySpecificityAndSourceOrder() {
        String gcss = "#target { width: 2px; height: 3px; }\n".repeat(1000)
            + "#target { width: 5px; }\n"
            + "* { width: 1px; height: 1px; }\n".repeat(1000);
        UiStyle style = computedStyle(Ui.button("Save").id("target"), GcssStyleSheet.parse(gcss));
        assertEquals(5f, style.layoutStyle().width().pixels());
        assertEquals(3f, style.layoutStyle().height().pixels());
    }
}
