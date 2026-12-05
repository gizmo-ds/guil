package dev.aika.guil;

import com.google.common.collect.ImmutableList;

import java.util.List;
import java.util.Objects;

/**
 * Immutable CSS Grid track template consisting of track entries, named grid lines, and repetitions.
 */
public final class GridTemplate {

    /**
     * Repetition mode for a {@link RepeatEntry}.
     */
    public enum RepeatMode {
        /**
         * Fixed repetition count.
         */
        COUNT,
        /**
         * {@code auto-fill} repetition.
         */
        AUTO_FILL,
        /**
         * {@code auto-fit} repetition.
         */
        AUTO_FIT
    }

    /**
     * A single entry in a {@link GridTemplate}.
     */
    public sealed interface Entry permits TrackEntry, LineEntry, RepeatEntry {
    }

    /**
     * A track sizing entry.
     *
     * @param track track sizing function
     */
    public record TrackEntry(Track track) implements Entry {
        /**
         * Validates non-null track.
         */
        public TrackEntry {
            Objects.requireNonNull(track, "track must not be null");
        }
    }

    /**
     * A named grid line entry at the current template position.
     *
     * @param names immutable list of line names
     */
    public record LineEntry(List<String> names) implements Entry {
        /**
         * Validates and snapshots line names.
         */
        public LineEntry {
            Objects.requireNonNull(names, "names must not be null");
            ImmutableList.Builder<String> builder = ImmutableList.builder();
            for (String name : names) {
                if (name == null || name.isEmpty()) {
                    throw new IllegalArgumentException("Grid line name must not be null or empty");
                }
                builder.add(name);
            }
            names = builder.build();
        }
    }

    /**
     * A {@code repeat(...)}, {@code auto-fill}, or {@code auto-fit} template entry.
     *
     * @param mode     repetition mode
     * @param count    repetition count when {@code mode == RepeatMode.COUNT}, otherwise {@code 0}
     * @param template repeated sub-template
     */
    public record RepeatEntry(RepeatMode mode, int count, GridTemplate template) implements Entry {
        /**
         * Validates repetition constraints.
         */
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

    private static final GridTemplate EMPTY = new GridTemplate(ImmutableList.of());

    private final ImmutableList<Entry> entries;

    private GridTemplate(ImmutableList<Entry> entries) {
        this.entries = entries;
    }

    /**
     * Returns an empty {@code GridTemplate}.
     *
     * @return empty template
     */
    public static GridTemplate empty() {
        return EMPTY;
    }

    /**
     * Creates a {@code GridTemplate} from the given entries in declaration order.
     *
     * @param entries template entries
     * @return immutable {@code GridTemplate}
     */
    public static GridTemplate of(Entry... entries) {
        Objects.requireNonNull(entries, "entries must not be null");
        if (entries.length == 0) {
            return EMPTY;
        }
        ImmutableList.Builder<Entry> builder = ImmutableList.builderWithExpectedSize(entries.length);
        int autoRepeatCount = 0;
        for (Entry entry : entries) {
            Objects.requireNonNull(entry, "entry must not be null");
            if (entry instanceof RepeatEntry repeat && repeat.mode() != RepeatMode.COUNT) {
                autoRepeatCount++;
                if (autoRepeatCount > 1) {
                    throw new IllegalArgumentException("At most one auto-fill/auto-fit repetition is allowed");
                }
            }
            builder.add(entry);
        }
        return new GridTemplate(builder.build());
    }

    /**
     * Creates a track entry.
     *
     * @param track track sizing function
     * @return track entry
     */
    public static Entry track(Track track) {
        return new TrackEntry(track);
    }

    /**
     * Creates a named line entry at the current position.
     *
     * @param names line names
     * @return line entry
     */
    public static Entry line(String... names) {
        Objects.requireNonNull(names, "names must not be null");
        return new LineEntry(List.of(names));
    }

    /**
     * Creates a fixed-count repetition entry.
     *
     * @param count    positive repetition count
     * @param template sub-template containing tracks and optional line names
     * @return repeat entry
     */
    public static Entry repeat(int count, GridTemplate template) {
        return new RepeatEntry(RepeatMode.COUNT, count, template);
    }

    /**
     * Creates an {@code auto-fill} repetition entry.
     *
     * @param template sub-template containing tracks and optional line names
     * @return auto-fill entry
     */
    public static Entry autoFill(GridTemplate template) {
        return new RepeatEntry(RepeatMode.AUTO_FILL, 0, template);
    }

    /**
     * Creates an {@code auto-fit} repetition entry.
     *
     * @param template sub-template containing tracks and optional line names
     * @return auto-fit entry
     */
    public static Entry autoFit(GridTemplate template) {
        return new RepeatEntry(RepeatMode.AUTO_FIT, 0, template);
    }

    /**
     * Returns an unmodifiable list of entries in declaration order.
     *
     * @return template entries
     */
    public List<Entry> entries() {
        return entries;
    }

    /**
     * Returns whether this template has no entries.
     *
     * @return {@code true} if empty
     */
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
