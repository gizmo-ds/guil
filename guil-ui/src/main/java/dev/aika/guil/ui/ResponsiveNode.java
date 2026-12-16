package dev.aika.guil.ui;

import dev.aika.guil.Node;
import dev.aika.guil.Size;

import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.IntFunction;

final class ResponsiveNode extends UiNode {
    private final Function<? super Size, ? extends UiNode> sizeBuilder;
    private final IntFunction<? extends UiNode> widthBuilder;
    private int builtWidth = -1;
    private int builtHeight;

    ResponsiveNode(Function<? super Size, ? extends UiNode> builder) {
        super(Node.column().fill().minWidth(0).minHeight(0), List.of(), false);
        sizeBuilder = Objects.requireNonNull(builder, "responsive builder must not be null");
        widthBuilder = null;
    }

    ResponsiveNode(IntFunction<? extends UiNode> builder) {
        super(Node.column().fillWidth().minWidth(0), List.of(), false);
        widthBuilder = Objects.requireNonNull(builder, "responsive width builder must not be null");
        sizeBuilder = null;
    }

    @Override
    void onAfterLayout() {
        if (isEffectivelyVisible()) runtime.afterGeometry(this);
    }

    @Override
    void onGeometryReady() {
        UiRect content = contentBounds();
        int width = content.width();
        int height = content.height();
        if (width == builtWidth && (widthBuilder != null || height == builtHeight)) return;

        UiNode child = widthBuilder != null ? widthBuilder.apply(width) : sizeBuilder.apply(new Size(width, height));
        Objects.requireNonNull(child, "responsive builder returned null");
        if (child.parent() != this) replaceChildrenInternal(List.of(child));
        builtWidth = width;
        builtHeight = height;
    }
}
