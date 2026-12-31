package dev.aika.guil.markdown;

import dev.aika.guil.Size;
import dev.aika.guil.ui.*;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class MarkdownRendererTest implements PaintCanvas {
    private static final MarkdownTheme TABLE_THEME = MarkdownTheme.builder().tableBorderColor(0xFF8794A8)
        .tableCellPadding(3, 5).tableCellMaxWidth(240).build();
    private final List<TextSpan> painted = new ArrayList<>();
    private final Map<String, Integer> textX = new HashMap<>();
    private final Map<String, Integer> textColors = new HashMap<>();
    private final List<Integer> fills = new ArrayList<>();
    private final UiHost host = () -> text -> new Size(text.codePointCount(0, text.length()) * 5, 9);

    @Test
    void defaultRenderingPreservesContentWithoutFormattingOrFills() {
        var doc = Markdown.parse("# Guide\n**a *b*** ~~c~~ [d](page:d) `e`\n> note\n---\n![recipe](recipe:test)");
        var first = Markdown.render(doc);
        var second = Markdown.render(doc);
        assertNotSame(first.children().get(0), second.children().get(0));
        try (var runtime = new UiRuntime(scope -> Ui.scroll(first), host, 180, 200)) {
            runtime.render(this);
            for (String label : List.of("Guide", "b", "c", "d", "e", "note", "recipe")) {
                assertEquals(TextSpan.of(label), span(label));
                assertEquals(textColors.get("note"), textColors.get(label));
            }
            assertTrue(fills.isEmpty());
            assertTrue(first.children().get(1).children().isEmpty());
            assertEquals(0, textX.get("note"));
            assertEquals(4 * 9, first.bounds().height());
        }
    }

    @Test
    void inlineSelectorsComposeAndRestyleWithoutChangingSourceSpansOrAddingNodes() {
        var doc = Markdown.parse("""
            # [Heading](page)
            **a *b*** ~~c~~ [d `e`](link) plain

            | *Header* |
            | --- |
            | **Cell** |
            """);
        var sheet = GcssStyleSheet.parse("""
            markdown { color: #123456; --accent: #eedd00; }
            markdown.active strong { font-weight: bold; color: var(--accent); }
            markdown.active em { font-style: italic; }
            markdown.active del { color: #334455; text-decoration: line-through; }
            markdown.active a { color: #8899aa; }
            markdown.active code { color: #55cc77; }
            markdown.active p > a > code { font-weight: bold; }
            """);
        for (UiNode page : List.of(Markdown.render(doc), Markdown.renderVirtual(doc))) {
            page.styleSheet(sheet).style(s -> s.fill());
            try (var runtime = new UiRuntime(scope -> page, host, 200, 120)) {
                page.addClass("active");
                painted.clear();
                textColors.clear();
                fills.clear();
                runtime.render(this);
                assertEquals(0xFF8899AA, textColors.get("Heading"));
                assertTrue(span("b").bold() && span("b").italic());
                assertEquals(0xFFEEDD00, textColors.get("b"));
                assertEquals(0xFF334455, textColors.get("c"));
                assertTrue(fills.contains(0xFF334455));
                assertEquals(0xFF8899AA, textColors.get("d "));
                assertEquals(0xFF55CC77, textColors.get("e"));
                assertTrue(span("e").bold());
                assertEquals(0xFF123456, textColors.get(" plain"));
                assertTrue(span("Header").italic());
                assertFalse(span("Header").bold());
                assertTrue(span("Cell").bold());
                page.removeClass("active");
                painted.clear();
                textColors.clear();
                fills.clear();
                runtime.render(this);
                assertEquals(TextSpan.of("b"), span("b"));
                assertEquals(0xFF123456, textColors.get("e"));
                assertTrue(fills.isEmpty());
            }
        }
    }

    @Test
    void defaultBlocksAndVirtualRowsReserveOnlyTableRuleSpace() {
        var doc = Markdown.parse("Paragraph\n\n## Heading\n\n- Item\n\n```\nLine\n```\n\n| Header |\n| --- |\n| Cell |");
        var page = Markdown.render(doc);
        var virtual = Markdown.renderVirtual(doc).style(s -> s.fill());
        for (UiNode root : List.of(Ui.scroll(page).style(s -> s.fill()), virtual)) {
            try (var runtime = new UiRuntime(scope -> root, host, 180, 120)) {
                textX.clear();
                runtime.render(this);
                // Six text lines, two table edges and one row divider.
                assertEquals(6 * 9 + 3, root == virtual ? virtual.contentHeight() : page.bounds().height());
                assertEquals(5, textX.get("Item"));
                assertEquals(0, textX.get("Line"));
                assertEquals(1, textX.get("Cell"));
                assertTrue(fills.isEmpty());
            }
        }
    }

    @Test
    void semanticSelectorsOverrideThemeDefaultsInRegularAndVirtualDocuments() {
        var doc = Markdown.parse("""
            # *Title* `code`
            ## Two
            ### Three
            #### Four
            ##### Five
            ###### Six
            Plain

            > **Quoted**

            - Bullet
              1. Nested

            ```
            fenced
            ```

            Header | Value
            --- | ---
            Cell | Data
            """);
        var sheet = GcssStyleSheet.parse("""
            markdown { --title: #112233; }
            markdown h1 { color: var(--title); }
            markdown h2 { color: #112242; }
            markdown h3 { color: #112243; }
            markdown h4 { color: #112244; }
            markdown h5 { color: #112245; }
            markdown h6 { color: #112246; }
            markdown p { color: #112255; }
            markdown blockquote p { color: #112266; }
            markdown blockquote > blockquote-bar { background-color: #112277; }
            markdown ul > li > p { color: #112288; }
            markdown li > ol > li > p { color: #112299; }
            markdown pre { background-color: #1122aa; color: #1122bb; }
            markdown table { border-color: #1122cc; color: #1122dd; }
            markdown table th { background-color: #1122ee; }
            """);
        var theme = TABLE_THEME.toBuilder().codeColor(0xFF036597).quoteBarColor(0xFF2468AB).build();
        var renderer = new MarkdownRenderer(theme);
        for (UiNode page : List.of(renderer.render(doc), renderer.renderVirtual(doc))) {
            page.styleSheet(sheet).style(s -> s.fill());
            textColors.clear();
            fills.clear();
            try (var runtime = new UiRuntime(scope -> page, host, 240, 400)) {
                runtime.render(this);
                assertEquals(0xFF112233, textColors.get("Title"));
                assertEquals(theme.codeColor(), textColors.get("code"));
                assertEquals(0xFF112242, textColors.get("Two"));
                assertEquals(0xFF112243, textColors.get("Three"));
                assertEquals(0xFF112244, textColors.get("Four"));
                assertEquals(0xFF112245, textColors.get("Five"));
                assertEquals(0xFF112246, textColors.get("Six"));
                assertEquals(0xFF112255, textColors.get("Plain"));
                assertEquals(0xFF112266, textColors.get("Quoted"));
                assertTrue(fills.contains(0xFF112277));
                assertEquals(0xFF112288, textColors.get("Bullet"));
                assertEquals(0xFF112299, textColors.get("Nested"));
                assertTrue(fills.contains(0xFF1122AA));
                assertEquals(0xFF1122BB, textColors.get("fenced"));
                // Four edges and two internal rules share the table's computed border color.
                assertEquals(6, fills.stream().filter(color -> color == 0xFF1122CC).count());
                assertFalse(fills.contains(theme.tableBorderColor()));
                assertEquals(0xFF1122DD, textColors.get("Cell"));
                assertTrue(fills.contains(0xFF1122EE));
            }
        }
    }

    @Test
    void hostHeadingStylesAndInteractiveLinkColorsSurviveMarkdownDefaultsAndGcss() {
        var theme = MarkdownTheme.builder().linkColor(0xFFDD8833).build();
        var renderer = new MarkdownRenderer(theme) {
            @Override protected UiNode renderText(MarkdownText text) {
                var node = Ui.inlineText(text.content()).scale(text.scale());
                if (text.headingLevel() == 2) node.style(s -> s.textColor(0xFF112233));
                return node;
            }
        };
        var page = renderer.render("# Title\n## *Host* [go](page)").styleSheet(GcssStyleSheet.parse("""
            markdown { gap: 0; }
            markdown > h1, markdown > h2 { color: #4488cc; padding-top: 0; }
            """));
        try (var runtime = new UiRuntime(scope -> page, host, 180, 80)) {
            runtime.render(this);
            assertEquals(0xFF4488CC, textColors.get("Title"));
            assertEquals(0xFF112233, textColors.get("Host"));
            assertEquals(theme.linkColor(), textColors.get("go"));
            var blocks = page.children();
            assertEquals(blocks.get(0).bounds().bottom(), blocks.get(1).bounds().top());
            assertEquals(9, blocks.get(1).bounds().height());
        }
    }

    @Test
    void virtualHeadingsPickUpCurrentStylesOnRemountWithoutReplacingExplicitSpanColors() {
        var theme = MarkdownTheme.builder().headingColor(0xFFAA6622).codeColor(0xFF66AA22).build();
        var view = new MarkdownRenderer(theme).renderVirtual("# *First* `one`\n\n" + "body\n\n".repeat(100) + "# *Last* `two`");
        view.style(s -> s.fill()).styleSheet(GcssStyleSheet.parse("markdown.highlight em { color: #123456; }"));
        try (var runtime = new UiRuntime(scope -> view, host, 200, 64)) {
            runtime.render(this);
            assertEquals(theme.headingColor(), textColors.get("First"));
            view.addClass("highlight");
            view.scrollTo(0, view.maxScrollY());
            runtime.render(this);
            assertEquals(0xFF123456, textColors.get("Last"));
            assertEquals(theme.codeColor(), textColors.get("two"));
            textColors.clear();
            view.scrollTo(0, 0);
            runtime.render(this);
            assertEquals(0xFF123456, textColors.get("First"));
            assertEquals(theme.codeColor(), textColors.get("one"));
            view.removeClass("highlight");
            runtime.render(this);
            assertEquals(theme.headingColor(), textColors.get("First"));
        }
    }

    @Test
    void virtualDocumentsCanBeCreatedDuringResponsiveLayoutAndOnClick() {
        var document = Markdown.parse("# Guide");
        for (UiNode reader : List.of(
                Ui.responsive(size -> Markdown.renderVirtual(document).style(s -> s.fill())),
                Ui.responsiveWidth(width -> Markdown.renderVirtual("# Guide").style(s -> s.height(40))))) {
            try (var runtime = new UiRuntime(scope -> reader, host, 120, 40)) {
                runtime.render(this);
                assertEquals(TextSpan.of("Guide"), span("Guide"));
                painted.clear();
                runtime.resize(80, 40);
                runtime.render(this);
                assertEquals(TextSpan.of("Guide"), span("Guide"));
                painted.clear();
            }
        }
        UiNode page = Ui.column().style(s -> s.fill());
        page.replaceChildren(Ui.button("Open").style(s -> s.fill()).onClick(() ->
            page.replaceChildren(Markdown.renderVirtual(document).style(s -> s.fill()))));
        try (var runtime = new UiRuntime(scope -> page, host, 120, 40)) {
            assertTrue(runtime.mouseDown(10, 10, 0));
            runtime.mouseUp(10, 10, 0);
            runtime.render(this);
            assertEquals(TextSpan.of("Guide"), span("Guide"));
        }
    }

    @Test
    void virtualDocumentBuildsRepeatedBlocksOnlyNearTheViewport() {
        var document = Markdown.parse("start\n\n" + "repeat\n\n".repeat(500) + "**end**");
        var built = new ArrayList<MarkdownBlock>();
        var renderer = new MarkdownRenderer(MarkdownTheme.DEFAULT) {
            @Override protected UiNode renderBlock(MarkdownBlock block) {
                built.add(block);
                return super.renderBlock(block);
            }
        };
        try (var runtime = new UiRuntime(scope -> renderer.renderVirtual(document).style(s -> s.fill()),
                host, 100, 48)) {
            var view = (ScrollView) runtime.root();
            runtime.render(this);
            assertEquals("start", painted.get(0).text());
            assertTrue(painted.stream().filter(span -> span.text().equals("repeat")).count() >= 2);
            assertTrue(built.size() < 20);
            painted.clear();
            view.scrollTo(0, view.maxScrollY());
            runtime.render(this);
            assertEquals(TextSpan.of("end"), span("end"));
            assertTrue(built.size() < 40);
            painted.clear();
            view.scrollTo(0, 0);
            runtime.render(this);
            assertEquals("start", painted.get(0).text());
        }
    }

    @Test
    void estimatesUnmountedBlocksAndReplacesEstimatesWithMeasuredHeights() {
        var renderer = new MarkdownRenderer(MarkdownTheme.builder().blockGap(4).build()) {
            @Override protected int estimateBlockHeight(MarkdownBlock block, BlockId id) {
                return block instanceof MarkdownBlock.Image ? 120 : 9;
            }

            @Override protected UiNode renderBlock(MarkdownBlock block) {
                if (block instanceof MarkdownBlock.Image) return Ui.column().style(s -> s.height(90));
                return super.renderBlock(block);
            }
        };
        String source = "text\n\n".repeat(50) + "![image](asset)";
        try (var runtime = new UiRuntime(scope -> renderer.renderVirtual(source).style(s -> s.fill()),
                host, 100, 40)) {
            var view = (ScrollView) runtime.root();
            assertEquals(50 * 13 + 120, view.contentHeight());
            view.scrollTo(0, view.maxScrollY());
            runtime.layout();
            assertEquals(50 * 13 + 90, view.contentHeight());
        }
    }

    @Test
    void repeatedBlocksKeepIndependentInteractionStateAcrossRemountsAndViews() {
        var document = Markdown.parse("same\n\n".repeat(100));
        var selected = new HashMap<MarkdownRenderer.BlockId, Boolean>();
        var renderer = new MarkdownRenderer(MarkdownTheme.builder().blockGap(0).build()) {
            final Map<Integer, BlockId> estimated = new HashMap<>();

            @Override protected int estimateBlockHeight(MarkdownBlock block, BlockId id) {
                estimated.put(id.index(), id);
                return 24;
            }

            @Override protected UiNode renderBlock(MarkdownBlock block, BlockId id) {
                assertSame(estimated.get(id.index()), id);
                return Ui.button(selected.containsKey(id) ? "selected" : "plain")
                    .style(s -> s.height(24)).onClick(() -> selected.put(id, true));
            }
        };
        Element page = scope -> renderer.renderVirtual(document).style(s -> s.fill());
        try (var runtime = new UiRuntime(page, host, 100, 48)) {
            var view = (ScrollView) runtime.root();
            assertTrue(runtime.mouseDown(10, 10, 0));
            runtime.mouseUp(10, 10, 0);
            view.scrollTo(0, view.maxScrollY());
            runtime.layout();
            view.scrollTo(0, 0);
            runtime.render(this);
            assertEquals(List.of("selected", "plain"), painted.stream().map(TextSpan::text).toList());
        }
        painted.clear();
        try (var runtime = new UiRuntime(page, host, 100, 48)) {
            runtime.render(this);
            assertEquals(List.of("plain", "plain"), painted.stream().map(TextSpan::text).toList());
        }
    }

    @Test
    void virtualDocumentPreservesCustomBlocksAndSkipsGapsAroundOmissions() {
        var theme = MarkdownTheme.builder().blockGap(8).headingGap(2, 4).headingColor(0xFFABCDEF)
            .quoteBarColor(0xFFB7C1DA).build();
        var renderer = new MarkdownRenderer(theme) {
            @Override protected UiNode renderBlock(MarkdownBlock block) {
                if (block instanceof MarkdownBlock.Image image) return Ui.text(image.target());
                if (block instanceof MarkdownBlock.Divider) return null;
                return super.renderBlock(block);
            }
        };
        String source = "---\n# Title\n---\n## Section\n> ![](asset)\n---";
        try (var runtime = new UiRuntime(scope -> renderer.renderVirtual(source).style(s -> s.fill()),
                host, 180, 160)) {
            runtime.render(this);
            assertEquals(List.of("Title", "Section", "asset"), painted.stream().map(TextSpan::text).toList());
            assertEquals(theme.headingColor(), textColors.get("Title"));
            assertTrue(fills.contains(theme.quoteBarColor()));
            assertEquals(3 * 9 + 2 * theme.blockGap() + 4, ((ScrollView) runtime.root()).contentHeight());
        }
    }

    @Test
    void scrollingBackAcrossOmittedBlocksRemovesSpacingFromTheRetainedHeading() {
        for (int omissions : new int[]{1, 2}) {
            for (int gap : new int[]{0, 6}) {
                var headings = new ArrayList<UiNode>();
                var built = new ArrayList<Integer>();
                var renderer = new MarkdownRenderer(MarkdownTheme.builder().blockGap(gap).headingGap(1, 5).build()) {
                    @Override protected UiNode renderBlock(MarkdownBlock block, BlockId id) {
                        built.add(id.index());
                        UiNode child = super.renderBlock(block, id);
                        if (block instanceof MarkdownBlock.Heading) headings.add(child);
                        return child;
                    }
                };
                String source = "![](hidden)\n\n".repeat(omissions) + "# Title\n\n" + "body\n\n".repeat(50);
                // The one-row overscan starts at index 1, leaving block 0 unresolved.
                var view = renderer.renderVirtual(source).style(s -> s.fill()).scrollTo(0, 32 + gap);
                try (var runtime = new UiRuntime(scope -> view, host, 120, 48)) {
                    assertFalse(built.contains(0));
                    UiNode title = headings.get(0);
                    view.scrollTo(0, 0);
                    runtime.layout();
                    assertEquals(1, headings.size());
                    assertTrue(runtime.isMounted(title));
                    assertEquals(0, title.bounds().top());
                    assertEquals(9, title.bounds().height());
                    view.scrollTo(0, view.maxScrollY());
                    runtime.layout();
                    view.scrollTo(0, 0);
                    runtime.layout();
                    assertEquals(0, headings.get(1).bounds().top());
                }
            }
        }
    }

    @Test
    void virtualDocumentRemeasuresWrappedTextAndKeepsWideCodeScrollable() {
        String source = "abcdefghijklmnopqrst\n\n![](hidden)\n```\n01234567890123456789\n```";
        var document = Markdown.parse(source);
        for (Element page : List.<Element>of(scope -> Markdown.renderVirtual(source).style(s -> s.fill()),
                scope -> Markdown.renderVirtual(document).style(s -> s.fill()))) {
            try (var runtime = new UiRuntime(page, host, 180, 140)) {
                var view = (ScrollView) runtime.root();
                runtime.layout();
                int wideHeight = view.contentHeight();
                assertEquals(2 * 9, wideHeight);
                runtime.resize(60, 140);
                runtime.layout();
                assertTrue(view.contentHeight() >= wideHeight + 9);
                assertTrue(runtime.mouseScroll(10, view.contentHeight() - 10, -1, 0));
                assertEquals(0, view.scrollY());
            }
        }
    }

    @Test
    void headingSpacingStartsAfterTheFirstBlockOfEachContainer() {
        var theme = MarkdownTheme.builder().blockGap(6).headingGap(2, 4).build();
        var page = new MarkdownRenderer(theme).render("# Title\n## Section\n> # Quote\n> ## Detail\n- # First\n- ## Second");
        try (var runtime = new UiRuntime(scope -> Ui.scroll(page).style(s -> s.fill()), host, 180, 200)) {
            runtime.render(this);
            var blocks = page.children();
            var quote = blocks.get(2).children().get(1).children();
            var items = blocks.get(3).children();
            int lineHeight = 9;
            assertEquals(lineHeight, blocks.get(0).bounds().height());
            assertEquals(lineHeight, quote.get(0).bounds().height());
            assertEquals(lineHeight, items.get(1).bounds().height());
            assertEquals(lineHeight, items.get(3).bounds().height());
            for (var body : List.of(blocks, quote)) {
                assertEquals(lineHeight + theme.blockGap() + 4,
                    body.get(1).bounds().bottom() - body.get(0).bounds().bottom());
            }
        }
    }

    @Test
    void nestedLinkClicksTrackWrappedSourceIndicesNotDisplayOffsets() {
        var links = new ArrayList<String>();
        var renderer = new MarkdownRenderer(MarkdownTheme.DEFAULT) {
            @Override protected UiNode renderText(MarkdownText text) {
                return Ui.inlineText(text.content()).wrap(true).onRunClick(i -> links.add(text.linkTarget(i)));
            }
        };
        var page = renderer.render("[**ab cd**](first) **[ef](second)**").styleSheet(GcssStyleSheet.parse("""
            markdown a > strong { text-transform: uppercase }
            markdown strong > a { font-style: italic }
            """));
        var node = (TextNode) page.children().get(0);
        try (var runtime = new UiRuntime(scope -> page, host, 16, 100)) {
            runtime.render(this);
            assertEquals("AB CD", node.resolvedText().run(0).text());
            assertFalse(node.resolvedText().run(0).span().italic());
            assertTrue(node.resolvedText().run(2).span().italic());
            assertEquals("ab cd ef", node.text());
            assertEquals(0, node.runIndexAt(1, 10));
            runtime.mouseDown(1, 10, 0);
            runtime.mouseUp(1, 10, 0);
            assertEquals(List.of("first"), links);
        }
    }

    @Test
    void labelsAndHostTargetsShareOnlyExplicitThemeColors() {
        var theme = MarkdownTheme.builder().linkColor(0xFF55AAFF).codeColor(0xFF449933).build();
        var renderer = new MarkdownRenderer(theme);
        var doc = Markdown.parse("# [*Guide* `id`](page:guide) today");
        var title = (TextNode) renderer.render(doc).children().get(0);
        var spans = title.richText().spans();
        assertEquals(TextSpan.colored("Guide", theme.linkColor()), spans.get(0));
        assertEquals(TextSpan.colored("id", theme.codeColor()), spans.get(2));

        var heading = (MarkdownBlock.Heading) doc.blocks().get(0);
        var text = new MarkdownText(heading.content(), heading.level(), theme);
        assertEquals(1, text.headingLevel());
        assertEquals(theme.headingScale(1), text.scale());
        assertEquals(spans, text.content().richText().spans());
        assertEquals("page:guide", text.linkTarget(0));
        assertEquals("page:guide", text.linkTarget(1));
        assertEquals("page:guide", text.linkTarget(2));
        assertNull(text.linkTarget(3));
    }

    @Test
    void imageFallbacksOnlyInheritTheEnclosingLinkTarget() {
        var doc = Markdown.parse("See ![ore](asset:a) [![**map** [alt](inside)](asset:b)](page:map)");
        var text = (TextNode) Markdown.render(doc).children().get(0);
        assertEquals("See ore map alt", text.text());
        var targets = new HashMap<String, String>();
        var paragraph = (MarkdownBlock.Paragraph) doc.blocks().get(0);
        var label = new MarkdownText(paragraph.content(), 0, MarkdownTheme.DEFAULT);
        for (int i = 0; i < label.content().runs().size(); i++) {
            targets.put(label.content().runs().get(i).span().text(), label.linkTarget(i));
        }
        assertEquals(1, label.content().elements().stream().filter(e -> e.type().equals("a")).count());
        assertNull(targets.get("ore"));
        assertEquals("page:map", targets.get("map"));
        assertEquals("page:map", targets.get("alt"));
        assertFalse(targets.containsValue("asset:a"));
        assertFalse(targets.containsValue("asset:b"));
    }

    @Test
    void emptyListsLeaveNoMarkersOrBlockGaps() {
        assertTrue(Markdown.render("-").children().isEmpty());
        var page = Markdown.render("before\n\n-\n- ![](hidden)\n- -\n> 1.\nafter");
        try (var runtime = new UiRuntime(scope -> Ui.scroll(page).style(s -> s.fill()), host, 180, 200)) {
            runtime.render(this);
            assertEquals(List.of("before", "after"), painted.stream().map(TextSpan::text).toList());
            assertEquals(2 * 9 + MarkdownTheme.DEFAULT.blockGap(), page.bounds().height());
        }
    }

    @Test
    void tasksKeepTheirStateAndUseTheExistingMarkerColumn() {
        var doc = Markdown.parse("- [ ] first\n  - [x] **done**\n- [X] next\n- [x](url)\n1. [ ]\n2. last");
        var list = (MarkdownBlock.ListBlock) doc.blocks().get(0);
        assertEquals(Map.of(0, false, 1, true), list.tasks());
        assertThrows(UnsupportedOperationException.class, list.tasks()::clear);
        var nested = (MarkdownBlock.ListBlock) list.items().get(0).blocks().get(1);
        assertEquals(Map.of(0, true), nested.tasks());
        var page = Markdown.render(doc);
        try (var runtime = new UiRuntime(scope -> Ui.scroll(page).style(s -> s.fill()), host, 180, 200)) {
            runtime.render(this);
            assertEquals(List.of("☐", "first", "☑", "done", "☑", "next", "•", "x", "1. ☐", "2.", "last"),
                painted.stream().map(TextSpan::text).toList());
            assertEquals(TextSpan.of("done"), span("done"));
        }
    }

    @Test
    void themedMarkersAlignMixedListsAndKeepOrderedTaskNumbers() {
        var theme = MarkdownTheme.builder().bulletMarker("-").taskMarkers("[ ]", "[x]").build();
        var page = new MarkdownRenderer(theme).render("- plain\n- [ ] todo\n- [x] done\n8.\n9. [x] last\n10. next");
        try (var runtime = new UiRuntime(scope -> Ui.scroll(page).style(s -> s.fill()), host, 180, 200)) {
            runtime.render(this);
            assertEquals(List.of("-", "plain", "[ ]", "todo", "[x]", "done", "9. [x]", "last", "10.", "next"),
                painted.stream().map(TextSpan::text).toList());
            assertEquals(textX.get("plain"), textX.get("todo"));
            assertEquals(textX.get("last"), textX.get("next"));
            assertEquals(10, textX.get("-"));
        }
    }

    @Test
    void customMarkerNodesUseOriginalIndicesAndShareTheMarkerColumn() {
        var indices = new ArrayList<Integer>();
        var theme = MarkdownTheme.builder().bulletMarker("-").taskMarkers("□", "■").build();
        var renderer = new MarkdownRenderer(theme) {
            @Override protected UiNode renderListMarker(MarkdownBlock.ListBlock list, int index) {
                indices.add(index);
                if (list.start() == null && Boolean.TRUE.equals(list.tasks().get(index))) {
                    return Ui.spacer(12).style(s -> s.backgroundColor(0xFF123456));
                }
                return super.renderListMarker(list, index);
            }
        };
        var page = renderer.render("- first\n-\n- [x] done\n- [ ]\n8. [x] numbered");
        assertEquals(List.of(0, 2, 3, 0), indices);
        try (var runtime = new UiRuntime(scope -> Ui.scroll(page).style(s -> s.fill()), host, 180, 200)) {
            runtime.render(this);
            assertTrue(fills.contains(0xFF123456));
            assertEquals(List.of("-", "first", "done", "□", "8. ■", "numbered"),
                painted.stream().map(TextSpan::text).toList());
            assertEquals(12, textX.get("first"));
            assertEquals(textX.get("first"), textX.get("done"));
        }
    }

    @Test
    void mixedListsSkipEmptyRowsAndKeepOriginalNumbers() {
        var page = Markdown.render("-\n- visible\n- ![](hidden)\n8. first\n9.\n10. last");
        try (var runtime = new UiRuntime(scope -> Ui.scroll(page).style(s -> s.fill()), host, 180, 200)) {
            runtime.render(this);
            assertEquals(List.of("•", "visible", "8.", "first", "10.", "last"),
                painted.stream().map(TextSpan::text).toList());
            assertEquals(9, page.children().get(0).bounds().height());
            assertEquals(2 * 9 + MarkdownTheme.DEFAULT.blockGap() / 2, page.children().get(1).bounds().height());
        }
    }

    @Test
    void orderedListSharesTheWidestMarkerColumnAcrossDigitBoundaries() {
        UiHost proportional = () -> text -> new Size(text.equals("9.") ? 17 : text.length() * 5, 9);
        var page = Markdown.render("8. first\n9. second\n10. third\n11. fourth");
        try (var runtime = new UiRuntime(scope -> Ui.scroll(page).style(s -> s.fill()), proportional, 120, 160)) {
            for (int width : new int[]{120, 55}) {
                runtime.resize(width, 160);
                textX.clear();
                runtime.render(this);
                for (String body : List.of("first", "second", "third", "fourth")) {
                    assertEquals(17, textX.get(body), body);
                }
                assertEquals(0, textX.get("9."));
                assertEquals(2, textX.get("10."));
            }
        }
    }

    @Test
    void emptyImageFallbackAddsNoLineOrGapAndDoesNotDisplaceFirstHeading() {
        var page = Markdown.render("![](top)\n# Title\n![   ](middle)\n> ![](quoted)\nText\n![](end)");
        try (var runtime = new UiRuntime(scope -> Ui.scroll(page).style(s -> s.fill()), host, 180, 200)) {
            runtime.layout();
            assertEquals(2 * 9 + MarkdownTheme.DEFAULT.blockGap(), page.bounds().height());
        }
    }

    @Test
    void listReflowsAtNarrowWidthAndCodeScrollsIndependently() {
        var theme = MarkdownTheme.builder().codeBackground(0xFF001122).build();
        var page = new MarkdownRenderer(theme).render("3. abcdefghijklmnop\n4. next\n```\n  long_code_01234567890123456789\n\n  end\n```");
        var view = Ui.scroll(page).style(s -> s.fill());
        var list = page.children().get(0);
        var code = (ScrollView) page.children().get(1);
        try (var runtime = new UiRuntime(scope -> view, host, 220, 160)) {
            runtime.render(this);
            int oldHeight = list.bounds().height();
            assertEquals(0, code.maxScrollX());
            assertEquals("  end", span("  end").text());
            assertTrue(fills.contains(theme.codeBackground()));
            runtime.resize(60, 50);
            runtime.render(this);
            assertTrue(list.bounds().height() > oldHeight, () -> view.bounds() + " page " + page.bounds()
                + " list " + list.bounds() + " code " + code.bounds());
            assertTrue(view.maxScrollY() > 0);
            assertTrue(code.maxScrollX() > 0);
            assertTrue(page.bounds().width() <= 60);
            assertEquals("3.", span("3.").text());
            assertEquals("4.", span("4.").text());
        }
    }

    @Test
    void codeAndTableReserveOnlyTheVisibleTrackHeight() {
        // Two unpadded lines leave room for the full 11px track, which is capped at content height.
        var page = Markdown.render("```\nhead\n01234567890123456789\n```\n\nName | Description\n--- | ---\nItem | Long description");
        var view = Ui.scroll(page).style(s -> s.fill());
        view.theme(UiTheme.builder().metrics(m -> m.scrollbarThickness(11)).build());
        try (var runtime = new UiRuntime(scope -> view, host, 200, 180)) {
            for (int width : new int[]{200, 80, 200}) {
                runtime.resize(width, 180);
                runtime.layout();
                for (var block : page.children()) {
                    assertEquals(width == 80, ((ScrollView) block).maxScrollX() > 0);
                    var body = block.children().get(0);
                    assertEquals(width == 80 ? 11 : 0, block.bounds().bottom() - body.bounds().bottom());
                }
                assertEquals(MarkdownTheme.DEFAULT.blockGap(),
                    page.children().get(1).bounds().top() - page.children().get(0).bounds().bottom());
            }
        }
    }

    @Test
    void verticalWheelScrollsTheDocumentOverWideCodeAndTables() {
        for (String block : List.of("```\n012345678901234567890123456789\n```",
                "Name | Description\n--- | ---\nItem | A long description")) {
            var page = Markdown.render(block + "\n\n" + "More text.\n\n".repeat(8));
            var view = Ui.scroll(page).scrollStep(4).style(s -> s.fill());
            var inner = (ScrollView) page.children().get(0);
            try (var runtime = new UiRuntime(scope -> view, host, 80, 64)) {
                assertTrue(inner.maxScrollX() > 0);
                assertTrue(runtime.mouseScroll(10, 8, 0, -1));
                assertEquals(4, view.scrollY(), block);
                assertEquals(0, inner.scrollX());

                assertTrue(runtime.mouseScroll(10, 8, -1, 0));
                float offset = inner.scrollX();
                assertTrue(offset > 0);
                assertEquals(4, view.scrollY());
                assertTrue(runtime.mouseScroll(10, 8, 0, 1));
                assertEquals(0, view.scrollY());
                assertEquals(offset, inner.scrollX());
            }
        }
    }

    @Test
    void defaultThemePaintsTableRulesFromGcssAlone() {
        var renderer = new MarkdownRenderer(MarkdownTheme.DEFAULT);
        var doc = Markdown.parse("A | B\n--- | ---\nC | D");
        for (UiNode page : List.of(renderer.render(doc), renderer.renderVirtual(doc))) {
            page.style(s -> s.fill());
            try (var runtime = new UiRuntime(scope -> page, host, 120, 100)) {
                fills.clear();
                runtime.render(this);
                assertTrue(fills.isEmpty());
                page.styleSheet(GcssStyleSheet.parse("markdown table { border-color: #444; }"));
                runtime.render(this);
                assertEquals(6, fills.stream().filter(color -> color == 0xFF444444).count());
            }
        }
    }

    @Test
    void tableGridGcssControlsOuterAndInnerRulesIndependently() {
        var page = Markdown.render("A | B\n--- | ---\nC | D");
        var grid = page.children().get(0).children().get(0);
        var cells = grid.children();
        try (var runtime = new UiRuntime(scope -> page, host, 120, 100)) {
            record Rules(int gap, int border, int count) {}
            for (var rules : List.of(new Rules(0, 3, 4), new Rules(2, 0, 2), new Rules(0, 0, 0))) {
                page.styleSheet(GcssStyleSheet.parse("""
                    markdown table { border-color: #444; }
                    markdown table-grid { gap: %dpx; border-width: %dpx; }
                    """.formatted(rules.gap(), rules.border())));
                fills.clear();
                runtime.render(this);
                assertEquals(rules.border(), cells.get(0).bounds().left() - grid.bounds().left());
                assertEquals(rules.gap(), cells.get(1).bounds().left() - cells.get(0).bounds().right());
                assertEquals(rules.count(), fills.stream().filter(color -> color == 0xFF444444).count());
            }
        }
    }

    @Test
    void tableScrollsToEitherEdgeWithoutMovingThePageAndResetsWhenItFits() {
        var theme = TABLE_THEME.toBuilder().blockGap(6).codeColor(0xFF667722).build();
        var page = new MarkdownRenderer(theme).render("| Name | State | Count |\n| :--- | :---: | ---: |\n"
            + "| [Overview](page:guide) | `ok` | 3 |\nA paragraph below the table.")
            .styleSheet(GcssStyleSheet.parse("markdown th { font-weight: bold; }"));
        var view = Ui.scroll(page).style(s -> s.fill());
        var table = (ScrollView) page.children().get(0);
        var cells = table.children().get(0).children();
        var last = cells.get(5);
        try (var runtime = new UiRuntime(scope -> view, host, 220, 100)) {
            runtime.render(this);
            assertTrue(span("Name").bold());
            assertEquals(TextSpan.of("Overview"), span("Overview"));
            assertEquals(theme.codeColor(), textColors.get("ok"));
            assertEquals(TextHorizontalAlign.LEFT, ((TextNode) cells.get(3)).align());
            assertEquals(TextHorizontalAlign.CENTER, ((TextNode) cells.get(4)).align());
            assertEquals(TextHorizontalAlign.RIGHT, ((TextNode) last).align());
            assertEquals(cells.get(2).bounds().left(), last.bounds().left());
            assertEquals(0, table.maxScrollX());
            runtime.resize(65, 55);
            runtime.render(this);
            assertEquals(65, table.bounds().width());
            assertTrue(last.bounds().left() >= table.bounds().right(), () -> last.bounds().toString());
            assertTrue(table.maxScrollX() > 0);
            assertTrue(view.maxScrollY() > 0);
            assertTrue(runtime.mouseScroll(10, 10, -100, 0));
            runtime.render(this);
            assertEquals(table.maxScrollX(), table.scrollX());
            assertEquals(table.bounds().right() - 1, last.bounds().right());
            assertEquals(0, view.scrollY());
            assertEquals(0, page.children().get(1).bounds().left());
            assertTrue(runtime.mouseScroll(10, 10, 100, 0));
            runtime.render(this);
            assertEquals(1, cells.get(0).bounds().left());
            int trackY = table.bounds().bottom() - 2;
            assertTrue(runtime.mouseDown(2, trackY, 0));
            assertTrue(runtime.mouseDrag(60, trackY, 0, 58, 0));
            runtime.mouseUp(60, trackY, 0);
            assertEquals(table.maxScrollX(), table.scrollX());
            assertTrue(runtime.mouseScroll(10, 10, 0, -1));
            assertTrue(view.scrollY() > 0, "At the table edge the wheel should scroll the page");
            runtime.resize(220, 100);
            runtime.render(this);
            assertEquals(0, table.scrollX());
            assertEquals(0, table.maxScrollX());
        }
    }

    @Test
    void tableUsesItsOwnColorsAndWrapsAtTheConfiguredWidth() {
        var doc = Markdown.parse("| Label |\n| --- |\n| " + "word ".repeat(12) + "end |");
        var theme = MarkdownTheme.builder().tableBorderColor(0xFFEEDDCC).tableHeaderBackground(0xFF112233)
            .quoteBarColor(0xFF556677).codeBackground(0xFF778899).build();
        for (int width : new int[]{180, 360}) {
            var page = new MarkdownRenderer(theme.toBuilder().tableCellMaxWidth(width).build()).render(doc);
            var table = (ScrollView) page.children().get(0);
            var cells = table.children().get(0).children();
            try (var runtime = new UiRuntime(scope -> Ui.scroll(page).style(s -> s.fill()), host, width, 120)) {
                fills.clear();
                runtime.render(this);
                assertTrue(fills.contains(theme.tableBorderColor()));
                assertTrue(fills.contains(theme.tableHeaderBackground()));
                assertFalse(fills.contains(theme.quoteBarColor()));
                assertFalse(fills.contains(theme.codeBackground()));
                assertEquals(0, table.maxScrollX());
                assertEquals(width == 180, cells.get(1).bounds().height() > cells.get(0).bounds().height());
            }
        }
    }

    @Test
    void tinyTableWidthsStillLeaveHittableContentOnEveryLine() {
        for (int width : new int[]{1, 12, 13, 17}) {
            var theme = TABLE_THEME.toBuilder().tableCellMaxWidth(width).build();
            var page = new MarkdownRenderer(theme).render("| H |\n| --- |\n| abc |");
            var grid = page.children().get(0).children().get(0);
            var cell = (TextNode) grid.children().get(1);
            try (var runtime = new UiRuntime(scope -> page, host, 120, 100)) {
                runtime.render(this);
                assertEquals(Math.max(13, width), grid.bounds().width());
                for (int line = 0; line < 3; line++) {
                    assertEquals(0, cell.runIndexAt(cell.bounds().left() + 5, cell.bounds().top() + 3 + line * 9));
                }
            }
        }
    }

    @Test
    void tableReservesHeightForTheLastLineAtWrapBoundaries() {
        var page = new MarkdownRenderer(TABLE_THEME).render("| H |\n| --- |\n| " + "a".repeat(45) + " |\n| " + "a".repeat(46)
            + " |\n| " + "a".repeat(91) + " |");
        var cells = page.children().get(0).children().get(0).children();
        try (var runtime = new UiRuntime(scope -> Ui.scroll(page).style(s -> s.fill()), host, 320, 160)) {
            runtime.render(this);
            // 228px of content fits 45 glyphs at 5px each.
            for (int lines = 1; lines <= 3; lines++) {
                var cell = (TextNode) cells.get(lines);
                var bounds = cell.bounds();
                assertEquals(6 + lines * 9, bounds.height());
                assertEquals(0, cell.runIndexAt(bounds.left() + 5, bounds.bottom() - 4));
            }
        }
    }

    @Test
    void longCellsWrapWithoutBreakingTheGrid() {
        var page = new MarkdownRenderer(TABLE_THEME).render("Key | Description\n--- | ---\nA | " + "word ".repeat(30) + "end\nB | short");
        var table = (ScrollView) page.children().get(0);
        try (var runtime = new UiRuntime(scope -> Ui.scroll(page).style(s -> s.fill()), host, 320, 150)) {
            runtime.render(this);
            var cells = table.children().get(0).children();
            assertEquals(0, table.maxScrollX());
            assertEquals(TextHorizontalAlign.START, ((TextNode) cells.get(2)).align());
            assertTrue(cells.get(3).bounds().height() > cells.get(5).bounds().height());
            assertEquals(cells.get(3).bounds().bottom() + 1, cells.get(4).bounds().top());
            assertEquals(cells.get(3).bounds().right(), cells.get(5).bounds().right());
            assertTrue(painted.stream().anyMatch(s -> s.text().endsWith("end")));
        }
    }

    @Test
    void integerHeadingScalesControlLayoutWithoutScalingBodyText() {
        var theme = MarkdownTheme.builder().headingScale(1, 3).headingScale(2, 2).headingGap(2, 4).build();
        var renderer = new MarkdownRenderer(theme);
        var page = renderer.render("# One\n## Two\n### Three\n#### Four\n##### Five\n###### Six\nBody");
        try (var runtime = new UiRuntime(scope -> Ui.scroll(page).style(s -> s.fill()), host, 180, 200)) {
            runtime.layout();
            var nodes = page.children();
            assertEquals(List.of(3f, 2f, 1f, 1f, 1f, 1f, 1f),
                nodes.stream().map(node -> ((TextNode) node).scale()).toList());
            assertEquals(27, nodes.get(0).bounds().height());
            assertEquals(2 * 9 + 4, nodes.get(1).bounds().height()); // Double scale plus H2 padding.
            assertEquals(9, nodes.get(6).bounds().height());
        }
    }

    @Test
    void quoteRespectsCustomDocumentWidth() {
        var renderer = new MarkdownRenderer(MarkdownTheme.DEFAULT) {
            @Override public UiNode render(MarkdownDocument document) {
                var node = super.render(document);
                if (document.blocks().get(0) instanceof MarkdownBlock.Paragraph) {
                    node.style(s -> s.width(32).flexGrow(0));
                }
                return node;
            }
        };
        var page = renderer.render("> text");
        try (var runtime = new UiRuntime(scope -> page, host, 120, 80)) {
            runtime.render(this);
            var body = page.children().get(0).children().get(1);
            assertEquals(32, body.bounds().width());
            assertEquals(0, textX.get("text"));
        }
    }

    @Test
    void quotesAndListsKeepCustomLeafDocuments() {
        var theme = MarkdownTheme.builder().quoteBarColor(0xFF2266AA).build();
        var renderer = new MarkdownRenderer(theme) {
            @Override public UiNode render(MarkdownDocument document) {
                if (document.blocks().get(0) instanceof MarkdownBlock.Paragraph) return Ui.text("leaf");
                return super.render(document);
            }
        };
        var page = renderer.render("> quoted\n\n- item");
        try (var runtime = new UiRuntime(scope -> page, host, 120, 80)) {
            runtime.render(this);
            assertEquals(List.of("leaf", "•", "leaf"), painted.stream().map(TextSpan::text).toList());
            assertTrue(fills.contains(theme.quoteBarColor()));
        }
    }

    @Test
    void customThemeAndResourceRenderingAlsoApplyInsideQuotes() {
        var theme = MarkdownTheme.builder().headingScale(2).headingColor(0xFFABCDEF).build();
        var renderer = new MarkdownRenderer(theme) {
            @Override protected UiNode renderBlock(MarkdownBlock block) {
                if (block instanceof MarkdownBlock.Image image) return Ui.text(image.target());
                return super.renderBlock(block);
            }
        };
        var nodes = renderer.render("> # title\n> ![](recipe:mod:test)").children().get(0).children().get(1).children();
        var title = (TextNode) nodes.get(0);
        assertEquals(2, title.scale());
        assertEquals(theme.headingColor(), title.style().textColor());
        assertEquals("recipe:mod:test", ((TextNode) nodes.get(1)).text());
    }

    private TextSpan span(String text) {
        return painted.stream().filter(s -> s.text().equals(text)).findFirst()
            .orElseThrow(() -> new AssertionError("Missing " + text + " in " + painted));
    }

    @Override public void fillRect(int l, int t, int r, int b, int color) { fills.add(color); }
    @Override public void drawText(String text, int x, int y, int color, boolean shadow) {
        drawSpan(TextSpan.of(text), x, y, color, shadow);
    }
    @Override public void drawSpan(TextSpan span, int x, int y, int color, boolean shadow) {
        painted.add(span);
        textX.put(span.text(), x);
        textColors.put(span.text(), span.color() == null ? color : span.color());
    }
    @Override public void pushClip(int l, int t, int r, int b) { }
    @Override public void popClip() { }
}
