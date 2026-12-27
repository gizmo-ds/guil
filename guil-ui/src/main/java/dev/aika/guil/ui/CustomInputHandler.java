package dev.aika.guil.ui;

/** Optional input event hooks for {@link CustomNode} or host-widget bridges. */
public interface CustomInputHandler {
    default boolean onMouseDown(UiNode node, double x, double y, int button) { return false; }
    default boolean onMouseUp(UiNode node, double x, double y, int button, boolean inside) { return false; }
    default boolean onMouseMove(UiNode node, double x, double y) { return false; }
    default boolean onMouseDrag(UiNode node, double x, double y, int button, double deltaX, double deltaY) { return false; }
    default boolean onMouseScroll(UiNode node, double x, double y, double deltaX, double deltaY) { return false; }
    /** Receives presses and repeats, including unmapped keys. Tab presses navigate focus. */
    default boolean onKeyDown(UiNode node, UiKeyEvent event) { return false; }
    /** Sent to the control focused at release, not necessarily the one that received the press. */
    default boolean onKeyUp(UiNode node, UiKeyEvent event) { return false; }
    /** Whether the focused node is editing text. This does not affect delivery of {@link #onCharTyped(UiNode, int)}. */
    default boolean capturesTextInput(UiNode node) { return false; }
    default boolean onCharTyped(UiNode node, int codePoint) { return false; }
}
