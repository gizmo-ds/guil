# Gizmo's UI Library · Minecraft 接入

[返回首页](../README.zh-CN.md) · [English](minecraft.md) | 简体中文

[独立界面](#打开独立界面) · [物品](#绘制原版物品和提示) · [已有界面](#接入已有界面) · [槽位](#绑定物品栏槽位) · [EMI](#让配方查看器避让面板)

[Fabric 示例](../examples/minecraft-fabric)面向 Minecraft Java 1.20.1，使用 Mojang 映射。[客户端适配器](../examples/minecraft-fabric/src/main/java/dev/aika/guil/minecraft/fabric)随示例提供。把适配器复制到模组中，再按[安装说明](../README.zh-CN.md#安装)添加 `guil-ui` 依赖。

> 请从与 `guil-ui` 版本一致的 [Git 标签](https://github.com/gizmo-ds/guil/tags)（如 `0.5.0`）复制适配器。截图展示的是示例外观，不是 `UiTheme.DEFAULT`。如果只复制适配器，请自行提供 [GCSS 或绘制器](ui.zh-CN.md#无预设样式的控件)，并选择能在游戏背景上清晰显示的文字颜色。

## 运行示例

在仓库根目录运行 `./gradlew :examples:minecraft-fabric:runClient`，在标题界面点击 **GUIL Example**。

- **Layout** 演示 Flexbox、Grid、尺寸、定位和溢出。
- **UI** 演示状态、控件、容器、弹层和动画。打开 **Native Controls** 可以查看原版皮肤和物品提示。

<details>
<summary>查看游戏截图 · 网格布局、表单控件和原版控件</summary>

**Layout → Grid**

![网格示例中的固定列宽、比例分配、跨行跨列和单元格对齐](images/minecraft-grid.png)

**UI → Controls**

![滑块、数字框和进度条共用一个值，输入 GUIL 后问候语同步更新](images/minecraft-controls.png)

**UI → Native Controls**

![使用原版贴图的面板和按钮，以及指南针的物品提示](images/minecraft-native.png)

</details>

## 选择界面适配器

### 打开独立界面

继承 [MinecraftScreen](../examples/minecraft-fabric/src/main/java/dev/aika/guil/minecraft/fabric/MinecraftScreen.java)。每次挂载只调用一次 `createContent`，窗口缩放时保留节点树和状态。

![SettingsScreen 示例中已勾选的 Music 复选框和 Done 按钮](images/minecraft-settings.png)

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

在客户端事件中打开界面。勾选状态只保留到界面关闭。

```java
net.minecraft.client.Minecraft.getInstance().setScreen(new SettingsScreen());
```

### 绘制原版物品和提示

替换上例的 `createContent` 方法体。导入[适配器](../examples/minecraft-fabric/src/main/java/dev/aika/guil/minecraft/fabric)里的 `MinecraftText`，以及 `net.minecraft.client.gui.GuiGraphics`、`net.minecraft.world.item.ItemStack` 和 `net.minecraft.world.item.Items`。

![鼠标悬停在标题下方的指南针上时显示物品提示](images/minecraft-compass.png)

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

[原版控件示例](../examples/minecraft-fabric/src/main/java/dev/aika/guil/examples/fabric/NativeControlsDemoScreen.java)还展示了如何使用原版按钮贴图。

### 接入已有界面

在已有 `Screen` 中保存一个 [MinecraftUi](../examples/minecraft-fabric/src/main/java/dev/aika/guil/minecraft/fabric/MinecraftUi.java)。每次初始化都调用 `ui.init`，更新视口和字体度量。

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

按 [MinecraftScreen](../examples/minecraft-fabric/src/main/java/dev/aika/guil/minecraft/fabric/MinecraftScreen.java) 转发其余事件，包括鼠标释放、移动、拖动和滚动。按下和松开按键时分别调用 `ui.keyPressed(key, scanCode, modifiers)` 和 `ui.keyReleased(key, scanCode, modifiers)`，字符输入调用 `ui.charTyped(character)`。普通界面和容器界面都应把未处理的事件交给原版。

未映射的 GLFW 按键会以 `UiKey.UNKNOWN` 交给聚焦的自定义控件，并保留原始键码和扫描码。Minecraft 1.20.1 的界面回调不区分首次按下与长按重复；能区分的宿主可调用 `ui.keyPressed(key, scanCode, modifiers, repeat)`。

## 绑定物品栏槽位

在 [MinecraftContainerScreen](../examples/minecraft-fabric/src/main/java/dev/aika/guil/minecraft/fabric/MinecraftContainerScreen.java) 子类中，为第一个槽位预留 16 × 16 的节点。等 `super.init()` 挂载节点树后再绑定。示例假设菜单有索引为 0 的槽位。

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

调用 `unbindSlot(menu.getSlot(0))` 恢复原位。直接移除锚点会把槽位移到屏幕外。

适配器会写入 `Slot.x` 和 `Slot.y`。请合入示例中的 [Access Widener 条目](../examples/minecraft-fabric/src/main/resources/guil.accesswidener)，并在 [Loom](../examples/minecraft-fabric/build.gradle.kts) 和 [fabric.mod.json](../examples/minecraft-fabric/src/main/resources/fabric.mod.json) 中配置该文件。

## 让配方查看器避让面板

只有这一步需要 EMI。上例用 `registerPanel(panel)` 注册主界面树中的面板。在 [EMI 插件](../examples/minecraft-fabric/src/main/java/dev/aika/guil/examples/fabric/DemoEmiPlugin.java)中导入 `dev.emi.emi.api.widget.Bounds`，将 `EmiExclusionDemoScreen` 换成你的界面类。

```java
registry.addExclusionArea(EmiExclusionDemoScreen.class, (screen, bounds) -> {
    for (var r : screen.getExclusionRects()) {
        bounds.accept(new Bounds(r.left(), r.top(), r.width(), r.height()));
    }
});
```

每次回调都重新读取 `getExclusionRects()`。返回的可见区域已使用屏幕坐标，无需再加 `leftPos` 或 `topPos`。另见 [JEI 和 REI 坐标转换](../examples/minecraft-fabric/README.md)。

要测试 [EMI](../examples/minecraft-fabric/src/main/java/dev/aika/guil/examples/fabric/EmiExclusionDemoScreen.java)，在生存模式打开物品栏，放下手中拖动的物品，点击 **GUIL EMI Demo** 并切换侧栏。看不到按钮时，加宽窗口或调低 GUI 缩放。

| 隐藏侧栏 | 显示侧栏 |
| --- | --- |
| ![EMI 物品列表填满物品栏右侧空间](images/minecraft-emi-closed.png) | ![EMI 物品列表绕开已注册的侧栏面板](images/minecraft-emi-opened.png) |
