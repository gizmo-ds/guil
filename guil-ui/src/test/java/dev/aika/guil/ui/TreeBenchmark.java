package dev.aika.guil.ui;

import com.sun.management.ThreadMXBean;
import dev.aika.guil.Size;

import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.function.IntConsumer;

/** Manual UI-thread probe on the test classpath: TreeBenchmark [leaves [warmup [samples]]]. */
public final class TreeBenchmark {
    private static final ThreadMXBean MEMORY = ManagementFactory.getPlatformMXBean(ThreadMXBean.class);
    private static final UiHost HOST = () -> text -> new Size(6 * text.length(), 10);
    private static final int HEIGHT = 240;
    private static final int ROW = 24;

    public static void main(String[] args) {
        int size = args.length > 0 ? Integer.parseInt(args[0]) : 10_000;
        int warmup = args.length > 1 ? Integer.parseInt(args[1]) : 100;
        int samples = args.length > 2 ? Integer.parseInt(args[2]) : 200;
        if (size < 64 || warmup < 1 || samples < 1) throw new IllegalArgumentException("Need >=64 leaves and positive counts");
        if (!MEMORY.isThreadAllocatedMemoryEnabled()) MEMORY.setThreadAllocatedMemoryEnabled(true);
        var leaves = new Tree.Item[size];
        Arrays.setAll(leaves, i -> new Tree.Item("Leaf " + i));
        var roots = new Tree.Item[]{new Tree.Item("Root", leaves)};
        var canvas = new Canvas();
        var index = new TreeIndex(roots);
        index.expanded(0, true);
        measure("rank+select", warmup, samples, 256, i -> canvas.sum += index.at(index.rank(i % size)));
        var tree = Ui.tree(roots).expanded(0, true).virtualScroll(true).rowHeight(ROW).showLines(true)
            .style(s -> s.size(320, HEIGHT));
        try (var ui = new UiRuntime(scope -> tree, HOST, 320, HEIGHT)) {
            var view = (ScrollView) tree.children().get(0);
            ui.focus(tree);
            view.scrollTo(0, 2 * ROW);
            ui.render(canvas);
            System.out.printf("leaves=%d mounted=%d warmup=%d samples=%d%n", size, view.children().size(), warmup, samples);
            measure("stationary", warmup, samples, 1, i -> ui.render(canvas));
            for (int step : new int[]{1, HEIGHT / ROW + 2}) {
                measure("scroll " + step + " rows + render", warmup, samples, 1, i -> {
                    view.scrollTo(0, (2 + (i & 1) * step) * ROW);
                    ui.render(canvas);
                });
            }
        }
        // Selection survives collapse. Its visible ancestor owns the keyboard focus ring.
        var branch = new Tree.Item("Selected");
        for (int i = 0; i < size; i++) branch = new Tree.Item("Branch", branch);
        var forest = Arrays.copyOf(leaves, HEIGHT / ROW);
        forest[0] = branch;
        var hidden = Ui.tree(forest).selectedIndex(size).virtualScroll(true).style(s -> s.size(320, HEIGHT));
        try (var ui = new UiRuntime(scope -> hidden, HOST, 320, HEIGHT)) {
            ui.focus(hidden);
            measure("collapsed selection + render", warmup, samples, 1, i -> ui.render(canvas));
        }
        System.out.println("paint checksum=" + canvas.sum);
    }

    private static void measure(String label, int warmup, int samples, int batch, IntConsumer action) {
        long[] time = new long[samples], bytes = new long[samples];
        for (int i = 0; i < warmup + samples; i++) {
            long before = MEMORY.getCurrentThreadAllocatedBytes();
            long start = System.nanoTime();
            for (int j = 0; j < batch; j++) action.accept(i * batch + j);
            long elapsed = System.nanoTime() - start;
            if (i >= warmup) {
                time[i - warmup] = elapsed / batch;
                bytes[i - warmup] = (MEMORY.getCurrentThreadAllocatedBytes() - before) / batch;
            }
        }
        Arrays.sort(time);
        Arrays.sort(bytes);
        int mid = (samples - 1) / 2;
        System.out.printf("%s p50=%d ns p95=%d ns median=%d B/op%n", label, time[mid],
            time[(int) Math.ceil(samples * .95) - 1], bytes[mid]);
    }

    private static final class Canvas implements PaintCanvas {
        long sum;
        @Override public void fillRect(int l, int t, int r, int b, int color) { sum += l + t + r + b + color; }
        @Override public void drawText(String text, int x, int y, int color, boolean shadow) { sum += text.length() + x + y + color; }
        @Override public void pushClip(int l, int t, int r, int b) { sum += l + t + r + b; }
        @Override public void popClip() { sum++; }
    }
}
