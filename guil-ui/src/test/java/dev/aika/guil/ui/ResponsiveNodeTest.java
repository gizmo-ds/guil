package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ResponsiveNodeTest {
    private static final UiHost HOST = () -> text -> new Size(8, 10);

    @Test
    void switchesAtAllocatedContentWidthInTheSameLayout() {
        UiNode card = Ui.responsive(size -> size.width() < 200
            ? Ui.column(Ui.spacer(10), Ui.spacer(20))
            : Ui.row(Ui.spacer(10), Ui.spacer(20)))
            .style(style -> style.padding(4).border(1));
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.column(card).style(style -> style.fill().padding(10)),
                HOST, 229, 100)) {
            UiNode narrow = card.children().get(0);
            assertEquals(new UiRect(15, 25, 35, 45), narrow.children().get(1).bounds());

            runtime.resize(230, 100);
            runtime.layout();
            assertNull(narrow.parent());
            assertEquals(new UiRect(25, 15, 45, 35), card.children().get(0).children().get(1).bounds());

            runtime.resize(320, 100);
            runtime.layout();
            assertEquals(25, card.children().get(0).children().get(1).bounds().left());
            runtime.resize(229, 100);
            runtime.layout();
            assertEquals(25, card.children().get(0).children().get(1).bounds().top());
        }
    }

    @Test
    void widthOnlyReflowsFollowingParagraphAndClampsScrollWhenReturningToWide() {
        List<Integer> widths = new ArrayList<>();
        UiNode card = Ui.responsiveWidth(width -> {
            widths.add(width);
            return width < 200 ? Ui.column(Ui.spacer(60), Ui.spacer(40)) : Ui.row(Ui.spacer(60), Ui.spacer(40));
        }).style(style -> style.padding(0, 5));
        UiNode paragraph = Ui.text("Next paragraph");
        ScrollView view = Ui.scroll(card, paragraph).style(style -> style.fill().padding(0, 10));
        try (UiRuntime runtime = new UiRuntime(scope -> view, HOST, 230, 50)) {
            assertEquals(60, paragraph.bounds().top());
            assertEquals(70, view.contentHeight());
            assertEquals(20, view.maxScrollY());

            runtime.resize(229, 50);
            runtime.layout();
            assertEquals(100, paragraph.bounds().top());
            assertEquals(110, view.contentHeight());
            assertEquals(60, view.maxScrollY());
            view.scrollTo(0, 60);
            runtime.layout();
            assertEquals(40, paragraph.bounds().top());

            runtime.resize(230, 50);
            runtime.layout();
            assertEquals(70, view.contentHeight());
            assertEquals(20, view.maxScrollY());
            assertEquals(20, view.scrollY());
            assertEquals(40, paragraph.bounds().top());
            assertEquals(List.of(200, 199, 200), widths);
        }
    }

    @Test
    void heightChangesKeepTheCheckedControlAndUpdateScrollExtent() {
        UiNode card = Ui.responsiveWidth(width -> Ui.column(Ui.checkbox("Keep"), Ui.spacer(10)));
        UiNode paragraph = Ui.text("Next paragraph");
        ScrollView view = Ui.scroll(card, paragraph).style(style -> style.fill());
        try (UiRuntime runtime = new UiRuntime(scope -> view, HOST, 240, 60)) {
            UiNode body = card.children().get(0);
            Checkbox checkbox = (Checkbox) body.children().get(0);
            assertTrue(runtime.mouseDown(6, 6, 0));
            assertTrue(runtime.mouseUp(6, 6, 0));
            assertTrue(checkbox.checked());
            int initialTop = paragraph.bounds().top();
            assertEquals(0, view.maxScrollY());

            body.children().get(1).style(style -> style.height(100));
            runtime.layout();
            assertEquals(initialTop + 90, paragraph.bounds().top());
            assertEquals(paragraph.bounds().bottom() - 60, view.maxScrollY());
            runtime.resize(240, 80);
            runtime.layout();
            assertEquals(paragraph.bounds().bottom() - 80, view.maxScrollY());
            assertSame(body, card.children().get(0));
            assertTrue(checkbox.checked());
        }
    }

    @Test
    void retainsChildAcrossMovesAndRebuildsOnHeightChange() {
        List<Size> sizes = new ArrayList<>();
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.responsive(size -> {
            sizes.add(size);
            return Ui.spacer(size.height() / 2);
        }), HOST, 200, 0)) {
            UiNode child = runtime.root().children().get(0);
            runtime.viewport(10, 20, 200, 0);
            runtime.layout();
            runtime.invalidateTextMetrics();
            runtime.layout();
            assertSame(child, runtime.root().children().get(0));
            runtime.resize(200, 80);
            runtime.layout();
            assertEquals(List.of(new Size(200, 0), new Size(200, 80)), sizes);
            assertEquals(40, runtime.root().children().get(0).bounds().height());
        }
    }
}
