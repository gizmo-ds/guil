package dev.aika.guil.examples.fabric;

import static dev.aika.guil.examples.fabric.DemoPage.MUTED;
import static dev.aika.guil.examples.fabric.DemoPage.page;
import static dev.aika.guil.examples.fabric.DemoPage.section;

import dev.aika.guil.Align;
import dev.aika.guil.ui.Element;
import dev.aika.guil.ui.State;
import dev.aika.guil.ui.Ui;
import dev.aika.guil.ui.UiNode;
import dev.aika.guil.ui.UiOverlay;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Tooltips, anchored menus and stacked dialogs; these need the screen's runtime. */
final class OverlayDemoScreen extends DemoScreen {
    private static final int LAYER = 0xFF202A33;
    private static final int BORDER = 0xFF526072;
    private static final int BACKDROP = 0x80000000;
    private static final int DIALOG_WIDTH = 170;

    OverlayDemoScreen(Screen parent) {
        super(parent, Component.literal("Overlays"));
    }

    @Override
    protected Element createContent(int width, int height) {
        return scope -> {
            var picked = scope.state("Nothing picked yet");
            var hint = Ui.button("Hover me").tooltipDelay(300)
                .tooltip(() -> layer(Ui.text("Tooltips open after a delay"), Ui.text("and follow their anchor.")
                    .style(style -> style.textColor(MUTED))));
            var menuButton = Ui.button("Open menu ▾");
            menuButton.onClick(() -> {
                UiOverlay[] menu = new UiOverlay[1];
                menu[0] = runtime().showModal(layer(
                    menuItem("Copy", picked, menu), menuItem("Paste", picked, menu), menuItem("Delete", picked, menu)
                ), 0, 0).anchorTo(menuButton).dismissOnBackdropClick(true);
            });
            return page("Overlays", "Layers sit above the page. Escape or a click outside closes only the top one.",
                section("Tooltip", hint),
                section("Menu anchored to its button",
                    Ui.row(menuButton, Ui.text(picked, value -> value).style(style -> style.textColor(MUTED)))
                        .style(style -> style.gap(8).alignItems(Align.CENTER))),
                section("Stacked dialogs", Ui.button("Open dialog").onClick(() -> openDialog(1))));
        };
    }

    private UiNode menuItem(String label, State<String> picked, UiOverlay[] menu) {
        return Ui.button(label).onClick(() -> {
            picked.set("Picked " + label);
            menu[0].close();
        });
    }

    private void openDialog(int depth) {
        UiOverlay[] dialog = new UiOverlay[1];
        UiNode content = layer(
            Ui.text("Dialog " + depth),
            Ui.multilineText("Open another one, then press Escape to close them one by one.")
                .style(style -> style.fillWidth().textColor(MUTED)),
            Ui.row(
                Ui.button("Open another").onClick(() -> openDialog(depth + 1)),
                Ui.button("Close").onClick(() -> dialog[0].close())
            ).style(style -> style.gap(6))
        ).style(style -> style.width(DIALOG_WIDTH));
        int offset = (depth - 1) * 12;
        dialog[0] = runtime().showModal(content, Math.max(0, (width - DIALOG_WIDTH) / 2 + offset),
            Math.max(0, height / 2 - 40 + offset)).backdrop(BACKDROP).dismissOnBackdropClick(true);
    }

    private static UiNode layer(UiNode... children) {
        return Ui.column(children).style(style -> style.padding(6).gap(4).alignItems(Align.STRETCH)
            .border(1).borderColor(BORDER).backgroundColor(LAYER));
    }
}
