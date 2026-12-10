package dev.aika.guil.internal.grid;

import dev.aika.guil.GridTemplate;
import dev.aika.guil.Length;
import dev.aika.guil.Track;
import dev.aika.guil.internal.FloatMath;
import dev.aika.guil.internal.MutableStyle;

import java.util.ArrayList;
import java.util.List;

/**
 * Explicit grid sizing and track initialization matching Taffy v0.12.2 {@code explicit_grid.rs}.
 */
public final class ExplicitGrid {

    private ExplicitGrid() {
    }

    public enum AutoRepeatStrategy {
        MAX_REPETITIONS_THAT_DO_NOT_OVERFLOW,
        MIN_REPETITIONS_THAT_DO_OVERFLOW
    }

    @FunctionalInterface
    public interface TrackOccupiedPredicate {
        boolean isOccupied(int trackIndex);
    }

    public static int[] computeExplicitGridSizeInAxis(
        MutableStyle style,
        float autoFitContainerSize,
        AutoRepeatStrategy strategy,
        boolean isRowAxis
    ) {
        GridTemplate template = isRowAxis ? style.rowTemplate : style.columnTemplate;
        if (template == null || template.isEmpty()) {
            return new int[] { 0, 0 };
        }

        List<GridTemplate.Entry> entries = template.entries();
        // Track count of the non-auto-repeating portion, clamped to the maximum track limit to
        // prevent arithmetic overflow (https://www.w3.org/TR/css-grid-1/#overlarge-grids)
        long nonAutoRepeatingCount = 0;
        int autoRepetitionCount = 0;
        boolean allHaveFixedComponent = true;
        GridTemplate.RepeatEntry autoRepeatEntry = null;

        for (GridTemplate.Entry entry : entries) {
            if (entry instanceof GridTemplate.TrackEntry te) {
                nonAutoRepeatingCount = Math.min(nonAutoRepeatingCount + 1, GridCoordinates.MAX_GRID_TRACKS);
                if (!hasFixedComponent(te.track())) {
                    allHaveFixedComponent = false;
                }
            } else if (entry instanceof GridTemplate.RepeatEntry re) {
                int trackCount = countTracks(re.template());
                if (trackCount == 0) {
                    return new int[] { 0, 0 };
                }
                if (re.mode() == GridTemplate.RepeatMode.COUNT) {
                    nonAutoRepeatingCount = Math.min(
                        nonAutoRepeatingCount + ((long) re.count() * trackCount),
                        GridCoordinates.MAX_GRID_TRACKS
                    );
                } else {
                    autoRepetitionCount++;
                    autoRepeatEntry = re;
                }
                List<GridTemplate.Entry> sub = re.template().entries();
                for (GridTemplate.Entry subEntry : sub) {
                    if (subEntry instanceof GridTemplate.TrackEntry ste && !hasFixedComponent(ste.track())) {
                        allHaveFixedComponent = false;
                    }
                }
            }
        }

        if (autoRepetitionCount > 1 || (autoRepetitionCount == 1 && !allHaveFixedComponent)) {
            return new int[] { 0, 0 };
        }

        if (autoRepetitionCount == 0) {
            return new int[] { 0, (int) nonAutoRepeatingCount };
        }

        int repetitionTrackCount = countTracks(autoRepeatEntry.template());
        int numRepetitions;
        if (Float.isNaN(autoFitContainerSize)) {
            numRepetitions = 1;
        } else {
            float nonRepeatingUsed = 0.0f;
            for (GridTemplate.Entry entry : entries) {
                if (entry instanceof GridTemplate.TrackEntry te) {
                    nonRepeatingUsed += GridTrack.trackDefiniteValue(te.track(), autoFitContainerSize);
                } else if (entry instanceof GridTemplate.RepeatEntry re && re.mode() == GridTemplate.RepeatMode.COUNT) {
                    float sum = 0.0f;
                    List<GridTemplate.Entry> sub = re.template().entries();
                    for (GridTemplate.Entry subEntry : sub) {
                        if (subEntry instanceof GridTemplate.TrackEntry ste) {
                            sum += GridTrack.trackDefiniteValue(ste.track(), autoFitContainerSize);
                        }
                    }
                    nonRepeatingUsed += sum * re.count();
                }
            }

            Length gapLen = isRowAxis ? style.gapY : style.gapX;
            float gapSize = FloatMath.resolveOrZero(gapLen, autoFitContainerSize);

            float perRepetitionTrackUsed = 0.0f;
            List<GridTemplate.Entry> repSub = autoRepeatEntry.template().entries();
            for (GridTemplate.Entry repEntry : repSub) {
                if (repEntry instanceof GridTemplate.TrackEntry ste) {
                    perRepetitionTrackUsed += GridTrack.trackDefiniteValue(ste.track(), autoFitContainerSize);
                }
            }

            int firstGapCount = Math.max((int) nonAutoRepeatingCount + repetitionTrackCount - 1, 0);
            float firstRepUsed = nonRepeatingUsed + perRepetitionTrackUsed + (firstGapCount * gapSize);
            if (firstRepUsed > autoFitContainerSize) {
                numRepetitions = 1;
            } else {
                float perRepUsed = perRepetitionTrackUsed + (repetitionTrackCount * gapSize);
                float fitCount = (autoFitContainerSize - firstRepUsed) / perRepUsed;
                double extraRepetitions = strategy == AutoRepeatStrategy.MAX_REPETITIONS_THAT_DO_NOT_OVERFLOW
                    ? Math.floor(fitCount) : Math.ceil(fitCount);
                numRepetitions = 1 + (int) Math.min(extraRepetitions, GridCoordinates.MAX_GRID_TRACKS - 1);
            }
        }

        // Clamp the number of repetitions so that the total track count stays within the maximum
        // grid track limit. The explicit track count is also capped at the same limit.
        long autoRepeatInsertionPoint = autoRepeatInsertionPoint(entries);
        long remainingTracks = GridCoordinates.MAX_GRID_TRACKS - autoRepeatInsertionPoint;
        if (remainingTracks <= 0) {
            numRepetitions = 0;
        } else {
            long maxRepetitions = (remainingTracks + repetitionTrackCount - 1) / repetitionTrackCount;
            numRepetitions = (int) Math.max(1, Math.min(numRepetitions, maxRepetitions));
        }

        long trackCount = nonAutoRepeatingCount + ((long) repetitionTrackCount * numRepetitions);
        return new int[] { numRepetitions, (int) Math.min(trackCount, GridCoordinates.MAX_GRID_TRACKS) };
    }

    /** Saturating count of tracks preceding the auto repetition definition. */
    private static long autoRepeatInsertionPoint(List<GridTemplate.Entry> entries) {
        long count = 0;
        for (GridTemplate.Entry entry : entries) {
            if (entry instanceof GridTemplate.RepeatEntry re) {
                if (re.mode() != GridTemplate.RepeatMode.COUNT) {
                    break;
                }
                count += (long) re.count() * countTracks(re.template());
            } else if (entry instanceof GridTemplate.TrackEntry) {
                count++;
            }
            if (count >= GridCoordinates.MAX_GRID_TRACKS) {
                return GridCoordinates.MAX_GRID_TRACKS;
            }
        }
        return count;
    }

    private static int countTracks(GridTemplate template) {
        int count = 0;
        List<GridTemplate.Entry> entries = template.entries();
        for (GridTemplate.Entry entry : entries) {
            if (entry instanceof GridTemplate.TrackEntry) {
                count++;
            }
        }
        return count;
    }

    private static boolean hasFixedComponent(Track t) {
        return t.minKind() == Track.MinKind.PX || t.minKind() == Track.MinKind.PERCENT
            || t.maxKind() == Track.MaxKind.PX || t.maxKind() == Track.MaxKind.PERCENT;
    }

    public static void initializeGridTracks(
        ArrayList<GridTrack> tracks,
        GridTrackCounts counts,
        int autoRepetitionCount,
        MutableStyle style,
        boolean isRowAxis,
        TrackOccupiedPredicate trackHasItems
    ) {
        GridTemplate template = isRowAxis ? style.rowTemplate : style.columnTemplate;
        List<Track> autoTracks = isRowAxis ? style.autoRows : style.autoColumns;
        Length gap = isRowAxis ? style.gapY : style.gapX;

        tracks.clear();
        tracks.ensureCapacity((counts.len() * 2) + 1);
        tracks.add(GridTrack.gutter(gap));

        int autoTrackCount = autoTracks.size();

        if (counts.negativeImplicit > 0) {
            if (autoTrackCount == 0) {
                for (int i = 0; i < counts.negativeImplicit; i++) {
                    tracks.add(GridTrack.of(Track.auto()));
                    tracks.add(GridTrack.gutter(gap));
                }
            } else {
                int offset = autoTrackCount - (counts.negativeImplicit % autoTrackCount);
                for (int i = 0; i < counts.negativeImplicit; i++) {
                    Track t = autoTracks.get((offset + i) % autoTrackCount);
                    tracks.add(GridTrack.of(t));
                    tracks.add(GridTrack.gutter(gap));
                }
            }
        }

        int currentTrackIndex = counts.negativeImplicit;
        // Never materialise more explicit tracks than the limited grid allows
        int explicitTrackLimit = counts.negativeImplicit + counts.explicit;

        if (counts.explicit > 0 && template != null && !template.isEmpty()) {
            List<GridTemplate.Entry> entries = template.entries();
            for (GridTemplate.Entry entry : entries) {
                if (entry instanceof GridTemplate.TrackEntry te) {
                    if (currentTrackIndex < explicitTrackLimit) {
                        tracks.add(GridTrack.of(te.track()));
                        tracks.add(GridTrack.gutter(gap));
                        currentTrackIndex++;
                    }
                } else if (entry instanceof GridTemplate.RepeatEntry re) {
                    ArrayList<Track> subTracks = new ArrayList<>();
                    List<GridTemplate.Entry> sub = re.template().entries();
                    for (GridTemplate.Entry subEntry : sub) {
                        if (subEntry instanceof GridTemplate.TrackEntry ste) {
                            subTracks.add(ste.track());
                        }
                    }
                    int subLen = subTracks.size();
                    if (subLen == 0) continue;

                    int remaining = Math.max(explicitTrackLimit - currentTrackIndex, 0);
                    if (re.mode() == GridTemplate.RepeatMode.COUNT) {
                        int total = (int) Math.min((long) subLen * re.count(), remaining);
                        for (int k = 0; k < total; k++) {
                            tracks.add(GridTrack.of(subTracks.get(k % subLen)));
                            tracks.add(GridTrack.gutter(gap));
                            currentTrackIndex++;
                        }
                    } else {
                        int autoRepeatedCount = (int) Math.min((long) subLen * autoRepetitionCount, remaining);
                        boolean isAutoFit = re.mode() == GridTemplate.RepeatMode.AUTO_FIT;
                        for (int k = 0; k < autoRepeatedCount; k++) {
                            GridTrack track = GridTrack.of(subTracks.get(k % subLen));
                            GridTrack gutter = GridTrack.gutter(gap);
                            if (isAutoFit && !trackHasItems.isOccupied(currentTrackIndex)) {
                                track.collapse();
                                gutter.collapse();
                            }
                            tracks.add(track);
                            tracks.add(gutter);
                            currentTrackIndex++;
                        }
                        boolean isLast = currentTrackIndex == counts.len();
                        if (isAutoFit && isLast) {
                            for (int back = tracks.size() - 1; back >= 0; back--) {
                                GridTrack prev = tracks.get(back);
                                if (!prev.isGutter && !prev.isCollapsed) {
                                    break;
                                }
                                prev.collapse();
                            }
                        }
                    }
                }
            }
        }

        int gridAreaTracks = (counts.negativeImplicit + counts.explicit) - currentTrackIndex;
        int posCount = counts.positiveImplicit + gridAreaTracks;
        if (autoTrackCount == 0) {
            for (int i = 0; i < posCount; i++) {
                tracks.add(GridTrack.of(Track.auto()));
                tracks.add(GridTrack.gutter(gap));
            }
        } else {
            for (int i = 0; i < posCount; i++) {
                tracks.add(GridTrack.of(autoTracks.get(i % autoTrackCount)));
                tracks.add(GridTrack.gutter(gap));
            }
        }

        tracks.get(0).collapse();
        tracks.get(tracks.size() - 1).collapse();
    }
}
