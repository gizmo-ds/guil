package dev.aika.guil.ui;

import dev.aika.guil.Direction;

/**
 * Text-local constraints. Width may be infinite during intrinsic measurement. Align is physical:
 * START means left, END means right. Scale is applied by the node, not by the layout engine.
 * The metrics revision changes on host font invalidation, independently of the available width.
 */
public record TextLayoutRequest(float maxWidth, boolean wrap, Direction direction,
                                TextHorizontalAlign align, float scale, long metricsRevision) { }
