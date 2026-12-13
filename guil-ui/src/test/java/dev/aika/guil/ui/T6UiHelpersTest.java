package dev.aika.guil.ui;

import dev.aika.guil.Display;
import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class T6UiHelpersTest {
    @Test
    void gridAndStackPreserveGridDisplayAndLayeredIntrinsicSize() {
        UiNode grid = Ui.grid(Ui.spacer(10), Ui.spacer(12));
        assertEquals(Display.GRID, grid.style().layoutStyle().display());
        assertEquals(2, grid.children().size());

        AtomicReference<UiNode> first = new AtomicReference<>();
        AtomicReference<UiNode> second = new AtomicReference<>();
        AtomicReference<UiNode> stack = new AtomicReference<>();
        try (UiRuntime ignored = new UiRuntime(scope -> {
            UiNode a = Ui.custom(input -> new Size(20, 10), null);
            UiNode b = Ui.custom(input -> new Size(30, 40), null);
            first.set(a);
            second.set(b);
            UiStyle originalFirstStyle = a.style();
            UiStyle originalSecondStyle = b.style();
            UiNode layers = Ui.stack(a, b);
            stack.set(layers);
            assertSame(originalFirstStyle, a.style());
            assertSame(originalSecondStyle, b.style());
            return layers;
        }, () -> text -> new Size(text.length(), 10), 100, 80)) {
            assertEquals(30, stack.get().bounds().width());
            assertEquals(40, stack.get().bounds().height());
            assertEquals(2, stack.get().children().size());
            assertSame(first.get(), stack.get().children().get(0).children().get(0));
            assertSame(second.get(), stack.get().children().get(1).children().get(0));
            assertEquals(first.get().bounds().left(), second.get().bounds().left());
            assertEquals(first.get().bounds().top(), second.get().bounds().top());
        }
    }

    @Test
    void stackValidatesOwnershipBeforeWrappingAnyChild() {
        UiNode owned = Ui.text("owned");
        UiNode free = Ui.text("free");
        Ui.column(owned);
        assertThrows(IllegalArgumentException.class, () -> Ui.stack(free, owned));
        assertNull(free.parent(), "validation must happen before wrapping/reparenting the free child");
        assertThrows(IllegalArgumentException.class, () -> Ui.stack(free, free));
        assertNull(free.parent());
    }

    @Test
    void stackPaintsOverlappingLayersInArgumentOrder() {
        List<Integer> fills = new ArrayList<>();
        UiNode base = Ui.spacer(20).style(style -> style.backgroundColor(0xff123456));
        UiNode top = Ui.spacer(10).style(style -> style.backgroundColor(0xffabcdef));
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.stack(base, top),
            () -> text -> new Size(text.length(), 10), 50, 30)) {
            runtime.render(new RecordingCanvas(fills));
            assertEquals(List.of(0xff123456, 0xffabcdef), fills);
        }
    }

    @Test
    void spacerSquareAndDividerUseFlexSizingAndActiveThemeColor() {
        AtomicReference<UiNode> root = new AtomicReference<>();
        List<Integer> fills = new ArrayList<>();
        UiTheme theme = UiTheme.builder().controlBorder(0xFF123456).build();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            UiNode row = Ui.row(Ui.spacer(10), Ui.spacer(), Ui.spacer(10));
            row.style(style -> style.size(80, 10));
            root.set(row);
            UiNode column = Ui.column(row, Ui.divider());
            column.style(style -> style.size(80, 20));
            return column;
        }, new UiHost() {
            @Override public TextMeasurer textMeasurer() { return text -> new Size(text.length(), 10); }
            @Override public UiTheme theme() { return theme; }
        }, 80, 20)) {
            List<UiNode> children = root.get().children();
            assertEquals(60, children.get(1).bounds().width());
            assertEquals(10, children.get(2).bounds().width());
            assertEquals(10, children.get(0).bounds().height());

            runtime.render(new RecordingCanvas(fills), 0, 0);
            assertTrue(fills.contains(theme.controlBorder()));
        }
    }

    @Test
    void fixedSpacerKeepsItsSizeWhenItsContainerWouldStretchIt() {
        AtomicReference<UiNode> fixedColumn = new AtomicReference<>();
        AtomicReference<UiNode> fixedRow = new AtomicReference<>();
        try (UiRuntime ignored = new UiRuntime(scope -> {
            UiNode squareInColumn = Ui.spacer(9);
            UiNode column = Ui.column(squareInColumn);
            column.style(style -> style.size(50, 40));
            UiNode squareInRow = Ui.spacer(9);
            UiNode row = Ui.row(squareInRow);
            row.style(style -> style.size(50, 40));
            fixedColumn.set(squareInColumn);
            fixedRow.set(squareInRow);
            return Ui.column(column, row).style(style -> style.size(50, 80));
        }, () -> text -> new Size(text.length(), 10), 60, 90)) {
            assertEquals(9, fixedColumn.get().bounds().width());
            assertEquals(9, fixedColumn.get().bounds().height());
            assertEquals(9, fixedRow.get().bounds().width());
            assertEquals(9, fixedRow.get().bounds().height());
            assertEquals(40, fixedRow.get().bounds().top());
        }
    }

    @Test
    void buttonFactoriesRetainRichTextAndArbitraryContent() {
        RichText rich = RichText.builder().append("go", 0xFFFF0000).build();
        Button richButton = Ui.button(rich);
        assertEquals(rich, ((TextNode) richButton.children().get(0)).richText());
        assertThrows(IllegalStateException.class, () -> Ui.button("legacy").add(Ui.text("not allowed")));

        UiNode icon = Ui.spacer(8);
        UiNode caption = Ui.text("open");
        Button contentButton = Ui.button(icon, caption);
        assertEquals(List.of(icon, caption), contentButton.children());
        contentButton.label("updated");
        assertEquals(3, contentButton.children().size());
        assertEquals("updated", ((TextNode) contentButton.children().get(2)).text());
    }

    private static final class RecordingCanvas implements PaintCanvas {
        private final List<Integer> fills;

        private RecordingCanvas(List<Integer> fills) { this.fills = fills; }
        @Override public void fillRect(int left, int top, int right, int bottom, int argb) { fills.add(argb); }
        @Override public void drawText(String text, int x, int y, int argb, boolean shadow) { }
        @Override public void pushClip(int left, int top, int right, int bottom) { }
        @Override public void popClip() { }
    }
}
