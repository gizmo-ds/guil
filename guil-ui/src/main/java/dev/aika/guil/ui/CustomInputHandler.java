package dev.aika.guil.ui;

/** Optional input event hooks for {@link CustomNode} or host-widget bridges. */
public interface CustomInputHandler {
    default boolean onMouseDown(UiNode node, double x, double y, int button) { return false; }
    default boolean onMouseUp(UiNode node, double x, double y, int button, boolean inside) {
        return onMouseUp(node, x, y, button);
    }
    default boolean onMouseUp(UiNode node, double x, double y, int button) { return false; }
    default boolean onMouseMove(UiNode node, double x, double y) { return false; }
    default boolean onMouseDrag(UiNode node, double x, double y, int button, double deltaX, double deltaY) { return false; }
    default boolean onMouseScroll(UiNode node, double x, double y, double deltaX, double deltaY) { return false; }
    default boolean onKeyDown(UiNode node, UiKey key, int modifiers) {
        return onKeyDown(node, key, KeyModifiers.has(modifiers, KeyModifiers.SHIFT));
    }
    default boolean onKeyDown(UiNode node, UiKey key, boolean shift) { return false; }
    /** Whether the focused node is editing text. This does not affect delivery of {@link #onCharTyped(UiNode, int)}. */
    default boolean capturesTextInput(UiNode node) { return false; }
    default boolean onCharTyped(UiNode node, int codePoint) {
        return Character.isBmpCodePoint(codePoint) && onCharTyped(node, (char) codePoint);
    }
    default boolean onCharTyped(UiNode node, char codePoint) { return false; }
}
