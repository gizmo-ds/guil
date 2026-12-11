package dev.aika.guil.examples.fabric;

import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.widget.Bounds;

public final class DemoEmiPlugin implements EmiPlugin {
    @Override
    public void register(EmiRegistry registry) {
        registry.addExclusionArea(EmiExclusionDemoScreen.class, (screen, bounds) -> {
            for (var rect : screen.getExclusionRects()) {
                bounds.accept(new Bounds(rect.left(), rect.top(), rect.width(), rect.height()));
            }
        });
    }
}
