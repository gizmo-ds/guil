package dev.aika.guil.minecraft.fabric;

import dev.aika.guil.ui.Element;
import dev.aika.guil.ui.UiNode;
import dev.aika.guil.ui.UiRect;
import dev.aika.guil.ui.UiRuntime;
import dev.aika.guil.ui.UiTheme;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * An {@link AbstractContainerScreen} whose layout is a GUIL tree while vanilla slot interaction
 * stays intact.
 *
 * <p>The screen background is painted first, then an optional
 * {@link #renderContainerBackground(GuiGraphics, float, int, int) native container background},
 * then the GUIL root, then the vanilla inventory and its native tooltip, and finally GUIL
 * overlays. GUIL popups and tooltips therefore sit above 3D item stacks and entity models.</p>
 *
 * <p>{@link #renderBg(GuiGraphics, float, int, int)} is final and empty: the GUIL root owns the
 * container background, and vanilla's {@code renderBg} call inside {@code super.render} must not
 * paint over it. Put native background art in
 * {@link #renderContainerBackground(GuiGraphics, float, int, int)} instead.</p>
 */
public abstract class MinecraftContainerScreen<T extends AbstractContainerMenu> extends AbstractContainerScreen<T> {
    private final List<SlotBinding> slotBindings = new ArrayList<>();
    private final List<UiNode> panels = new ArrayList<>();

    private MinecraftUi ui;
    private boolean suppressNativeHover;
    private int guilButtons;

    public MinecraftContainerScreen(T menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    /**
     * Builds the root element for the initial viewport size. Called once, on the first
     * {@link #init()}; resizes only re-lay-out the existing tree, so this must not depend on
     * later width/height values.
     */
    protected abstract Element createElement(int width, int height);

    /** Theme passed to the shared {@link MinecraftUi}. Override to customize colors or painters. */
    protected UiTheme theme() {
        return UiTheme.DEFAULT;
    }

    /**
     * Returns the mounted runtime, or {@code null} before {@link #init()} and after
     * {@link #removed()}. Use it to open overlays from container UI callbacks.
     */
    protected final UiRuntime runtime() {
        return ui == null ? null : ui.runtime();
    }

    @Override
    protected void init() {
        super.init();
        if (ui == null) ui = new MinecraftUi(minecraft, theme());
        ui.init(() -> createElement(width, height), width, height);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        renderBackground(graphics);
        renderContainerBackground(graphics, delta, mouseX, mouseY);
        if (runtime() == null) {
            renderNativeLayer(graphics, mouseX, mouseY, delta);
        } else {
            ui.render(graphics, mouseX, mouseY,
                () -> renderNativeLayer(graphics, mouseX, mouseY, delta));
        }
    }

    /**
     * Paints an optional native container background. Called after the screen background and
     * before the GUIL root. Use this instead of {@code renderBg}, which is reserved as a no-op so
     * native background art cannot cover the GUIL tree.
     */
    protected void renderContainerBackground(GuiGraphics graphics, float delta, int mouseX, int mouseY) {
    }

    @Override
    protected final void renderBg(GuiGraphics graphics, float delta, int mouseX, int mouseY) {
        // The GUIL root paints the background before super.render draws the native inventory.
    }

    @Override
    public void removed() {
        for (SlotBinding binding : slotBindings) restore(binding);
        slotBindings.clear();
        panels.clear();
        guilButtons = 0;
        MinecraftUi previous = ui;
        ui = null;
        try {
            if (previous != null) previous.close();
        } finally {
            super.removed();
        }
    }

    /**
     * Links a vanilla slot to a node mounted in the screen's GUIL root tree. The slot follows the
     * node's {@link UiNode#visibleBounds() visible bounds} until it is explicitly unbound or the
     * screen closes. If the node is later detached, the slot is parked offscreen; it does not
     * reappear at its old position.
     *
     * <p>The new node is validated before an existing binding is replaced.</p>
     */
    protected final void bindSlot(Slot slot, UiNode node) {
        Objects.requireNonNull(slot, "slot");
        Objects.requireNonNull(node, "node");
        if (!menu.slots.contains(slot)) {
            throw new IllegalArgumentException("Slot does not belong to this screen's menu");
        }
        UiRuntime runtime = requireRuntime();
        if (!isLive(node, runtime)) {
            throw new IllegalArgumentException("Node must be mounted in the screen's GUIL root tree");
        }
        SlotBinding binding = findSlotBinding(slot);
        if (binding == null) slotBindings.add(new SlotBinding(slot, node, slot.x, slot.y));
        else binding.node = node;
    }

    /** Removes a slot binding and restores the slot's original vanilla coordinates. */
    protected final void unbindSlot(Slot slot) {
        Objects.requireNonNull(slot, "slot");
        SlotBinding binding = findSlotBinding(slot);
        if (binding == null) return;
        slotBindings.remove(binding);
        restore(binding);
    }

    /**
     * Registers a panel whose visible bounds should be excluded from JEI/REI/EMI overlay areas.
     * The node must be part of the screen's root tree, not an overlay. Registration is explicit;
     * panels are not discovered from the tree.
     */
    protected final void registerPanel(UiNode panel) {
        Objects.requireNonNull(panel, "panel");
        UiRuntime runtime = requireRuntime();
        if (!isLive(panel, runtime)) {
            throw new IllegalArgumentException("Panel must be mounted in the screen's GUIL root tree");
        }
        if (!panels.contains(panel)) panels.add(panel);
    }

    /** Removes a panel registration. */
    protected final void unregisterPanel(UiNode panel) {
        Objects.requireNonNull(panel, "panel");
        panels.remove(panel);
    }

    /**
     * Returns the visible bounds of all registered panels in screen coordinates. Detached,
     * hidden and fully offscreen panels are omitted. The returned list is an immutable snapshot
     * suitable for JEI/REI/EMI exclusion areas.
     */
    public final List<UiRect> getExclusionRects() {
        UiRuntime runtime = runtime();
        if (runtime == null) return List.of();
        runtime.layout();
        return exclusionRects(panels, runtime);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int mask = 1 << button;
        guilButtons &= ~mask;
        MinecraftUi current = ui;
        if (current != null && current.mouseClicked(mouseX, mouseY, button)) {
            if (ui == current) guilButtons |= mask;
            return true;
        }
        syncSlotsForInput();
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        int mask = 1 << button;
        if ((guilButtons & mask) != 0) {
            guilButtons &= ~mask;
            if (ui != null) ui.mouseReleased(mouseX, mouseY, button);
            // Never leak a GUIL-owned release to vanilla's outside-drop handler.
            return true;
        }
        syncSlotsForInput();
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if ((guilButtons & (1 << button)) != 0) {
            if (ui != null) ui.mouseDragged(mouseX, mouseY, button, dragX, dragY);
            return true;
        }
        syncSlotsForInput();
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        if (ui != null && ui.mouseMoved(mouseX, mouseY)) return;
        super.mouseMoved(mouseX, mouseY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (ui != null && ui.mouseScrolled(mouseX, mouseY, delta)) return true;
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (ui != null && ui.keyPressed(keyCode, scanCode, modifiers)) return true;
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (ui != null && ui.keyReleased(keyCode, scanCode, modifiers)) return true;
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (ui != null && ui.charTyped(codePoint)) return true;
        return super.charTyped(codePoint, modifiers);
    }

    /**
     * Extends vanilla's image-based outside test with bound slot nodes and registered panels.
     * This covers slots moved outside the vanilla image and panels that extend the container.
     */
    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int guiLeft, int guiTop, int mouseButton) {
        if (!super.hasClickedOutside(mouseX, mouseY, guiLeft, guiTop, mouseButton)) return false;
        return !isOverGuiGeometry(mouseX, mouseY);
    }

    /**
     * Suppresses the native tooltip while GUIL captures the pointer. Called before overlays.
     */
    @Override
    protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        if (isGuiBlockingPointer(mouseX, mouseY)) return;
        super.renderTooltip(graphics, mouseX, mouseY);
    }

    /**
     * Suppresses hover/highlight only while the native inventory is being painted and the GUIL
     * layer captures the pointer. Native drag and cursor coordinates are untouched.
     */
    @Override
    protected boolean isHovering(int x, int y, int width, int height, double mouseX, double mouseY) {
        if (suppressNativeHover) return false;
        return super.isHovering(x, y, width, height, mouseX, mouseY);
    }

    private void renderNativeLayer(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        syncSlots();
        suppressNativeHover = isGuiBlockingPointer(mouseX, mouseY);
        try {
            super.render(graphics, mouseX, mouseY, delta);
        } finally {
            suppressNativeHover = false;
        }
        renderTooltip(graphics, mouseX, mouseY);
    }

    private void syncSlotsForInput() {
        UiRuntime runtime = runtime();
        if (runtime == null) return;
        runtime.layout();
        syncSlots();
    }

    private void syncSlots() {
        UiRuntime runtime = runtime();
        if (runtime == null) return;
        for (SlotBinding binding : slotBindings) {
            if (!isLive(binding.node, runtime)) binding.node = null;
            UiRect bounds = binding.node == null ? UiRect.EMPTY : binding.node.visibleBounds();
            boolean visible = bounds.width() >= 16 && bounds.height() >= 16;
            binding.slot.x = visible ? bounds.left() + (bounds.width() - 16) / 2 - leftPos : -10_000;
            binding.slot.y = visible ? bounds.top() + (bounds.height() - 16) / 2 - topPos : -10_000;
        }
    }

    private boolean isOverGuiGeometry(double mouseX, double mouseY) {
        UiRuntime runtime = runtime();
        if (runtime == null) return false;
        runtime.layout();
        for (SlotBinding binding : slotBindings) {
            if (isLive(binding.node, runtime) && binding.node.visibleBounds().contains(mouseX, mouseY)) {
                return true;
            }
        }
        for (UiNode panel : panels) {
            if (isLive(panel, runtime) && panel.visibleBounds().contains(mouseX, mouseY)) {
                return true;
            }
        }
        return false;
    }

    static List<UiRect> exclusionRects(List<UiNode> panels, UiRuntime runtime) {
        panels.removeIf(panel -> !isLive(panel, runtime));
        return panels.stream().map(UiNode::visibleBounds).filter(bounds -> !bounds.isEmpty()).toList();
    }

    private static boolean isLive(UiNode node, UiRuntime runtime) {
        UiNode root = runtime.root();
        for (UiNode current = node; current != null; current = current.parent()) {
            if (current == root) return true;
        }
        return false;
    }

    private boolean isGuiBlockingPointer(double mouseX, double mouseY) {
        UiRuntime runtime = runtime();
        return runtime != null && runtime.capturesPointerAt(mouseX, mouseY);
    }

    private UiRuntime requireRuntime() {
        UiRuntime runtime = runtime();
        if (runtime == null) {
            throw new IllegalStateException("GUIL runtime is not initialized; bind nodes from init() or later");
        }
        return runtime;
    }

    private SlotBinding findSlotBinding(Slot slot) {
        for (SlotBinding binding : slotBindings) {
            if (binding.slot == slot) return binding;
        }
        return null;
    }

    private static void restore(SlotBinding binding) {
        binding.slot.x = binding.originalX;
        binding.slot.y = binding.originalY;
    }

    private static final class SlotBinding {
        final Slot slot;
        UiNode node;
        final int originalX;
        final int originalY;

        SlotBinding(Slot slot, UiNode node, int originalX, int originalY) {
            this.slot = slot;
            this.node = node;
            this.originalX = originalX;
            this.originalY = originalY;
        }
    }
}
