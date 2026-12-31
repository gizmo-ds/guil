package dev.aika.guil.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class UiThemePainterRegistryTest {
    @Test
    void sameSignaturePaintersAreIndependentAcrossSnapshots() {
        Tree.RowPainter row = (ctx, index, selected) -> { };
        Tabs.TabPainter tab = (ctx, index, selected) -> { };
        var builder = UiTheme.builder()
            .painter(Tree.RowPainter.class, row)
            .painter(Tabs.TabPainter.class, tab);
        var theme = builder.build();
        var withoutRow = builder.painter(Tree.RowPainter.class, null).build();
        var withoutTab = theme.toBuilder().painter(Tabs.TabPainter.class, null).build();

        assertSame(row, theme.painter(Tree.RowPainter.class));
        assertSame(tab, theme.painter(Tabs.TabPainter.class));
        assertNull(withoutRow.painter(Tree.RowPainter.class));
        assertSame(tab, withoutRow.painter(Tabs.TabPainter.class));
        assertSame(row, withoutTab.painter(Tree.RowPainter.class));
        assertNull(withoutTab.painter(Tabs.TabPainter.class));
    }
}
