package dev.aika.guil.examples.fabric;

import dev.aika.guil.ui.Ui;
import dev.aika.guil.ui.UiNode;

/** Shared page chrome and colors for the example screens. */
final class DemoPage {
    static final int TEXT = 0xFFFFFFFF;
    static final int MUTED = 0xFFA8A8A8;
    static final int SURFACE = 0x80000000;
    static final int TILE = 0xFF315A68;
    static final int ACCENT = 0xFF8C6239;

    private DemoPage() {
    }

    /** A title, a one-line explanation, and scrollable sections below them. */
    static UiNode page(String title, String hint, UiNode... sections) {
        return Ui.column(
            Ui.text(title),
            Ui.multilineText(hint).style(style -> style.fillWidth().textColor(MUTED)),
            Ui.scroll(sections).style(style -> style.grow(1).minHeight(0).fillWidth().gap(12).paddingRight(6))
        ).style(style -> style.fill().padding(10).gap(6).textColor(TEXT));
    }

    static UiNode section(String label, UiNode... content) {
        UiNode[] children = new UiNode[content.length + 1];
        children[0] = Ui.text(label).style(style -> style.textColor(MUTED));
        System.arraycopy(content, 0, children, 1, content.length);
        return Ui.column(children).style(style -> style.fillWidth().gap(4));
    }

    static UiNode tile(String text, int color) {
        return Ui.column(Ui.text(text)).style(style -> style.padding(5, 6).backgroundColor(color));
    }
}
