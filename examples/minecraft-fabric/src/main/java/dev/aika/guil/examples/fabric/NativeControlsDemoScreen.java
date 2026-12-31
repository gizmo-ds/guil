package dev.aika.guil.examples.fabric;

import dev.aika.guil.Align;
import dev.aika.guil.Justify;
import dev.aika.guil.Length;
import dev.aika.guil.minecraft.fabric.MinecraftInlineLayout;
import dev.aika.guil.minecraft.fabric.MinecraftText;
import dev.aika.guil.ui.GcssStyleSheet;
import dev.aika.guil.ui.InlineContent;
import dev.aika.guil.ui.Element;
import dev.aika.guil.ui.Ui;
import dev.aika.guil.ui.UiTheme;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class NativeControlsDemoScreen extends DemoScreen {
    NativeControlsDemoScreen(Screen parent) {
        super(parent, Component.literal("Native Controls"));
    }

    @Override
    protected UiTheme theme() {
        return DemoTheme.VANILLA_CONTROLS;
    }

    @Override
    protected Element createContent(int width, int height) {
        return scope -> {
            var confirmed = scope.state(false);
            var compass = new ItemStack(Items.COMPASS);
            var icon = Ui.custom(context -> context.canvas().unwrap(GuiGraphics.class)
                .renderItem(compass, context.bounds().left(), context.bounds().top()))
                .style(style -> style.size(16, 16)).tooltipDelay(250)
                .hostTooltip((canvas, x, y) -> canvas.unwrap(GuiGraphics.class).renderTooltip(font, compass, x, y));
            Runnable openCompass = () -> {
                var bounds = icon.bounds();
                runtime().showModal(Ui.column(Ui.text("Above the item model")
                        .style(style -> style.textColor(0xFF404040).textShadow(false)))
                    .style(style -> style.width(128).padding(6).alignItems(Align.CENTER))
                    .panelBackground(true), Math.max(0, bounds.left() - 56), bounds.top() - 2)
                    .dismissOnBackdropClick(true);
            };
            icon.onClick(openCompass);
            var hint = InlineContent.builder().append("Hover or click the ").open("a").append("compass").close().build();
            var panel = Ui.scroll(
                Ui.hostText(new MinecraftText(font, title)).scale(0.75f)
                    .style(style -> style.textColor(0xFF404040).textShadow(false)),
                Ui.hostText(hint, new MinecraftInlineLayout(font)).wrap(true)
                    .onRunClick(index -> { if (index == 1) openCompass.run(); })
                    .styleSheet(GcssStyleSheet.parse("text a { text-decoration: underline } text:hover a { color: #486aa2 }"))
                    .style(style -> style.textColor(0xFF404040).textShadow(false)),
                icon,
                Ui.textField().placeholder("Type or paste").style(style -> style.width(128).height(20)),
                Ui.checkbox(new MinecraftText(font, CommonComponents.GUI_YES.copy().withStyle(ChatFormatting.YELLOW)))
                    .checked(confirmed),
                Ui.button(new MinecraftText(font, CommonComponents.GUI_DONE))
                    // The vanilla texture already highlights the focused button.
                    .style(style -> style.minWidth(96).height(20).focusOutlineColor(0))
                    .disabled(scope.derived(confirmed, value -> !value))
                    .onClick(this::onClose)
            ).style(style -> style.width(180).maxSize(Length.percent(100), Length.percent(100))
                .padding(10).alignItems(Align.CENTER).gap(8))
                .panelBackground(true);
            return Ui.column(panel).addClass("native")
                .style(style -> style.fill().padding(8).alignItems(Align.CENTER).justifyContent(Justify.CENTER));
        };
    }
}
