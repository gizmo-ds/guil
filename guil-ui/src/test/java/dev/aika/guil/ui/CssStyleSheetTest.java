package dev.aika.guil.ui;

import dev.aika.guil.Length;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CssStyleSheetTest {
    @Test
    void appliesMatchingRulesBySpecificityAndSourceOrder() {
        CssStyleSheet sheet = new CssParser().parse("""
            * { color: #010203; }
            button { color: #111111; }
            .primary { color: #222222; }
            button.primary { color: #333333; }
            #save { color: #444444; }
            button#save.primary { color: #555555; }
            #save { background-color: #abcdef; }
            """);

        UiStyle.Builder builder = UiStyle.builder();
        sheet.styleFor("button#save.primary").accept(builder);
        UiStyle style = builder.build();

        assertEquals(0xff555555, style.textColor());
        assertEquals(0xffabcdef, style.backgroundColor());
    }

    @Test
    void selectorGroupsUseTheStrongestSelectorThatActuallyMatches() {
        CssStyleSheet sheet = new CssParser().parse("""
            #save { color: #111111; }
            .primary, #other { color: #222222; }
            """);

        UiStyle.Builder builder = UiStyle.builder();
        sheet.styleFor("button#save.primary").accept(builder);

        assertEquals(0xff111111, builder.build().textColor());
    }

    @Test
    void laterRulesWinWhenSpecificityTies() {
        CssStyleSheet sheet = new CssParser().parse("""
            .primary { color: #111111; }
            .primary { color: #222222; }
            """);
        UiStyle.Builder builder = UiStyle.builder();
        sheet.styleFor("button.primary").accept(builder);

        assertEquals(0xff222222, builder.build().textColor());
    }

    @Test
    void preservesDeclarationOrderAcrossShorthandAndLonghand() {
        CssStyleSheet sheet = new CssParser().parse("""
            button { padding: 1px 2px; padding-left: 9px; }
            button { padding-left: 7px; padding: 3px 4px; }
            """);

        UiStyle.Builder builder = UiStyle.builder();
        sheet.styleFor("button").accept(builder);

        assertEquals(Length.px(4), builder.build().layoutStyle().paddingLeft());
    }

    @Test
    void unmatchedSelectorsLeaveBuilderDefaultsAlone() {
        CssStyleSheet sheet = new CssParser().parse("button { color: #ffffff; }");
        UiStyle.Builder builder = UiStyle.builder();
        sheet.styleFor("label").accept(builder);

        assertNull(builder.build().textColor());
    }

    @Test
    void starTargetMatchesOnlyUniversalRule() {
        CssStyleSheet sheet = new CssParser().parse("* { color: #111111; } button { color: #222222; }");
        UiStyle.Builder builder = UiStyle.builder();
        sheet.styleFor("*").accept(builder);

        assertEquals(0xff111111, builder.build().textColor());
        assertThrows(IllegalArgumentException.class, () -> sheet.styleFor(""));
    }

    @Test
    void rejectsMultipleIdsInSelectorsAndTargets() {
        assertThrows(IllegalArgumentException.class,
            () -> new CssParser().parse("button#first#second { color: #ffffff; }"));
        CssStyleSheet sheet = new CssParser().parse("* { color: #ffffff; }");
        assertThrows(IllegalArgumentException.class, () -> sheet.styleFor("button#first#second"));
    }

    @Test
    void reportsStrayClosingBraceAtSelectorStart() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
            () -> new CssParser().parse("/* preface */\n}\nbutton { color: #ffffff; }"));

        assertTrue(error.getMessage().contains("Unexpected '}'"));
        assertTrue(error.getMessage().contains("line 2, column 1"), error.getMessage());
    }

    @Test
    void parsesUtf8StyleSheetFromPath(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("theme.css");
        Files.writeString(file, "button#save.primary { background-color: #123456; }");

        UiStyle.Builder builder = UiStyle.builder();
        new CssParser().parse(file).styleFor("button#save.primary").accept(builder);

        assertEquals(0xff123456, builder.build().backgroundColor());
    }

    @Test
    void cascadesManyMatchingRulesBySpecificityAndSourceOrder() {
        String css = "#target { width: 2px; height: 3px; }\n".repeat(1000)
            + "#target { width: 5px; }\n"
            + "* { width: 1px; height: 1px; }\n".repeat(1000);
        CssStyleSheet sheet = new CssParser().parse(css);

        UiStyle.Builder builder = UiStyle.builder();
        sheet.styleFor("button#target").accept(builder);
        assertEquals(5f, builder.build().layoutStyle().width().pixels());
        assertEquals(3f, builder.build().layoutStyle().height().pixels());
    }
}
