package dev.aika.guil.ui;

import dev.aika.guil.Measure;
import dev.aika.guil.Node;

/** UI node with custom measurement, painting, post-layout callbacks, and input hooks. */
public final class CustomNode extends CustomControl<CustomNode> {
    @Override
    CustomNode self() { return this; }

    @Override String defaultStyleType() { return "custom"; }

    CustomNode() { this(null, null); }

    CustomNode(Measure measure, CustomPainter painter) {
        super(measure == null ? Node.leaf() : Node.leaf(measure), painter);
    }

    /** Sets or clears the measurement callback (requires no children). */
    public CustomNode measure(Measure measure) {
        checkMutation();
        if (measure != null && !children.isEmpty()) {
            throw new IllegalArgumentException("Cannot set a Measure on a CustomNode that has children");
        }
        layout.measure(measure);
        markDirty();
        return this;
    }

    public CustomNode invalidateMeasure() {
        checkMutation();
        layout.invalidateMeasure();
        markDirty();
        return this;
    }
}
