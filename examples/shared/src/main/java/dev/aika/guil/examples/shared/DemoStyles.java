package dev.aika.guil.examples.shared;

import dev.aika.guil.ui.CssParser;
import dev.aika.guil.ui.CssStyleSheet;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

/** JVM examples share one parsed copy of their application stylesheet. */
public final class DemoStyles {
    public static final CssStyleSheet SHEET = load();

    private DemoStyles() { }

    private static CssStyleSheet load() {
        try (var input = Objects.requireNonNull(DemoStyles.class.getResourceAsStream("/guil-demo.css"),
                "Missing example resource: guil-demo.css")) {
            return new CssParser().strict(true).parse(new String(input.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
