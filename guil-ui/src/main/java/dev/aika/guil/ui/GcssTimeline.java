package dev.aika.guil.ui;

import dev.aika.guil.Length;
import dev.aika.guil.ui.GcssEffects.Transform;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;

/** Per-node GCSS layer, evaluated on the same monotonic clock as Java visuals and presence. */
final class GcssTimeline {
    private enum Channel {
        TRANSFORM("transform", Transform.NONE), TRANSLATE("translate", Transform.NONE),
        SCALE("scale", 1.0), OPACITY("opacity", 1.0), BACKGROUND("background-color", 0);

        final String name;
        final Object initial;

        Channel(String name, Object initial) {
            this.name = name;
            this.initial = initial;
        }

        boolean allowed(MotionPreference motion) {
            return motion == MotionPreference.FULL
                || motion == MotionPreference.REDUCED && (this == OPACITY || this == BACKGROUND);
        }

        Object read(UiStyle style) {
            Object value = this == BACKGROUND ? style.backgroundColor() : style.property(name, Object.class);
            return value == null ? initial : value;
        }

        Object mix(Object a, Object b, double t, UiRect bounds) {
            if (t == 0 || a.equals(b)) return a;
            if (t == 1) return b;
            return switch (this) {
                case TRANSFORM, TRANSLATE -> {
                    Transform from = (Transform) a, to = (Transform) b;
                    yield new Transform(mixLength(from.x(), to.x(), t, bounds.width()),
                        mixLength(from.y(), to.y(), t, bounds.height()),
                        Math.max(0, lerp(from.scale(), to.scale(), t)));
                }
                case OPACITY -> Math.max(0, Math.min(1, lerp((double) a, (double) b, t)));
                case SCALE -> Math.max(0, lerp((double) a, (double) b, t));
                case BACKGROUND -> mixColor((int) a, (int) b, t);
            };
        }
    }

    private static final Channel[] CHANNELS = Channel.values();
    private final UiNode node;
    private final Object[] values = new Object[CHANNELS.length];
    private EnumMap<Channel, Tween> transitions;
    private List<Animation> animations = List.of();
    private UiStyle style;
    private UiRect sampledBounds;
    private long sampledTime;
    private double sampledOriginX, sampledOriginY;
    private boolean running;
    Visual visual = Visual.EMPTY;

    GcssTimeline(UiNode node) { this.node = node; }

    UiStyle style() { return style == null ? UiStyle.DEFAULT : style; }

    void update(UiStyle before, UiStyle after, long now) {
        // Neither initial mount nor transfer to a different key has a before-change style.
        if ((style != null || !node.bounds.isEmpty()) && !node.runtime.isRebinding(node)) {
            updateTransitions(before, after, now);
        }
        style = after;
        sampledBounds = null;
        List<?> names = after.property("animation-name", List.class);
        MotionPreference motion = node.motionPreference();
        if (names == null || motion == MotionPreference.OFF) {
            animations = List.of();
            return;
        }
        List<Animation> next = new ArrayList<>();
        Float font = after.property("font-size", Float.class);
        float em = font == null ? 16 : font;
        UiRect viewport = node.runtime.viewport();
        var units = new GcssUnits.Context(em, node.gcss.rootSize, em / 2, viewport.width(), viewport.height(), node.gcss.rtl);
        try (var ignored = GcssUnits.enter(units)) {
            // Match from the end so adding an earlier occurrence of a name leaves the old clock intact.
            for (int i = names.size() - 1; i >= 0; i--) {
                String name = (String) names.get(i);
                if (name.equals("none")) continue;
                GcssEffects.Frames frames = node.keyframes(name);
                if (frames == null) continue;
                Animation old = null;
                for (int j = animations.size() - 1; j >= 0; j--) {
                    if (animations.get(j).name.equals(name)) {
                        old = animations.remove(j);
                        break;
                    }
                }
                Animation animation = new Animation(name, frames, i, now, old, motion);
                if (!animation.tracks.isEmpty()) next.add(animation);
            }
        }
        java.util.Collections.reverse(next);
        animations = next;
    }

    private void updateTransitions(UiStyle before, UiStyle after, long now) {
        MotionPreference motion = node.motionPreference();
        List<?> properties = after.property("transition-property", List.class);
        for (Channel channel : CHANNELS) {
            int index = 0;
            if (!channel.allowed(motion)) index = -1;
            else if (properties != null) {
                index = properties.size() - 1;
                for (; index >= 0; index--) {
                    Object name = properties.get(index);
                    if (name.equals("all") || name.equals(channel.name)
                            || channel == Channel.BACKGROUND && name.equals("background")) break;
                }
            }
            if (index < 0) {
                if (transitions != null) transitions.remove(channel);
                continue;
            }
            Object from = channel.read(before), to = channel.read(after);
            if (from.equals(to)) continue;
            Tween current = transitions == null ? null : transitions.remove(channel);
            long duration = item(after, "transition-duration", index, Long.class, 0L);
            long delay = item(after, "transition-delay", index, Long.class, 0L);
            if (delay <= -duration) continue;
            if (current != null) from = current.sample(channel, now, sampledBounds == null ? node.bounds : sampledBounds);
            if (from.equals(to)) continue;
            GcssTiming curve = item(after, "transition-timing-function", index, GcssTiming.class, GcssTiming.EASE);
            if (transitions == null) transitions = new EnumMap<>(Channel.class);
            transitions.put(channel, new Tween(from, to, now, delay, duration, curve));
        }
    }

    private record Tween(Object from, Object to, long start, long delay, long duration, GcssTiming curve) {
        double elapsed(long now) { return (double) (now - start) - delay; }

        Object sample(Channel channel, long now, UiRect bounds) {
            double elapsed = elapsed(now);
            if (elapsed < 0) return from;
            if (elapsed >= duration) return to;
            return channel.mix(from, to, curve.apply(elapsed / duration), bounds);
        }
    }

    void sample(long now) {
        sample(now, node.bounds, node.visuals.originX, node.visuals.originY);
    }

    Visual samplePart(long now, UiRect bounds) {
        sample(now, bounds, VisualGeometry.PART_PIVOT, VisualGeometry.PART_PIVOT);
        return visual;
    }

    private void sample(long now, UiRect bounds, double originX, double originY) {
        if (bounds.equals(sampledBounds) && sampledOriginX == originX && sampledOriginY == originY
                && (!running || sampledTime == now)) return;
        sampledBounds = bounds;
        sampledOriginX = originX;
        sampledOriginY = originY;
        sampledTime = now;
        running = false;
        for (Channel channel : CHANNELS) {
            // Outside the animation interval the Java theme/state supplies the background.
            values[channel.ordinal()] = channel == Channel.BACKGROUND ? null : channel.read(style);
        }
        for (int i = 0; i < animations.size(); i++) animations.get(i).sample(now, bounds);
        if (transitions != null) {
            for (Channel channel : CHANNELS) {
                Tween tween = transitions.get(channel);
                if (tween == null) continue;
                if (tween.elapsed(now) >= tween.duration) transitions.remove(channel);
                else {
                    values[channel.ordinal()] = tween.sample(channel, now, bounds);
                    running = true;
                }
            }
            if (transitions.isEmpty()) transitions = null;
        }
        Transform tr = (Transform) values[Channel.TRANSFORM.ordinal()];
        Transform move = (Transform) values[Channel.TRANSLATE.ordinal()];
        double factor = (double) values[Channel.SCALE.ordinal()];
        double scale = factor * tr.scale();
        double x = move.x().resolve(bounds.width()) + factor * tr.x().resolve(bounds.width());
        double y = move.y().resolve(bounds.height()) + factor * tr.y().resolve(bounds.height());
        Transform origin = style.property("transform-origin", Transform.class);
        if (origin != null && scale != 1) {
            x += (origin.x().resolve(bounds.width()) - originX * bounds.width()) * (1 - scale);
            y += (origin.y().resolve(bounds.height()) - originY * bounds.height()) * (1 - scale);
        }
        double alpha = (double) values[Channel.OPACITY.ordinal()];
        // A singular matrix cannot be inverted for hit testing; collapse and hide the subtree.
        visual = new Visual(x, y, Math.max(1e-9, scale), scale == 0 ? 0 : alpha, (Integer) values[Channel.BACKGROUND.ordinal()]);
    }

    private static <T> T item(UiStyle style, String name, int i, Class<T> type, T fallback) {
        List<?> list = style.property(name, List.class);
        return list == null ? fallback : type.cast(list.get(i % list.size()));
    }

    private record Key(double offset, Object value, GcssTiming curve) { }

    private final class Animation {
        private final String name;
        private final long start, duration, delay;
        private final boolean reverse, alternate, backwards, forwards, paused;
        private final long pausedAt;
        private final double iterations;
        private final GcssTiming timing;
        private final EnumMap<Channel, List<Key>> tracks = new EnumMap<>(Channel.class);

        Animation(String name, GcssEffects.Frames frames, int index, long now, Animation previous, MotionPreference motion) {
            this.name = name;
            duration = item(style, "animation-duration", index, Long.class, 0L);
            delay = item(style, "animation-delay", index, Long.class, 0L);
            timing = item(style, "animation-timing-function", index, GcssTiming.class, GcssTiming.EASE);
            iterations = item(style, "animation-iteration-count", index, Double.class, 1.0);
            String direction = item(style, "animation-direction", index, String.class, "normal");
            reverse = direction.endsWith("reverse");
            alternate = direction.startsWith("alternate");
            String fill = item(style, "animation-fill-mode", index, String.class, "none");
            backwards = fill.equals("both") || fill.equals("backwards");
            forwards = fill.equals("both") || fill.equals("forwards");
            paused = item(style, "animation-play-state", index, String.class, "running").equals("paused");
            pausedAt = now;
            start = previous == null ? now : previous.start + (previous.paused ? now - previous.pausedAt : 0);
            if (motion == MotionPreference.REDUCED && iterations > 1) return;
            for (GcssEffects.Stop stop : frames.stops()) compile(stop, motion);
        }

        private void compile(GcssEffects.Stop stop, MotionPreference motion) {
            GcssTiming curve = timing;
            var declared = new EnumMap<Channel, Object>(Channel.class);
            for (GcssDeclaration declaration : stop.declarations()) {
                if (declaration.important()) continue;
                UiStyle patch = declaration.value(node.gcss.variables);
                if (patch == null) continue;
                if (patch.declares("animation-timing-function")) {
                    curve = item(patch, "animation-timing-function", 0, GcssTiming.class, timing);
                }
                for (Channel channel : CHANNELS) {
                    if (channel.allowed(motion) && patch.declares(channel.name)) declared.put(channel, channel.read(patch));
                }
            }
            for (var entry : declared.entrySet()) {
                tracks.computeIfAbsent(entry.getKey(), key -> new ArrayList<>())
                    .add(new Key(stop.offset(), entry.getValue(), curve));
            }
        }

        void sample(long now, UiRect bounds) {
            double elapsed = (double) ((paused ? pausedAt : now) - start) - delay;
            double iteration = 0, progress = 0;
            if (elapsed < 0) {
                running |= !paused;
                if (!backwards) return;
            } else if (duration == 0 || elapsed >= duration * iterations) {
                if (!forwards) return;
                double count = Double.isInfinite(iterations) ? 1 : iterations;
                iteration = Math.max(0, Math.ceil(count) - 1);
                progress = count - iteration;
            } else {
                running |= !paused;
                iteration = Math.floor(elapsed / duration);
                progress = (elapsed - iteration * duration) / duration;
            }
            if (reverse ^ (alternate && iteration % 2 == 1)) progress = 1 - progress;
            for (Channel channel : CHANNELS) {
                List<Key> keys = tracks.get(channel);
                if (keys == null) continue;
                Object underlying = values[channel.ordinal()];
                if (underlying == null) underlying = channel.read(style);
                values[channel.ordinal()] = segment(channel, keys, underlying, progress, bounds);
            }
        }

        private Object segment(Channel channel, List<Key> keys, Object underlying, double t, UiRect bounds) {
            // Missing endpoints are the underlying value; a missing interior declaration is not a stop.
            Object from = underlying;
            double start = 0;
            GcssTiming curve = timing;
            for (int i = 0; i < keys.size(); i++) {
                Key key = keys.get(i);
                if (t < key.offset) {
                    return channel.mix(from, key.value, curve.apply((t - start) / (key.offset - start)), bounds);
                }
                from = key.value;
                start = key.offset;
                curve = key.curve;
            }
            if (start == 1) return from;
            return channel.mix(from, underlying, curve.apply((t - start) / (1 - start)), bounds);
        }
    }

    private static double lerp(double from, double to, double t) {
        return from + (to - from) * t;
    }

    private static Length mixLength(Length from, Length to, double t, int basis) {
        if (from.equals(to)) return from;
        return Length.px((float) lerp(from.resolve(basis), to.resolve(basis), t));
    }

    private static int mixColor(int from, int to, double t) {
        double a = (from >>> 24) * (1 - t), b = (to >>> 24) * t;
        double alpha = a + b;
        if (alpha <= 0) return 0;
        int color = component(alpha) << 24;
        for (int shift = 0; shift <= 16; shift += 8) {
            double premultiplied = (from >> shift & 255) * a + (to >> shift & 255) * b;
            color |= component(premultiplied / alpha) << shift;
        }
        return color;
    }

    private static int component(double value) {
        return (int) Math.max(0, Math.min(255, Math.round(value)));
    }
}
