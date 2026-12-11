package dev.aika.guil.examples.fabric;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;

public final class FabricDemo implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (screen instanceof TitleScreen) {
                Screens.getButtons(screen).add(Button.builder(Component.literal("GUIL Example"),
                    button -> client.setScreen(DemoMenuScreen.root(screen))).bounds(4, 4, 96, 20).build());
            } else if (screen instanceof InventoryScreen) {
                Screens.getButtons(screen).add(Button.builder(Component.literal("GUIL EMI Demo"), button -> {
                    var player = client.player;
                    if (player != null && player.inventoryMenu.getCarried().isEmpty()) {
                        client.setScreen(new EmiExclusionDemoScreen(player));
                    }
                }).bounds((width - 100) / 2, Math.max(4, (height - 166) / 2 - 24), 100, 20).build());
            }
        });
    }
}
