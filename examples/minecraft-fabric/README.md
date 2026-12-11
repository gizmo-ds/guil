# Recipe viewer exclusions on Fabric 1.20.1

Register each panel with `registerPanel(panel)` after `super.init()`. The demo screen inherits `getExclusionRects()` from [`MinecraftContainerScreen`](src/main/java/dev/aika/guil/minecraft/fabric/MinecraftContainerScreen.java). It returns the visible parts of those panels as `List<UiRect>` in screen coordinates. Read the list in the viewer's callback so it follows resizing and visibility changes.

## EMI

The running [EMI demo plugin](src/main/java/dev/aika/guil/examples/fabric/DemoEmiPlugin.java) uses `EmiRegistry.addExclusionArea`. Its callback sends one `dev.emi.emi.api.widget.Bounds` per visible rectangle.

```java
registry.addExclusionArea(EmiExclusionDemoScreen.class, (screen, bounds) -> {
    for (var r : screen.getExclusionRects()) {
        bounds.accept(new Bounds(r.left(), r.top(), r.width(), r.height()));
    }
});
```

## JEI

In `IModPlugin.registerGuiHandlers`, register an `IGuiContainerHandler` for your screen. Import `net.minecraft.client.renderer.Rect2i`.

```java
registration.addGuiContainerHandler(EmiExclusionDemoScreen.class,
    new IGuiContainerHandler<EmiExclusionDemoScreen>() {
        @Override
        public List<Rect2i> getGuiExtraAreas(EmiExclusionDemoScreen screen) {
            return screen.getExclusionRects().stream()
                .map(r -> new Rect2i(r.left(), r.top(), r.width(), r.height()))
                .toList();
        }
    });
```

## REI

In `REIClientPlugin.registerExclusionZones`, register a provider for your screen. Import `me.shedaniel.math.Rectangle`.

```java
zones.register(EmiExclusionDemoScreen.class, screen -> screen.getExclusionRects().stream()
    .map(r -> new Rectangle(r.left(), r.top(), r.width(), r.height()))
    .toList());
```
