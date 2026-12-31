# Gizmo's UI Library · Minecraft integration

[Back to README](../README.md) · English | [简体中文](minecraft.zh-CN.md)

[Standalone screen](#open-a-standalone-screen) · [Items](#draw-a-vanilla-item-and-tooltip) · [Existing screen](#integrate-with-an-existing-screen) · [Slots](#bind-inventory-slots) · [EMI](#reserve-space-in-recipe-viewers)

The [Fabric example](../examples/minecraft-fabric) targets Minecraft Java 1.20.1 with Mojang mappings. Its [client adapter](../examples/minecraft-fabric/src/main/java/dev/aika/guil/minecraft/fabric) lives in the example. Copy the adapter into your mod and add `guil-ui` as described in [Installation](../README.md#installation).

> Copy the adapter from the [Git tag](https://github.com/gizmo-ds/guil/tags) matching your `guil-ui` version, such as `0.5.0`. The screenshots show example styling, not `UiTheme.DEFAULT`. If you copy only the adapter, supply your own [GCSS or painters](ui.md#unstyled-controls), including a readable foreground over the game.

## Run the demo

Run `./gradlew :examples:minecraft-fabric:runClient` from the repository root and choose **GUIL Example** on the title screen.

- **Layout** demonstrates Flexbox, Grid, sizing, positioning and overflow.
- **UI** covers state, controls, containers, overlays and animation. Open **Native Controls** to see vanilla skins and an item tooltip.

<details>
<summary>In-game screenshots · Grid, Controls and Native Controls</summary>

**Layout → Grid**

![Fixed and fractional columns, spanning cells and alignment in the Grid demo](images/minecraft-grid.png)

**UI → Controls**

![The slider, number field and progress bar share a value. Typing GUIL updates the greeting.](images/minecraft-controls.png)

**UI → Native Controls**

![Vanilla panel and button textures with a compass tooltip](images/minecraft-native.png)

</details>

## Choose a screen adapter

### Open a standalone screen

Extend [MinecraftScreen](../examples/minecraft-fabric/src/main/java/dev/aika/guil/minecraft/fabric/MinecraftScreen.java). `createContent` runs once per mount. Resizing keeps the existing tree and its state.

![The SettingsScreen example with Music checked and a Done button](images/minecraft-settings.png)

```java
import dev.aika.guil.minecraft.fabric.MinecraftScreen;
import dev.aika.guil.ui.Element;
import dev.aika.guil.ui.Ui;
import net.minecraft.network.chat.Component;

final class SettingsScreen extends MinecraftScreen {
    SettingsScreen() {
        super(Component.literal("Settings"));
    }

    @Override
    protected Element createContent(int width, int height) {
        return scope -> {
            var music = scope.state(true);
            return Ui.column(
                Ui.checkbox("Music", music),
                Ui.button("Done").onClick(this::onClose)
            ).style(s -> s.fill().center().gap(8));
        };
    }
}
```

Open it from a client event. The checkbox stores its value for this screen only.

```java
net.minecraft.client.Minecraft.getInstance().setScreen(new SettingsScreen());
```

### Draw a vanilla item and tooltip

Replace the body of `createContent` above. Import `MinecraftText` from the [adapter](../examples/minecraft-fabric/src/main/java/dev/aika/guil/minecraft/fabric), `net.minecraft.client.gui.GuiGraphics`, `net.minecraft.world.item.ItemStack` and `net.minecraft.world.item.Items`.

![Hovering over the compass below the screen title shows its item tooltip](images/minecraft-compass.png)

```java
return scope -> {
    var compass = new ItemStack(Items.COMPASS);
    var icon = Ui.custom(ctx -> {
        var graphics = ctx.canvas().unwrap(GuiGraphics.class);
        graphics.renderItem(compass, ctx.bounds().left(), ctx.bounds().top());
    }).style(s -> s.size(16, 16))
      .hostTooltip((canvas, x, y) ->
          canvas.unwrap(GuiGraphics.class).renderTooltip(font, compass, x, y));
    return Ui.column(Ui.hostText(new MinecraftText(font, title)), icon)
        .style(s -> s.fill().center().gap(4));
};
```

The [native controls demo](../examples/minecraft-fabric/src/main/java/dev/aika/guil/examples/fabric/NativeControlsDemoScreen.java) also shows how to use vanilla button textures.

### Integrate with an existing screen

Keep one [MinecraftUi](../examples/minecraft-fabric/src/main/java/dev/aika/guil/minecraft/fabric/MinecraftUi.java) in your `Screen`. Call `ui.init` on every initialization to update the viewport and refresh font metrics.

```java
private MinecraftUi ui;

@Override
protected void init() {
    super.init();
    if (ui == null) ui = new MinecraftUi(minecraft, UiTheme.DEFAULT);
    ui.init(() -> scope -> Ui.text("Hello"), width, height);
}

@Override
public void render(GuiGraphics graphics, int x, int y, float delta) {
    super.render(graphics, x, y, delta);
    if (ui != null) ui.render(graphics, x, y);
}

@Override
public boolean mouseClicked(double x, double y, int button) {
    return (ui != null && ui.mouseClicked(x, y, button)) || super.mouseClicked(x, y, button);
}

@Override
public void removed() {
    if (ui != null) ui.close();
    ui = null;
    super.removed();
}
```

Forward the remaining events as in [MinecraftScreen](../examples/minecraft-fabric/src/main/java/dev/aika/guil/minecraft/fabric/MinecraftScreen.java), including mouse release, movement, dragging and scrolling. Forward presses to `ui.keyPressed(key, scanCode, modifiers)`, releases to `ui.keyReleased(key, scanCode, modifiers)` and characters to `ui.charTyped(character)`. Both regular and container screens should pass unhandled events to vanilla.

Unmapped GLFW keys reach focused custom controls as `UiKey.UNKNOWN` with the original key and scan codes. Minecraft 1.20.1 screen callbacks do not identify repeats; hosts that can distinguish them may use `ui.keyPressed(key, scanCode, modifiers, repeat)`.

## Bind inventory slots

In a [MinecraftContainerScreen](../examples/minecraft-fabric/src/main/java/dev/aika/guil/minecraft/fabric/MinecraftContainerScreen.java) subclass, reserve a 16 × 16 node for the first slot. Bind it after `super.init()` mounts the tree. This assumes the menu has a slot at index 0.

```java
private UiNode anchor;
private UiNode panel;

@Override
protected Element createElement(int width, int height) {
    return scope -> {
        anchor = Ui.column().style(s -> s.size(16, 16).flexShrink(0));
        panel = Ui.column(anchor).style(s -> s.padding(8).backgroundColor(0xFF303840));
        return Ui.column(panel).style(s -> s.fill().center());
    };
}

@Override
protected void init() {
    super.init();
    bindSlot(menu.getSlot(0), anchor);
    registerPanel(panel);
}
```

Call `unbindSlot(menu.getSlot(0))` to restore the original position. Detaching the anchor moves the slot offscreen.

The adapter writes `Slot.x` and `Slot.y`. Include the example's [access widener](../examples/minecraft-fabric/src/main/resources/guil.accesswidener) entries and configure the file in [Loom](../examples/minecraft-fabric/build.gradle.kts) and [fabric.mod.json](../examples/minecraft-fabric/src/main/resources/fabric.mod.json).

## Reserve space in recipe viewers

Only this step needs EMI. `registerPanel(panel)` above registers a panel in the main tree. In your [EMI plugin](../examples/minecraft-fabric/src/main/java/dev/aika/guil/examples/fabric/DemoEmiPlugin.java), use `dev.emi.emi.api.widget.Bounds` and replace `EmiExclusionDemoScreen` with your screen class.

```java
registry.addExclusionArea(EmiExclusionDemoScreen.class, (screen, bounds) -> {
    for (var r : screen.getExclusionRects()) {
        bounds.accept(new Bounds(r.left(), r.top(), r.width(), r.height()));
    }
});
```

Read `getExclusionRects()` on every callback. It returns visible rectangles in screen coordinates, so skip any `leftPos` or `topPos` offset. See [JEI and REI conversions](../examples/minecraft-fabric/README.md).

To test [EMI](../examples/minecraft-fabric/src/main/java/dev/aika/guil/examples/fabric/EmiExclusionDemoScreen.java), open the Survival inventory with an empty cursor, choose **GUIL EMI Demo** and toggle the side panel. Widen the window or reduce GUI scale if the button is hidden.

| Panel hidden | Panel visible |
| --- | --- |
| ![EMI fills the space beside the inventory with items](images/minecraft-emi-closed.png) | ![EMI leaves the registered panel clear and moves items around it](images/minecraft-emi-opened.png) |
