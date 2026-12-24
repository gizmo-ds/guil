package dev.aika.guil.graph;

import com.sun.management.ThreadMXBean;
import dev.aika.guil.Size;
import dev.aika.guil.ui.InfiniteCanvas;
import dev.aika.guil.ui.PaintCanvas;
import dev.aika.guil.ui.UiRuntime;

import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.function.IntConsumer;

/**
 * Manual UI-thread probe on the test runtime classpath. Compare regular and virtual mounting
 * in separate JVMs with the same flags and workload, varying only the {@code virtual} option.
 * <pre>
 * GraphBenchmark [nodes [warmup [samples [move|move-outside|move-across|pan-small|pan-large|pan-step|zoom [flags...]]]]]
 * GraphBenchmark 100 50 100 move virtual stagger no-edges
 * </pre>
 * Flags: virtual, stagger (alternate x=0/100), all-visible (wrap y every eight rows),
 * no-transforms, no-edges, chain. Adjacent links default off above 1000 nodes because
 * Graph.connect snapshots the growing document for each edge.
 * Move toggles the first x between 0 and 1, or moves the last node outside/across the viewport.
 * Pan alternates a captured drag by one row or half the document, or sweeps 100px at a time;
 * zoom alternates one wheel notch. Each camera step includes a render.
 */
public final class GraphBenchmark {
    private static final ThreadMXBean MEMORY = ManagementFactory.getPlatformMXBean(ThreadMXBean.class);

    public static void main(String[] args) {
        int nodes = args.length > 0 ? Integer.parseInt(args[0]) : 100;
        int warmup = args.length > 1 ? Integer.parseInt(args[1]) : 500;
        int samples = args.length > 2 ? Integer.parseInt(args[2]) : 500;
        String workload = args.length > 3 ? args[3] : "move";
        if (nodes < 1 || warmup < 1 || samples < 1) throw new IllegalArgumentException("Counts must be positive");
        boolean virtual = false, stagger = false, visible = false, transforms = true, chain = nodes <= 1000;
        for (int i = 4; i < args.length; i++) {
            switch (args[i]) {
                case "virtual" -> virtual = true;
                case "stagger" -> stagger = true;
                case "all-visible" -> visible = true;
                case "no-transforms" -> transforms = false;
                case "no-edges" -> chain = false;
                case "chain" -> chain = true;
                default -> throw new IllegalArgumentException("Unknown flag: " + args[i]);
            }
        }
        if (MEMORY == null || !MEMORY.isThreadAllocatedMemorySupported()) {
            throw new UnsupportedOperationException("Thread allocation counters required");
        }
        if (!MEMORY.isThreadAllocatedMemoryEnabled()) MEMORY.setThreadAllocatedMemoryEnabled(true);

        var port = new NodeType.PortType("number", 0xff00aaff);
        var type = NodeType.builder("node").input("in", port).output("out", port).build();
        var graph = new Graph();
        long first = graph.add(type, 0, 0), previous = first;
        for (int i = 1; i < nodes; i++) {
            long id = graph.add(type, stagger ? 100 * (i & 1) : 0, 15 * (visible ? i % 8 : i));
            if (chain) graph.connect(graph.node(previous).port("out"), graph.node(id).port("in"));
            previous = id;
        }
        var editor = virtual ? GraphEditor.builder(graph).virtualize(240, 120).build() : GraphEditor.create(graph);
        var canvas = new Canvas(transforms);
        try (var ui = new UiRuntime(editor, () -> text -> new Size(6 * text.length(), 10), 400, 240)) {
            ui.render(canvas);
            var world = ((InfiniteCanvas) ui.root().children().get(0)).world();
            System.out.printf("%s nodes=%d edges=%d stagger=%b all-visible=%b transforms=%b mounted=%d warmup=%d samples=%d%n",
                virtual ? "virtual" : "regular", nodes, chain ? nodes - 1 : 0, stagger, visible, transforms,
                world.children().size(), warmup, samples);
            IntConsumer step = switch (workload) {
                case "move", "move-outside", "move-across" -> {
                    long id = workload.equals("move") ? first : previous;
                    double y = id == first ? 0 : Math.max(600, graph.node(id).y());
                    double alternate = workload.equals("move-across") ? 0 : y;
                    IntConsumer move = i -> graph.move(id, 1 - (i & 1), (i & 1) == 0 ? alternate : y);
                    // Amortize the timer and allow the sub-microsecond replacement path to compile.
                    measure(workload, warmup, samples, 256, move);
                    graph.move(id, 0, y);
                    ui.render(canvas);
                    yield move;
                }
                case "pan-small", "pan-large", "pan-step" -> {
                    int steps = workload.equals("pan-step") ? Math.max(1, (nodes * 15 - 240) / 100) : 1;
                    double distance = switch (workload) {
                        case "pan-small" -> 15;
                        case "pan-large" -> 15 * Math.ceil(nodes / 2.0);
                        default -> 100;
                    };
                    if (!ui.mouseDown(399, 120, 0)) throw new IllegalStateException("Canvas did not capture drag");
                    yield i -> {
                        int phase = i % (steps * 2);
                        double y = 120 - distance * (steps - Math.abs(phase + 1 - steps));
                        if (!ui.mouseDrag(399, y, 0, 0, phase < steps ? -distance : distance)) {
                            throw new IllegalStateException("Drag not handled");
                        }
                    };
                }
                case "zoom" -> i -> {
                    if (!ui.mouseScroll(399, 120, 0, (i & 1) == 0 ? 1 : -1)) {
                        throw new IllegalStateException("Wheel not handled");
                    }
                };
                default -> throw new IllegalArgumentException("Unknown workload: " + workload);
            };
            measure(workload + "+render", warmup, samples, 1, i -> {
                step.accept(i);
                ui.render(canvas);
            });
            System.out.printf("mounted-end=%d paint=%d%n", world.children().size(), canvas.checksum);
        }
    }

    // Allocation reads outside the timer. Independent nearest-rank percentiles of per-operation costs.
    private static void measure(String label, int warmup, int samples, int batch, IntConsumer operation) {
        long[] nanos = new long[samples], bytes = new long[samples];
        for (int i = 0; i < warmup + samples; i++) {
            long before = MEMORY.getCurrentThreadAllocatedBytes();
            long start = System.nanoTime();
            for (int j = 0; j < batch; j++) operation.accept(i * batch + j);
            long elapsed = System.nanoTime() - start;
            long allocated = MEMORY.getCurrentThreadAllocatedBytes() - before;
            if (i >= warmup) {
                nanos[i - warmup] = elapsed / batch;
                bytes[i - warmup] = allocated / batch;
            }
        }
        Arrays.sort(nanos);
        Arrays.sort(bytes);
        int p50 = (samples - 1) / 2, p95 = (int) Math.ceil(samples * 0.95) - 1;
        int p99 = (int) Math.ceil(samples * 0.99) - 1;
        System.out.printf("%s ns/op p50=%d p95=%d p99=%d B/op p50=%d p95=%d p99=%d%n",
            label, nanos[p50], nanos[p95], nanos[p99], bytes[p50], bytes[p95], bytes[p99]);
    }

    private static final class Canvas implements PaintCanvas {
        final boolean transforms;
        long checksum;

        Canvas(boolean transforms) { this.transforms = transforms; }
        @Override public boolean supportsTransforms() { return transforms; }
        @Override public void pushTransform(double x, double y, double scale, double opacity) {
            checksum += Double.doubleToLongBits(x + y + scale + opacity);
        }
        @Override public void popTransform() { checksum++; }
        @Override public void pushClip(int l, int t, int r, int b) { checksum += l + t + r + b; }
        @Override public void popClip() { checksum++; }
        @Override public void fillRect(int l, int t, int r, int b, int color) { checksum += l + t + r + b + color; }
        @Override public void drawText(String text, int x, int y, int color, boolean shadow) {
            checksum += text.length() + x + y + color;
        }
        @Override public void strokePolyline(double[] xy, int count, double width, int color) {
            if (count >= 2) checksum += count + color + Double.doubleToLongBits(xy[0] + xy[2 * count - 1] + width);
        }
    }
}
