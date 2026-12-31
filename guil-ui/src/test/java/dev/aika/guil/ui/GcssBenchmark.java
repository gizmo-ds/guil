package dev.aika.guil.ui;

import dev.aika.guil.Size;
import java.util.Arrays;

/** Standalone UI-thread microbenchmark. Run with the test runtime classpath, optional sibling count. */
public final class GcssBenchmark {
    private static final UiHost HOST = () -> text -> new Size(6 * text.length(), 10);

    public static void main(String[] args) {
        int n = args.length == 0 ? 100 : Integer.parseInt(args[0]);
        UiNode[] children = new UiNode[n];
        for (int i = 0; i < n; i++) children[i] = Ui.column().styleType("item").style(s -> s.height(2));
        UiNode root = Ui.column(children).styleType("list").style(s -> s.size(200, n * 2));
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 200, n * 2)) {
            for (String rules : new String[]{"", "item:hover{color:red}",
                "item:hover{color:red} slider::part(thumb){background:blue}"}) {
                runtime.styleSheet(rules.isEmpty() ? null : GcssStyleSheet.parse(rules));
                time("move " + rules, i -> runtime.mouseMove(1, (i & 1) * 2 + 1));
            }
            var odd = GcssStyleSheet.parse("item:nth-child(odd){color:red}");
            var even = GcssStyleSheet.parse("item:nth-child(even){color:red}");
            time("structural switch", i -> runtime.styleSheet((i & 1) == 0 ? odd : even));
            children[0].addClass("consumer");
            runtime.styleSheet(GcssStyleSheet.parse(".consumer { color: var(--ink) }"));
            time("variable", i -> root.variables(v -> v.set("--ink", (i & 1) == 0 ? "red" : "blue")));
        }
        var slider = Ui.slider(0, 1).value(.5).style(s -> s.size(100, 20))
            .styleSheet(GcssStyleSheet.parse("slider::part(thumb):hover { background: red }"));
        try (var runtime = new UiRuntime(scope -> slider, HOST, 100, 20)) {
            time("thumb boundary", i -> runtime.mouseMove((i & 1) == 0 ? 50 : 10, 10));
            time("inside thumb", i -> runtime.mouseMove(50 + (i & 1), 10));
        }
        var content = InlineContent.builder();
        for (int i = 0; i < n; i++) content.open("a").open("strong").append("word ").close().close();
        var text = Ui.inlineText(content.build()).wrap(true)
            .styleSheet(GcssStyleSheet.parse("a strong { color: var(--ink) }"));
        try (var runtime = new UiRuntime(scope -> text, HOST, 200, 100)) {
            time("inline color", i -> {
                text.variables(v -> v.set("--ink", (i & 1) == 0 ? "red" : "blue"));
                runtime.layout();
            });
        }
    }

    private static void time(String label, java.util.function.IntConsumer action) {
        for (int i = 0; i < 20; i++) action.accept(i);
        long[] samples = new long[50];
        for (int i = 0; i < samples.length; i++) {
            long start = System.nanoTime();
            action.accept(i);
            samples[i] = System.nanoTime() - start;
        }
        Arrays.sort(samples);
        System.out.printf("%s p50=%d ns p95=%d ns%n", label, samples[24], samples[47]);
    }
}
