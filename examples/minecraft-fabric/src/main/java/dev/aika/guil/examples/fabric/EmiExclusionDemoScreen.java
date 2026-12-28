package dev.aika.guil.examples.fabric;

import dev.aika.guil.examples.shared.DemoStyles;
import dev.aika.guil.minecraft.fabric.MinecraftContainerScreen;
import dev.aika.guil.ui.Button;
import dev.aika.guil.ui.Element;
import dev.aika.guil.ui.Ui;
import dev.aika.guil.ui.UiNode;
import dev.aika.guil.ui.UiTheme;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;

final class EmiExclusionDemoScreen extends MinecraftContainerScreen<InventoryMenu> {
    private UiNode panel;
    private Button toggle;
    private boolean panelShown = true;

    EmiExclusionDemoScreen(Player player) {
        super(player.inventoryMenu, player.getInventory(), Component.translatable("container.crafting"));
        titleLabelX = 97;
    }

    @Override
    protected UiTheme theme() {
        return DemoTheme.VANILLA_CONTROLS;
    }

    @Override
    protected Element createElement(int width, int height) {
        return scope -> {
            panel = Ui.column(Ui.text("EMI panel"), Ui.multilineText("Items leave this panel clear."))
                .style(style -> style.absolute().padding(8).gap(6).textColor(0xFF404040).textShadow(false))
                .panelBackground(true);
            toggle = Ui.button("Hide panel").onClick(() -> {
                panelShown = !panelShown;
                panel.visible(panelShown);
                toggle.label(panelShown ? "Hide panel" : "Show panel");
            });
            return Ui.column(panel, toggle).addClass("native").style(style -> style.fill()).clip();
        };
    }

    @Override
    protected void init() {
        super.init();
        runtime().styleSheet(DemoStyles.SHEET);
        int panelX = leftPos + imageWidth + 6;
        int panelWidth = Math.max(0, Math.min(108, width - panelX - 4));
        boolean hasRoom = panelWidth >= 72;
        panel.style(style -> style.left(panelX).top(topPos + 24).width(panelWidth));
        panel.visible(hasRoom && panelShown);
        // The vanilla texture already highlights the focused button.
        toggle.style(style -> style.absolute().left(leftPos + 100).top(topPos + 57).size(68, 16).focusOutlineColor(0));
        toggle.visible(hasRoom);
        registerPanel(panel);
    }

    @Override
    protected void renderContainerBackground(GuiGraphics graphics, float delta, int mouseX, int mouseY) {
        graphics.blit(INVENTORY_LOCATION, leftPos, topPos, 0, 0, imageWidth, imageHeight);
        int x = leftPos + 51;
        int y = topPos + 75;
        InventoryScreen.renderEntityInInventoryFollowsMouse(graphics, x, y, 30, x - mouseX, y - 25 - mouseY,
            minecraft.player);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, titleLabelX, titleLabelY, 0x404040, false);
    }
}
