package dev.aika.guil.examples.shared;

import dev.aika.guil.ui.GcssParser;
import dev.aika.guil.ui.GcssStyleSheet;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

/** JVM examples share one parsed copy of their application stylesheet. */
public final class DemoStyles {
    public static final GcssStyleSheet SHEET = load();

    private DemoStyles() { }

    private static GcssStyleSheet load() {
        try (var input = Objects.requireNonNull(DemoStyles.class.getResourceAsStream("/guil-demo.gcss"),
                "Missing example resource: guil-demo.gcss")) {
            return new GcssParser().strict(true).parse(new String(input.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
