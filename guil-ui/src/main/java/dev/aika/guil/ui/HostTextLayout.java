package dev.aika.guil.ui;

import dev.aika.guil.Size;

/** A retained native layout, in unscaled text pixels. Do not bake paint-only styles into geometry. */
public interface HostTextLayout {
    Size size();

    /** Draw at the supplied origin using the current resolved runs. The node applies scale and clipping. */
    void paint(PaintContext context, UiRect bounds, ResolvedText text);

    /** Source index at coordinates relative to the paint bounds' top left, or -1 on a miss. */
    int runIndexAt(float x, float y);
}
