package dev.aika.guil;

import java.util.List;
import java.util.Objects;

/**
 * Immutable CSS Grid track template supporting tracks, named lines, and repetitions
 * (at most one {@code auto-fill}/{@code auto-fit}; nested repetitions are disallowed).
 */
public final class GridTemplate {

    public enum RepeatMode {
        COUNT,
        AUTO_FILL,
        AUTO_FIT
    }

    public sealed interface Entry permits TrackEntry, LineEntry, RepeatEntry {
    }

    public record TrackEntry(Track track) implements Entry {
        public TrackEntry {
            Objects.requireNonNull(track, "track must not be null");
        }
    }

    public record LineEntry(List<String> names) implements Entry {
        public LineEntry {
            Objects.requireNonNull(names, "names must not be null");
            for (String name : names) {
                if (name == null || name.isEmpty()) {
                    throw new IllegalArgumentException("Grid line name must not be null or empty");
                }
            }
            names = List.copyOf(names);
        }
    }

    public record RepeatEntry(RepeatMode mode, int count, GridTemplate template) implements Entry {
        public RepeatEntry {
            Objects.requireNonNull(mode, "mode must not be null");
            Objects.requireNonNull(template, "template must not be null");
            if (mode == RepeatMode.COUNT && count < 1) {
                throw new IllegalArgumentException("Repeat count must be positive: " + count);
            }
            if (mode != RepeatMode.COUNT && count != 0) {
                throw new IllegalArgumentException("Auto repetition count must be 0");
            }
            boolean hasTrack = false;
            for (Entry entry : template.entries()) {
                if (entry instanceof RepeatEntry) {
                    throw new IllegalArgumentException("Nested repeat() is not allowed in GridTemplate");
                }
                if (entry instanceof TrackEntry) {
                    hasTrack = true;
                }
            }
            if (!hasTrack) {
                throw new IllegalArgumentException("Repeated GridTemplate must contain at least one track");
            }
        }
    }

    private static final GridTemplate EMPTY = new GridTemplate(List.of());

    private final List<Entry> entries;

    private GridTemplate(List<Entry> entries) {
        this.entries = entries;
    }

    public static GridTemplate empty() {
        return EMPTY;
    }

    public static GridTemplate of(Entry... entries) {
        Objects.requireNonNull(entries, "entries must not be null");
        if (entries.length == 0) {
            return EMPTY;
        }
        int autoRepeatCount = 0;
        for (Entry entry : entries) {
            Objects.requireNonNull(entry, "entry must not be null");
            if (entry instanceof RepeatEntry repeat && repeat.mode() != RepeatMode.COUNT) {
                autoRepeatCount++;
                if (autoRepeatCount > 1) {
                    throw new IllegalArgumentException("At most one auto-fill/auto-fit repetition is allowed");
                }
            }
        }
        return new GridTemplate(List.of(entries));
    }

    public static Entry track(Track track) {
        return new TrackEntry(track);
    }

    public static Entry line(String... names) {
        Objects.requireNonNull(names, "names must not be null");
        return new LineEntry(List.of(names));
    }

    public static Entry repeat(int count, GridTemplate template) {
        return new RepeatEntry(RepeatMode.COUNT, count, template);
    }

    public static Entry autoFill(GridTemplate template) {
        return new RepeatEntry(RepeatMode.AUTO_FILL, 0, template);
    }

    public static Entry autoFit(GridTemplate template) {
        return new RepeatEntry(RepeatMode.AUTO_FIT, 0, template);
    }

    public List<Entry> entries() {
        return entries;
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof GridTemplate other)) return false;
        return entries.equals(other.entries);
    }

    @Override
    public int hashCode() {
        return entries.hashCode();
    }

    @Override
    public String toString() {
        return entries.toString();
    }
}
