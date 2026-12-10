package dev.aika.guil.examples.fabric;

import dev.aika.guil.Align;
import dev.aika.guil.Justify;
import dev.aika.guil.ui.Element;
import dev.aika.guil.ui.Ui;
import dev.aika.guil.ui.UiTheme;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

final class NativeControlsDemoScreen extends DemoScreen {
    NativeControlsDemoScreen(Screen parent) {
        super(parent, Component.literal("Native Controls"));
    }

    @Override
    protected UiTheme theme() {
        return MinecraftUiHost.VANILLA_BUTTONS;
    }

    @Override
    protected Element createContent(int width, int height) {
        return scope -> {
            var confirmed = scope.state(false);
            return Ui.column(
                Ui.hostText(new MinecraftText(font, title)),
                Ui.checkbox(new MinecraftText(font, CommonComponents.GUI_YES.copy().withStyle(ChatFormatting.YELLOW)))
                    .checked(confirmed),
                Ui.button(new MinecraftText(font, CommonComponents.GUI_DONE))
                    .style(style -> style.minWidth(96).height(20))
                    .disabled(scope.derived(confirmed, value -> !value))
                    .onClick(this::onClose)
            ).style(style -> style.fill().alignItems(Align.CENTER).justifyContent(Justify.CENTER).gap(8));
        };
    }
}
