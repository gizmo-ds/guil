package dev.aika.guil.graph;

import dev.aika.guil.graph.GraphEditor.Context;
import dev.aika.guil.ui.UiKeyEvent;

/** Optional per-editor input hooks. Return true to consume an event before built-in handling. */
public interface GraphInput {
    /** Consuming a press claims the gesture, including subsequent drags and release. */
    default boolean onMouseDown(Context ctx, int button) { return false; }

    /** Deltas are in viewport units, independent of graph zoom. */
    default boolean onMouseDrag(Context ctx, int button, double dx, double dy) { return false; }

    /** Sent to the pressed surface, even when released outside it. */
    default boolean onMouseUp(Context ctx, int button, boolean inside) { return false; }

    default boolean onMouseMove(Context ctx) { return false; }
    default boolean onMouseScroll(Context ctx, double dx, double dy) { return false; }

    /** A second primary press on the same surface within 350 ms and four host pixels of a click. */
    default boolean onDoubleClick(Context ctx) { return false; }

    /** Only when a graph surface has focus. Coordinates refer to its center. */
    default boolean onKeyDown(Context ctx, UiKeyEvent event) { return false; }

    /** Sent to the surface focused at release, using its center as for a press. */
    default boolean onKeyUp(Context ctx, UiKeyEvent event) { return false; }
}
