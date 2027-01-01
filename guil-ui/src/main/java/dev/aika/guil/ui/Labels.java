package dev.aika.guil.ui;

import java.util.ArrayList;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

/** Creates text nodes and updates labels owned by composite controls. */
final class Labels {
    private Labels() { }

    static UiNode create(TextContent label) {
        return create(label, false, TextHorizontalAlign.START);
    }

    static UiNode create(TextContent label, boolean wrap, TextHorizontalAlign align) {
        Objects.requireNonNull(label, "label must not be null");
        return label instanceof HostText host ? new HostTextNode(host).wrap(wrap).align(align)
            : new TextNode((RichText) label, wrap).align(align);
    }

    static <T> Function<T, RichText> plain(Function<? super T, String> formatter) {
        Objects.requireNonNull(formatter, "formatter must not be null");
        return value -> RichText.plain(formatter.apply(value));
    }

    static <S extends FluentNode<S>, T> S bind(FluentNode<S> owner, ReadOnlyState<T> state,
            Function<? super T, ? extends TextContent> formatter, Consumer<TextContent> setLabel) {
        Objects.requireNonNull(formatter, "formatter must not be null");
        owner.bindReplacing("label", state, value -> setLabel.accept(formatter.apply(value)));
        return owner.self();
    }

    static <S extends UiNode, T> S bind(S owner, int index, int size, ReadOnlyState<T> state,
            Function<? super T, ? extends TextContent> formatter, Consumer<TextContent> setLabel) {
        Objects.checkIndex(index, size);
        Objects.requireNonNull(formatter, "formatter must not be null");
        owner.bindReplacing("label:" + index, state, value -> setLabel.accept(formatter.apply(value)));
        return owner;
    }

    static UiNode update(UiNode parent, UiNode current, TextContent label) {
        if (current == null || current.parent != parent) {
            UiNode next = create(label).partOf(parent, "label");
            parent.add(next);
            return next;
        }
        Objects.requireNonNull(label, "label must not be null");
        UiNode next;
        if (current instanceof TextNode text) {
            if (label instanceof RichText rich) return text.richText(rich);
            next = new HostTextNode((HostText) label).align(text.align()).wrap(text.wrap()).scale(text.scale());
        } else {
            HostTextNode text = (HostTextNode) current;
            if (label instanceof HostText host) return text.text(host);
            next = new TextNode((RichText) label, text.wrap()).align(text.align()).scale(text.scale());
        }
        next.style(current.baseStyle());
        if (current.partOwner != null) next.partOf(current.partOwner, current.partName);
        var children = new ArrayList<>(parent.children);
        children.set(children.indexOf(current), next);
        parent.replaceChildrenInternal(children);
        return next;
    }
}
