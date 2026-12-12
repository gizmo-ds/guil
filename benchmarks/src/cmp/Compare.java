package cmp;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;

public class Compare {
    public enum Engine {
        GuilGrid, TaffyGrid, GuilFlex, TaffyFlex, YogaFlex;

        Sample build() {
            return switch (this) {
                case GuilGrid -> new BenchGuil(true);
                case TaffyGrid -> new BenchTaffy(true);
                case GuilFlex -> new BenchGuil(false);
                case TaffyFlex -> new BenchTaffy(false);
                case YogaFlex -> new BenchYoga();
            };
        }
    }

    @State(Scope.Thread)
    public static class Selected {
        @Param public Engine engine;
    }

    @State(Scope.Thread)
    public static class Fresh {
        Sample tree;

        @Setup(Level.Invocation)
        public void setup(Selected selected) {
            tree = selected.engine.build();
        }
    }

    @State(Scope.Thread)
    public static class LaidOut {
        Sample tree;

        @Setup
        public void setup(Selected selected) {
            tree = selected.engine.build();
            tree.run(false);
        }
    }

    @Benchmark
    public Object first(Fresh state) {
        state.tree.run(false);
        return state.tree.root();
    }

    @Benchmark
    public Object changed(LaidOut state) {
        state.tree.run(true);
        return state.tree.root();
    }

    @Benchmark
    public Object cached(LaidOut state) {
        state.tree.run(false);
        return state.tree.root();
    }

    @Benchmark
    public Object build(Selected selected) {
        return selected.engine.build();
    }
}
