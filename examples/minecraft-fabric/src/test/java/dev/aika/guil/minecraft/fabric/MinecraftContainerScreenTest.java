package dev.aika.guil.minecraft.fabric;

import dev.aika.guil.Size;
import dev.aika.guil.ui.Ui;
import dev.aika.guil.ui.UiNode;
import dev.aika.guil.ui.UiRect;
import dev.aika.guil.ui.UiRuntime;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MinecraftContainerScreenTest {
    @Test
    void exportsClippedScreenCoordinatesAndPrunesDetachedPanels() {
        UiNode panel = Ui.column().style(style -> style.size(25, 20).flexShrink(0));
        UiNode hidden = Ui.column().visible(false);
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.row(panel, hidden).clip()
            .style(style -> style.size(20, 20)), () -> text -> new Size(text.length(), 8), 10, 15, 100, 100)) {
            List<UiNode> panels = new ArrayList<>(List.of(panel, hidden));
            assertEquals(List.of(new UiRect(10, 15, 30, 35)), MinecraftContainerScreen.exclusionRects(panels, runtime));
            assertEquals(2, panels.size());

            runtime.root().remove(panel);
            runtime.layout();
            assertEquals(List.of(), MinecraftContainerScreen.exclusionRects(panels, runtime));
            assertEquals(List.of(hidden), panels);
        }
    }
}
