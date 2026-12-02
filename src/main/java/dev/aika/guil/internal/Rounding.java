package dev.aika.guil.internal;

import dev.aika.guil.Edges;
import dev.aika.guil.Layout;

/**
 * Layout rounding and unrounded-publication pass matching Taffy v0.12.2 {@code round_layout}.
 */
public final class Rounding {

    private Rounding() {
    }

    public static void publish(LayoutTransaction tx, NodeState root, boolean round) {
        if (round) {
            roundInner(tx, root, 0.0f, 0.0f);
        } else {
            publishUnroundedInner(tx, root);
        }
    }

    private static void publishUnroundedInner(LayoutTransaction tx, NodeState node) {
        Layout unrounded = tx.getUnroundedForRounding(node);
        tx.stageFinal(node, unrounded);
        for (int i = 0; i < node.children.size(); i++) {
            publishUnroundedInner(tx, node.children.get(i));
        }
    }

    private static void roundInner(LayoutTransaction tx, NodeState node, float cumulativeX, float cumulativeY) {
        Layout u = tx.getUnroundedForRounding(node);
        float cumX = cumulativeX + u.x();
        float cumY = cumulativeY + u.y();

        float rx = FloatMath.round(u.x());
        float ry = FloatMath.round(u.y());
        float rw = FloatMath.round(cumX + u.width()) - FloatMath.round(cumX);
        float rh = FloatMath.round(cumY + u.height()) - FloatMath.round(cumY);
        float rScrollW = FloatMath.round(u.scrollbarWidth());
        float rScrollH = FloatMath.round(u.scrollbarHeight());

        Edges ub = u.border();
        Edges rBorder = new Edges(
            FloatMath.round(cumY + ub.top()) - FloatMath.round(cumY),
            FloatMath.round(cumX + u.width()) - FloatMath.round(cumX + u.width() - ub.right()),
            FloatMath.round(cumY + u.height()) - FloatMath.round(cumY + u.height() - ub.bottom()),
            FloatMath.round(cumX + ub.left()) - FloatMath.round(cumX)
        );

        Edges up = u.padding();
        Edges rPadding = new Edges(
            FloatMath.round(cumY + up.top()) - FloatMath.round(cumY),
            FloatMath.round(cumX + u.width()) - FloatMath.round(cumX + u.width() - up.right()),
            FloatMath.round(cumY + u.height()) - FloatMath.round(cumY + u.height() - up.bottom()),
            FloatMath.round(cumX + up.left()) - FloatMath.round(cumX)
        );

        float rContentW = FloatMath.round(cumX + u.contentWidth()) - FloatMath.round(cumX);
        float rContentH = FloatMath.round(cumY + u.contentHeight()) - FloatMath.round(cumY);

        Layout rounded = new Layout(
            u.order(),
            rx,
            ry,
            rw,
            rh,
            rContentW,
            rContentH,
            rScrollW,
            rScrollH,
            rPadding,
            rBorder,
            u.margin()
        );
        tx.stageFinal(node, rounded);

        for (int i = 0; i < node.children.size(); i++) {
            roundInner(tx, node.children.get(i), cumX, cumY);
        }
    }
}
