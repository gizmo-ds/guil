package dev.aika.guil.ui;

import java.util.Objects;

/** Single-line label nodes owned by composite controls. */
final class Labels {
    private Labels() { }

    static UiNode create(TextContent label) {
        Objects.requireNonNull(label, "label must not be null");
        return label instanceof HostText nativeText ? Ui.hostText(nativeText) : Ui.richText((RichText) label);
    }
}
