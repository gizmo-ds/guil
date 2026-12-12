# Gizmo's UI Library · Minecraft integration

[Back to README](../README.md) · English | [简体中文](minecraft.zh-CN.md)

The [Fabric example](../examples/minecraft-fabric) targets Minecraft Java 1.20.1 with Mojang mappings. Its [client adapter](../examples/minecraft-fabric/src/main/java/dev/aika/guil/minecraft/fabric) lives in the example. Copy the adapter into your mod and add `guil-ui` as described in [Installation](../README.md#installation).

## Run the demo

Run `./gradlew :examples:minecraft-fabric:runClient` from the repository root and choose **GUIL Example** on the title screen.

- **Layout** demonstrates Flexbox, Grid, sizing, positioning and overflow.
- **UI** covers state, controls, containers, overlays and animation. Open **Native Controls** to see vanilla skins and an item tooltip.

## Choose a screen adapter

For a standalone screen, extend [`MinecraftScreen`](../examples/minecraft-fabric/src/main/java/dev/aika/guil/minecraft/fabric/MinecraftScreen.java) and return an `Element` from `createContent(width, height)`. The screen mounts the tree once and keeps its state across resizes.

If you already have a screen class, keep a [`MinecraftUi`](../examples/minecraft-fabric/src/main/java/dev/aika/guil/minecraft/fabric/MinecraftUi.java) instance on it. Call `init` on every screen initialization so the adapter can resize the runtime and refresh text metrics. Call `render` each frame, give GUIL the first chance to handle input, and forward unhandled events to vanilla. Call `close()` when the screen is removed.

## Bind inventory slots

Extend [`MinecraftContainerScreen`](../examples/minecraft-fabric/src/main/java/dev/aika/guil/minecraft/fabric/MinecraftContainerScreen.java) to keep vanilla inventory rendering and gestures. Build the tree in `createElement(width, height)`. After `super.init()`, call `bindSlot(slot, node)` to position a slot at a mounted node in the root tree. `unbindSlot(slot)` restores its original coordinates.

The adapter writes `Slot.x` and `Slot.y`. Include the example's [access widener](../examples/minecraft-fabric/src/main/resources/guil.accesswidener) entries and configure the file in [Loom](../examples/minecraft-fabric/build.gradle.kts) and [fabric.mod.json](../examples/minecraft-fabric/src/main/resources/fabric.mod.json).

## Reserve space in recipe viewers

After `super.init()`, call `registerPanel(node)` for each panel. Read `getExclusionRects()` in the viewer's callback to get the current visible rectangles in screen coordinates. See the [EMI, JEI and REI snippets](../examples/minecraft-fabric/README.md) for the coordinate conversions.

To try the [EMI demo](../examples/minecraft-fabric/src/main/java/dev/aika/guil/examples/fabric/EmiExclusionDemoScreen.java), open the inventory in a Survival world. Put down any stack held by the cursor, choose **GUIL EMI Demo** and toggle the side panel. The item list should make room for it. If the toggle is hidden, widen the window or lower the GUI scale. Only the example depends on EMI.
