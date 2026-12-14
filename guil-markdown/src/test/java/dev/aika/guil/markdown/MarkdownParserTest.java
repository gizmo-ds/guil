package dev.aika.guil.markdown;

import dev.aika.guil.markdown.MarkdownBlock.Table.Alignment;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static dev.aika.guil.markdown.MarkdownBlock.*;
import static dev.aika.guil.markdown.MarkdownInline.*;
import static org.junit.jupiter.api.Assertions.*;

class MarkdownParserTest {
    @Test
    void headingsParagraphBreaksAndRules() {
        assertEquals(List.of(
            new Heading(1, List.of(new Text("合成 #1"))),
            paragraph("first second\nthird\nlast"), new Divider(),
            new Heading(6, List.of(new Text("C#"))), new Divider(), paragraph("#tag")
        ), Markdown.parse("# 合成 #1 ##\r\nfirst\r\nsecond  \r\nthird\\\nlast\n---\n###### C#\n* * *\n#tag").blocks());
        assertTrue(Markdown.parse("\n \t").blocks().isEmpty());
    }

    @Test
    void blockMarkersUseAsciiWhitespaceAndAtMostThreeLeadingSpaces() {
        assertEquals(List.of(paragraph("　# 标题　 #　标题 末尾　"),
                new Heading(1, List.of(new Text("标题　"))), paragraph("a # b *** - c > d")),
            Markdown.parse("　# 标题　\n#　标题\n末尾　\n   #\t标题　\na\n    # b\n    ***\n    - c\n\t> d").blocks());
        var table = (Table) Markdown.parse("| H |\n| --- |\n| 　内容　 |").blocks().get(0);
        assertEquals(paragraph("　内容　"), table.rows().get(1).get(0));
    }

    @Test
    void deeplyIndentedFencesRemainInsideCode() {
        assertEquals(List.of(new CodeBlock("", "A\n    ```\nB\n\t```"), paragraph("after")),
            Markdown.parse("```\nA\n    ```\nB\n\t```\n   ````\t\nafter").blocks());
        assertEquals(List.of(new CodeBlock("lang", "    ~~~\nend")),
            Markdown.parse("~~~lang\n    ~~~\nend\n~~~").blocks());
    }

    @Test
    void emptyMarkersCannotInterruptParagraphsButStillCountWithinLists() {
        assertEquals(List.of(paragraph("A + *\n2. B"),
                new ListBlock(2, List.of(Markdown.parse("second"), Markdown.parse(""), Markdown.parse("fourth")))),
            Markdown.parse("A\n+\n*  \n2.\t\nB\n2. second\n3.\n4. fourth").blocks());
    }

    @Test
    void underscoreDividersRequireThreeMatchingMarksOnTheirOwnLine() {
        assertEquals(List.of(paragraph("before"), new Divider(), new Divider(), paragraph("__ a___b _-_")),
            Markdown.parse("before\n___\n  _ _ _ _\n__\na___b\n_-_").blocks());
    }

    @Test
    void nestedStylesLiteralCodeEscapesAndResourceIds() {
        var content = ((Paragraph) Markdown.parse("**获得 *强化* 和 `*物品*`** ~~旧~~ \\* source_files").blocks().get(0)).content();
        assertEquals(List.of(new Styled(Style.STRONG, List.of(new Text("获得 "),
                new Styled(Style.EMPHASIS, List.of(new Text("强化"))), new Text(" 和 "), new Code("*物品*"))),
            new Text(" "), new Styled(Style.STRIKETHROUGH, List.of(new Text("旧"))),
            new Text(" * source_files")), content);
    }

    @Test
    void unmatchedEmphasisLeavesBothClosingStarsForStrong() {
        assertEquals(List.of(new Paragraph(List.of(
            new Styled(Style.STRONG, List.of(new Text("hello *world"))), new Text("!")))),
            Markdown.parse("**hello *world**!").blocks());
        assertEquals(List.of(new Paragraph(List.of(new Styled(Style.STRONG, List.of(
            new Text("hello "), new Styled(Style.EMPHASIS, List.of(new Text("world")))))))),
            Markdown.parse("**hello *world***").blocks());
    }

    @Test
    void unclosedStylesInLinkLabelsBecomeLiteralText() {
        assertEquals(List.of(new Paragraph(List.of(
            new Link(List.of(new Text("file*.txt")), "https://example.com"), new Text(" "),
            new Link(List.of(new Text("a~~b")), "url")))),
            Markdown.parse("[file*.txt](https://example.com) [a~~b](url)").blocks());
    }

    @Test
    void outerStyleClosesAcrossOneOrMoreUnmatchedDelimiters() {
        assertEquals(List.of(new Paragraph(List.of(
            new Styled(Style.STRONG, List.of(new Text("hello ~~world"))), new Text(" "),
            new Styled(Style.STRIKETHROUGH, List.of(new Text("hello *world"))), new Text(" "),
            new Styled(Style.EMPHASIS, List.of(new Text("hello **world"))), new Text(" "),
            new Styled(Style.STRONG, List.of(new Text("a *b *c")))))),
            Markdown.parse("**hello ~~world** ~~hello *world~~ *hello **world* **a *b *c**").blocks());
    }

    @Test
    void styleRecoveryStopsAtTheNearestLabelAndPreservesCompletedChildren() {
        var link = new Link(List.of(new Text("a** *b "), new Code("c")), "url");
        assertEquals(List.of(new Paragraph(List.of(new Styled(Style.STRONG,
            List.of(new Text("see "), link, new Text(" now")))))),
            Markdown.parse("**see [a** *b `c`](url) now**").blocks());
        assertEquals(List.of(new Paragraph(List.of(new Link(List.of(new Text("use [a*b] now")), "url")))),
            Markdown.parse("[use [a*b] now](url)").blocks());
    }

    @Test
    void tripleStarsOpenAndCloseInsideEmphasis() {
        assertEquals(List.of(new Paragraph(List.of(new Styled(Style.EMPHASIS, List.of(
            new Text("hello "), new Styled(Style.STRONG, List.of(new Text("world")))))))),
            Markdown.parse("*hello **world***").blocks());
        var both = new Styled(Style.STRONG, List.of(new Styled(Style.EMPHASIS, List.of(new Text("both")))));
        assertEquals(List.of(new Paragraph(List.of(new Styled(Style.EMPHASIS,
            List.of(new Text("before "), both, new Text(" after")))))),
            Markdown.parse("*before ***both*** after*").blocks());
    }

    @Test
    void keyNamesDoNotConsumeSurroundingEmphasisOrLaterLinks() {
        assertEquals(List.of(new Paragraph(List.of(
            new Styled(Style.STRONG, List.of(new Text("[Shift]"))), new Text(" + "),
            new Link(List.of(new Text("[R]")), "page:recipes")))),
            Markdown.parse("**[Shift]** + [[R]](page:recipes)").blocks());
    }

    @Test
    void nestedLinksKeepOnlyTheInnerTargetEvenThroughStyles() {
        var inner = new Link(List.of(new Text("inner")), "u1");
        assertEquals(List.of(new Paragraph(List.of(new Text("[outer "), inner, new Text("](u2) "),
            new Link(List.of(new Text("next")), "u3")))),
            Markdown.parse("[outer [inner](u1)](u2) [next](u3)").blocks());
        assertEquals(List.of(new Paragraph(List.of(new Text("["),
            new Styled(Style.STRONG, List.of(inner)), new Text("](u2)")))),
            Markdown.parse("[**[inner](u1)**](u2)").blocks());
    }

    @Test
    void inlineImagesDifferFromEscapedExclamationsAndStandaloneBlocks() {
        var link = new Link(List.of(new Text("url")), "u");
        var image = new InlineImage(link.label(), "u");
        assertEquals(List.of(new Paragraph(List.of(new Text("注意"), image, new Text(" / !"), link,
            new Text(" / "), image)), new Image("url", "u")),
            Markdown.parse("注意![url](u) / \\![url](u) / ![url](u)\n![url](u)").blocks());
        assertEquals(List.of(new Paragraph(List.of(image, new Text(" "), new InlineImage(List.of(), "v")))),
            Markdown.parse("![url](u) ![](v)").blocks());
        assertEquals(List.of(new Paragraph(List.of(new Link(List.of(image), "page:guide")))),
            Markdown.parse("[![url](u)](page:guide)").blocks());
    }

    @Test
    void linksAndStandaloneImagesKeepTheirTargets() {
        assertEquals(List.of(new Paragraph(List.of(new Link(List.of(new Styled(Style.STRONG,
            List.of(new Text("A")))), "page:guide(a)"), new Text(" / "),
            new Link(List.of(new Text("B")), "file:src/main_file"))),
            new Image("配方", "assets/main_file.png")),
            Markdown.parse("[**A**](page:guide(a)) / [B](file:src/main_file)\n![配方](assets/main_file.png)").blocks());
    }

    @Test
    void destinationsDecodeEscapedPunctuationAndTrimOnlyOutsidePadding() {
        assertEquals(List.of(new Paragraph(List.of(
            new Link(List.of(new Text(" guide ")), "a)b"), new Text(" / "),
            new Link(List.of(new Text("x")), "page:(ore)*"), new Text(" / "),
            new InlineImage(List.of(new Text("icon")), "asset:a b"))),
            new Image("icon", "a)b"), new Image("icon", "asset:one (red) > two")),
            Markdown.parse("[ guide ]( a\\)b ) / [x](\tpage:\\(ore\\)\\*\t) / ![icon](<asset:a b>)\n"
                + "![icon](a\\)b)\n![icon](  <asset:one (red) \\> two> )").blocks());
        assertEquals(List.of(new Paragraph(List.of(new Link(List.of(new Text(" ")), ""),
                new Text(" "), new Link(List.of(new Text("x")), "url")))),
            Markdown.parse("[ ](<>) [x](<url>)").blocks());
    }

    @Test
    void malformedDestinationsCannotSwallowAFollowingLink() {
        String bad = "[x](a b) [x](<a> extra) [x](a[b]) [x](<a) [x](u \"title\") ";
        assertEquals(List.of(new Paragraph(List.of(new Text(bad), new Link(List.of(new Text("ok")), "v")))),
            Markdown.parse(bad + "[ok]( v )").blocks());
        assertEquals(List.of(new Image("a](b", "a)b"), new Image("a](b", "a ) b")),
            Markdown.parse("![a](b](a\\)b)\n![a](b](<a ) b>)").blocks());
    }

    @Test
    void imageTargetFollowsTheWholeAltText() {
        assertEquals(List.of(new Image("a](b", "asset:icon(2)"),
                new Image("see [guide](page:start)", "asset:icon"),
                new Image("a](b", "asset:x](v2).png")),
            Markdown.parse("![a](b](asset:icon(2))\n![see [guide](page:start)](asset:icon)\n"
                + "![a\\](b](asset:x](v2).png)").blocks());
    }

    @Test
    void trailingGreaterThanDoesNotForceAnAngleDelimitedImageTarget() {
        assertEquals(List.of(new Image("a](b", "asset:foo>"), new Image("a](b", "a>"),
                new Image("a](b", "icon(2)>"), new Image("a](b", "x](y>")),
            Markdown.parse("![a](b](asset:foo>)\n![a](b](a\\>)\n"
                + "![a](b](icon(2)> )\n![a](b]( <x](y\\>> )").blocks());
    }

    @Test
    void escapedClosingBracketAndInvalidTargetsStayInText() {
        assertEquals(List.of(paragraph("![alt](url) ![alt](a b) ![alt](a(b)")),
            Markdown.parse("![alt\\](url)\n![alt](a b)\n![alt](a(b)").blocks());
    }

    @Test
    void adjacentImagesAndLinksStayInTheirOwnTableCells() {
        var table = assertInstanceOf(Table.class, Markdown.parse("""
            A | B
            --- | ---
            ![one](first) | ![two](second)
            See ![one](first) | [two](second)
            """).blocks().get(0));
        var first = new InlineImage(List.of(new Text("one")), "first");
        var second = new InlineImage(List.of(new Text("two")), "second");
        assertEquals(List.of(new Paragraph(List.of(first)), new Paragraph(List.of(second))), table.rows().get(1));
        assertEquals(new Paragraph(List.of(new Text("See "), first)), table.rows().get(2).get(0));
        assertEquals(new Paragraph(List.of(new Link(List.of(new Text("two")), "second"))), table.rows().get(2).get(1));
    }

    @Test
    void fencesPreserveIndentationBlankLinesAndShorterFences() {
        assertEquals(List.of(new CodeBlock("java", "  *foo*  \n\n```\n# title"), new CodeBlock("", "> open")),
            Markdown.parse("````java\n  *foo*  \n\n```\n# title\n````\n~~~\n> open").blocks());
    }

    @Test
    void backticksInFenceInfoLeaveTheLineForInlineParsing() {
        assertEquals(List.of(new Paragraph(List.of(new Code("code"))), new Heading(1, List.of(new Text("Next"))),
                paragraph("```lang`option"), new CodeBlock("lang`option", "body")),
            Markdown.parse("```code```\n# Next\n```lang`option\n~~~lang`option\nbody\n~~~").blocks());

        var blocks = Markdown.parse("A | B\n--- | ---\n```x|y``` | value\n```lang|opt\nbody\n```").blocks();
        var table = assertInstanceOf(Table.class, blocks.get(0));
        assertEquals(List.of(new Paragraph(List.of(new Code("x|y"))), paragraph("value")), table.rows().get(1));
        assertEquals(new CodeBlock("lang|opt", "body"), blocks.get(1));
    }

    @Test
    void indentedFencesRemoveAtMostTheOpeningIndentFromEachLine() {
        assertEquals(List.of(new CodeBlock("java", "\nfirst  \n  second\nthird\n\tfourth\n"), paragraph("after")),
            Markdown.parse("  ```java\n \n  first  \n    second\n third\n\tfourth\n\n ```\nafter").blocks());
        assertEquals(List.of(new Quote(new MarkdownDocument(List.of(new CodeBlock("", "  body"))))),
            Markdown.parse(">   ~~~\n>     body\n> ~~~").blocks());
    }

    @Test
    void listIndentationUsesColumnsAndTheActualMarkerPadding() {
        var siblings = new ListBlock(null, List.of(Markdown.parse("a"), Markdown.parse("b")));
        assertEquals(List.of(siblings), Markdown.parse("-    a\n  - b").blocks());
        assertEquals(List.of(siblings), Markdown.parse("- a\n - b").blocks());
        assertEquals(List.of(new ListBlock(1, siblings.items())), Markdown.parse("1. a\n 2. b").blocks());
        assertEquals(Markdown.parse("- a\n  - b"), Markdown.parse("- a\n\t- b"));
        assertEquals(Markdown.parse("1. a\n   - b"), Markdown.parse("1.\ta\n\t- b"));
        assertEquals(List.of(new ListBlock(null, List.of(Markdown.parse("foo"))), paragraph("bar")),
            Markdown.parse("-    foo\n\n  bar").blocks());
        assertEquals(List.of(new ListBlock(null, List.of(Markdown.parse("foo\n\nbar")))),
            Markdown.parse("  - foo\n\n\tbar").blocks());
    }

    @Test
    void quoteAndListRequireExplicitContinuation() {
        var blocks = Markdown.parse("> 3. first\n>    next\n>    - sub\n> 4. second\noutside\n+ a\n* b\n- c\n- - -").blocks();
        var quote = (Quote) blocks.get(0);
        var ordered = (ListBlock) quote.body().blocks().get(0);
        assertEquals(3, ordered.start());
        assertEquals(2, ordered.items().size());
        assertEquals(List.of(paragraph("first next"), new ListBlock(null, List.of(Markdown.parse("sub")))),
            ordered.items().get(0).blocks());
        assertEquals(paragraph("outside"), blocks.get(1));
        assertEquals(3, ((ListBlock) blocks.get(2)).items().size());
        assertEquals(new Divider(), blocks.get(3));
    }

    @Test
    void tablesKeepInlineMarkupAndDistinguishLiteralPipes() {
        var blocks = Markdown.parse("""
            Before
            | Name | Value | Link |
            | :--- | :---: | ---: |
            A\\|B | `x|y` | [**go**](page:help)
            | short ||
            | a | b | c | ignored |
            # After | table
            """).blocks();
        assertEquals(paragraph("Before"), blocks.get(0));
        var table = (Table) blocks.get(1);
        assertEquals(List.of(Alignment.LEFT, Alignment.CENTER, Alignment.RIGHT), table.alignments());
        assertEquals(List.of(paragraph("Name"), paragraph("Value"), paragraph("Link")), table.rows().get(0));
        assertEquals(List.of(paragraph("A|B"), new Paragraph(List.of(new Code("x|y"))),
            new Paragraph(List.of(new Link(List.of(new Styled(Style.STRONG, List.of(new Text("go")))), "page:help")))),
            table.rows().get(1));
        assertEquals(List.of(paragraph("short"), new Paragraph(List.of()), new Paragraph(List.of())), table.rows().get(2));
        assertEquals(List.of(paragraph("a"), paragraph("b"), paragraph("c")), table.rows().get(3));
        assertThrows(UnsupportedOperationException.class, table.rows().get(0)::clear);
        assertEquals(new Heading(1, List.of(new Text("After | table"))), blocks.get(2));
    }

    @Test
    void onlyTableCodeConsumesEscapesBeforePipes() {
        var blocks = Markdown.parse("`a\\|b` | B\n--- | ---\n``a`\\|b|c\\*`` | `\\|`\n\n`a\\|b`").blocks();
        var table = assertInstanceOf(Table.class, blocks.get(0));
        assertEquals(new Paragraph(List.of(new Code("a|b"))), table.rows().get(0).get(0));
        assertEquals(List.of(new Paragraph(List.of(new Code("a`|b|c\\*"))),
            new Paragraph(List.of(new Code("|")))), table.rows().get(1));
        assertEquals(new Paragraph(List.of(new Code("a\\|b"))), blocks.get(1));
    }

    @Test
    void tablePipesInsideCodeUseMatchingBacktickRuns() {
        var blocks = Markdown.parse("""
            | ``a`b|c`` | Header |
            | --- | --- |
            | ``a```b|c`` | next |
            | ```a``|b``` | last |
            | ``open` | separate |
            """).blocks();
        var table = assertInstanceOf(Table.class, blocks.get(0));
        assertEquals(List.of(new Paragraph(List.of(new Code("a`b|c"))), paragraph("Header")), table.rows().get(0));
        assertEquals(List.of(new Paragraph(List.of(new Code("a```b|c"))), paragraph("next")), table.rows().get(1));
        assertEquals(List.of(new Paragraph(List.of(new Code("a``|b"))), paragraph("last")), table.rows().get(2));
        assertEquals(List.of(paragraph("``open`"), paragraph("separate")), table.rows().get(3));
    }

    @Test
    void codeSpansKeepWhitespaceAndBackslashesAcrossSourceLines() {
        assertEquals(List.of(new Paragraph(List.of(new Code("a   b"), new Text(" / "), new Code("a\\ b"),
                new Text(" / "), new Code("a    b"), new Text("\nnext")))),
            Markdown.parse("`a  \nb` / `a\\\nb` / `` a \r\n  b ``  \n  next").blocks());
        assertEquals(List.of(new Paragraph(List.of(new Code("x"), new Text(" "), new Code("   ")))),
            Markdown.parse("`\nx\n` `  \n`").blocks());
        assertEquals(List.of(paragraph("`open\na\\ b\nc d")),
            Markdown.parse("`open\\\n  a\\\\\nb  \n\tc \n d").blocks());
    }

    @Test
    void aLineBreakCanPadButCannotSplitAnAngleDestination() {
        assertEquals(List.of(new Paragraph(List.of(new Text("[a](<two lines>) "),
                new Link(List.of(new Text("b")), "two words")))),
            Markdown.parse("[a](<two\nlines>) [b](\n  <two words>\n)").blocks());
    }

    @Test
    void multiBacktickCodeKeepsInteriorTicksAndStripsOnePaddingSpacePerSide() {
        assertEquals(List.of(new Paragraph(List.of(new Code("a`b"), new Text(" / "),
            new Code("a`b"), new Text(" / "), new Code("`x`")))),
            Markdown.parse("``a`b`` / `` a`b `` / `` `x` ``").blocks());
        assertEquals(List.of(new Paragraph(List.of(new Code("   "), new Text(" / "),
            new Code(" a "), new Text(" / "), new Code(" b")))),
            Markdown.parse("`   ` / `  a  ` / ` b`").blocks());
    }

    @Test
    void unmatchedBacktickRunLeavesLaterCodeIntact() {
        assertEquals(List.of(new Paragraph(List.of(new Text("``open "), new Code("a|b"), new Text(" `")))),
            Markdown.parse("``open `a|b` \\`").blocks());
    }

    @Test
    void standaloneImageWithAPipeEndsTheTableWithoutABlankLine() {
        var blocks = Markdown.parse("""
            A | B
            --- | ---
            ![icon](assets/icon.png) | label
            ![left | right](assets/pair.png)
            """).blocks();
        var table = assertInstanceOf(Table.class, blocks.get(0));
        assertEquals(2, table.rows().size());
        assertEquals(paragraph("label"), table.rows().get(1).get(1));
        assertEquals(new Image("left | right", "assets/pair.png"), blocks.get(1));
    }

    @Test
    void pipeInImageTargetDoesNotTurnTheImageIntoATableHeader() {
        assertEquals(List.of(new Image("icon", "asset:a|b"), paragraph("--- | ---")),
            Markdown.parse("![icon](asset:a|b)\n--- | ---").blocks());
    }

    @Test
    void tablePreservesUnspecifiedAndExplicitAlignment() {
        var table = (Table) Markdown.parse("A | B | C | D\n--- | :--- | :---: | ---:").blocks().get(0);
        assertEquals(List.of(Alignment.NONE, Alignment.LEFT, Alignment.CENTER, Alignment.RIGHT), table.alignments());
    }

    @Test
    void tableLimitsOnlyDataColumnsAndStopsBeforeExceedingItsPaddingBudget() {
        assertEquals(List.of(paragraph("A | B | C --- | ---")), Markdown.parse("A | B | C\n--- | ---").blocks());
        String header = "| Name" + " | Value".repeat(64) + "\n" + "| ---".repeat(65) + "\n";
        var blocks = Markdown.parse(header + "| short\n".repeat(64) + "| next").blocks();
        var table = (Table) blocks.get(0);
        assertEquals(65, table.rows().size());
        assertEquals(new Paragraph(List.of()), table.rows().get(64).get(64));
        assertEquals(paragraph("| next"), blocks.get(1));
    }

    @Test
    void tableSeparatorAllowsAtMostThreeSpacesAndNoLeadingTabs() {
        assertInstanceOf(Table.class, Markdown.parse("A | B\n   --- | ---").blocks().get(0));
        for (String indent : List.of("    ", "\t", " \t")) {
            assertEquals(List.of(paragraph("A | B --- | ---")),
                Markdown.parse("A | B\n" + indent + "--- | ---").blocks());
        }
    }

    @Test
    void onlyMarkersAtBlockIndentationInterruptTableRows() {
        String header = "A | B\n--- | ---\n";
        for (String row : List.of("> a | b", "# a | b", "~~~a | b", "![a|b](u)", "- a | b")) {
            var blocks = Markdown.parse(header + "   " + row).blocks();
            assertEquals(2, blocks.size(), row);
            assertEquals(1, assertInstanceOf(Table.class, blocks.get(0)).rows().size(), row);
            for (String indent : List.of("    ", "\t", " \t")) {
                var table = assertInstanceOf(Table.class, Markdown.parse(header + indent + row).blocks().get(0));
                assertEquals(2, table.rows().size(), indent + row);
                int pipe = row.indexOf('|');
                assertEquals(List.of(paragraph(row.substring(0, pipe).trim()), paragraph(row.substring(pipe + 1).trim())),
                    table.rows().get(1), indent + row);
            }
        }
    }

    @Test
    void tableNeedsMatchingSeparatorAndDoesNotConsumeOrdinaryBlocks() {
        assertEquals(List.of(paragraph("A | B --- | --- | ---"), paragraph("A | B --- | text"),
                paragraph("A | B"), new Divider(), new CodeBlock("", "A | B\n--- | ---")),
            Markdown.parse("A | B\n--- | --- | ---\n\nA | B\n--- | text\n\nA | B\n---\n```\nA | B\n--- | ---\n```").blocks());
        var quote = (Quote) Markdown.parse("> A | B\n> --- | ---\n> x | y\n> next").blocks().get(0);
        assertInstanceOf(Table.class, quote.body().blocks().get(0));
        assertEquals(paragraph("next"), quote.body().blocks().get(1));
    }

    @Test
    void unsupportedAndMalformedSyntaxStaysReadable() {
        String literal = "<b>text</b> [id]: page:guide [broken](url **open `tick";
        assertEquals(List.of(paragraph("Title ==="), paragraph("plain"), paragraph(literal)),
            Markdown.parse("Title\n===\n\n    plain\n\n" + literal).blocks());
        String deep = ">".repeat(10000) + "[".repeat(10000) + "end";
        assertDoesNotThrow(() -> Markdown.render(deep));
    }

    @Test
    void documentAndInlineListsAreSnapshots() {
        var inlines = new ArrayList<MarkdownInline>(List.of(new Text("original")));
        var blocks = new ArrayList<MarkdownBlock>(List.of(new Paragraph(inlines)));
        var doc = new MarkdownDocument(blocks);
        inlines.clear();
        blocks.clear();
        assertEquals(Markdown.parse("original"), doc);
        assertThrows(UnsupportedOperationException.class, doc.blocks()::clear);
        assertThrows(UnsupportedOperationException.class, ((Paragraph) doc.blocks().get(0)).content()::clear);
    }

    private static Paragraph paragraph(String text) { return new Paragraph(List.of(new Text(text))); }
}
