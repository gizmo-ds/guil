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
        int nonAutoRepeatingCount = 0;
        int autoRepetitionCount = 0;
        boolean allHaveFixedComponent = true;
        GridTemplate.RepeatEntry autoRepeatEntry = null;

        for (int i = 0; i < entries.size(); i++) {
            GridTemplate.Entry entry = entries.get(i);
            if (entry instanceof GridTemplate.TrackEntry te) {
                nonAutoRepeatingCount += 1;
                if (!hasFixedComponent(te.track())) {
                    allHaveFixedComponent = false;
                }
            } else if (entry instanceof GridTemplate.RepeatEntry re) {
                int trackCount = countTracks(re.template());
                if (trackCount == 0) {
                    return new int[] { 0, 0 };
                }
                if (re.mode() == GridTemplate.RepeatMode.COUNT) {
                    nonAutoRepeatingCount += re.count() * trackCount;
                } else {
                    autoRepetitionCount++;
                    autoRepeatEntry = re;
                }
                List<GridTemplate.Entry> sub = re.template().entries();
                for (int j = 0; j < sub.size(); j++) {
                    if (sub.get(j) instanceof GridTemplate.TrackEntry ste && !hasFixedComponent(ste.track())) {
                        allHaveFixedComponent = false;
                    }
                }
            }
        }

        if (autoRepetitionCount > 1 || (autoRepetitionCount == 1 && !allHaveFixedComponent)) {
            return new int[] { 0, 0 };
        }

        if (autoRepetitionCount == 0) {
            return new int[] { 0, nonAutoRepeatingCount };
        }

        int repetitionTrackCount = countTracks(autoRepeatEntry.template());
        int numRepetitions;
        if (Float.isNaN(autoFitContainerSize)) {
            numRepetitions = 1;
        } else {
            float innerSize = autoFitContainerSize;
            float nonRepeatingUsed = 0.0f;
            for (int i = 0; i < entries.size(); i++) {
                GridTemplate.Entry entry = entries.get(i);
                if (entry instanceof GridTemplate.TrackEntry te) {
                    nonRepeatingUsed += trackDefiniteValue(te.track(), innerSize);
                } else if (entry instanceof GridTemplate.RepeatEntry re && re.mode() == GridTemplate.RepeatMode.COUNT) {
                    float sum = 0.0f;
                    List<GridTemplate.Entry> sub = re.template().entries();
                    for (int j = 0; j < sub.size(); j++) {
                        if (sub.get(j) instanceof GridTemplate.TrackEntry ste) {
                            sum += trackDefiniteValue(ste.track(), innerSize);
                        }
                    }
                    nonRepeatingUsed += sum * re.count();
                }
            }

            Length gapLen = isRowAxis ? style.gapY : style.gapX;
            float gapSize = FloatMath.resolveOrZero(gapLen, innerSize);

            float perRepetitionTrackUsed = 0.0f;
            List<GridTemplate.Entry> repSub = autoRepeatEntry.template().entries();
            for (int j = 0; j < repSub.size(); j++) {
                if (repSub.get(j) instanceof GridTemplate.TrackEntry ste) {
                    perRepetitionTrackUsed += trackDefiniteValue(ste.track(), innerSize);
                }
            }

            int firstGapCount = Math.max(nonAutoRepeatingCount + repetitionTrackCount - 1, 0);
            float firstRepUsed = nonRepeatingUsed + perRepetitionTrackUsed + (firstGapCount * gapSize);
            if (firstRepUsed > innerSize) {
                numRepetitions = 1;
            } else {
                float perRepUsed = perRepetitionTrackUsed + (repetitionTrackCount * gapSize);
                float fitCount = (innerSize - firstRepUsed) / perRepUsed;
                numRepetitions = strategy == AutoRepeatStrategy.MAX_REPETITIONS_THAT_DO_NOT_OVERFLOW
                    ? ((int) Math.floor(fitCount)) + 1
                    : ((int) Math.ceil(fitCount)) + 1;
            }
        }

        return new int[] { numRepetitions, nonAutoRepeatingCount + (repetitionTrackCount * numRepetitions) };
    }

    private static int countTracks(GridTemplate template) {
        int count = 0;
        List<GridTemplate.Entry> entries = template.entries();
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i) instanceof GridTemplate.TrackEntry) {
                count++;
            }
        }
        return count;
    }

    private static boolean hasFixedComponent(Track t) {
        return t.minKind() == Track.MinKind.PX || t.minKind() == Track.MinKind.PERCENT
            || t.maxKind() == Track.MaxKind.PX || t.maxKind() == Track.MaxKind.PERCENT;
    }

    private static float trackDefiniteValue(Track t, float parentSize) {
        float maxV = GridTrack.of(t).maxDefiniteValue(parentSize);
        float minV = GridTrack.of(t).minDefiniteValue(parentSize);
        if (FloatMath.isDefined(maxV)) {
            return FloatMath.maybeMax(maxV, minV);
        }
        return minV;
    }

    public static void initializeGridTracks(
        ArrayList<GridTrack> tracks,
        GridTrackCounts counts,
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
        int nonAutoRepeatingCount = 0;
        if (template != null && !template.isEmpty()) {
            List<GridTemplate.Entry> entries = template.entries();
            for (int i = 0; i < entries.size(); i++) {
                GridTemplate.Entry entry = entries.get(i);
                if (entry instanceof GridTemplate.TrackEntry) {
                    nonAutoRepeatingCount += 1;
                } else if (entry instanceof GridTemplate.RepeatEntry re && re.mode() == GridTemplate.RepeatMode.COUNT) {
                    nonAutoRepeatingCount += re.count() * countTracks(re.template());
                }
            }
        }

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

        if (counts.explicit > 0 && template != null && !template.isEmpty()) {
            List<GridTemplate.Entry> entries = template.entries();
            for (int i = 0; i < entries.size(); i++) {
                GridTemplate.Entry entry = entries.get(i);
                if (entry instanceof GridTemplate.TrackEntry te) {
                    tracks.add(GridTrack.of(te.track()));
                    tracks.add(GridTrack.gutter(gap));
                    currentTrackIndex++;
                } else if (entry instanceof GridTemplate.RepeatEntry re) {
                    ArrayList<Track> subTracks = new ArrayList<>();
                    List<GridTemplate.Entry> sub = re.template().entries();
                    for (int j = 0; j < sub.size(); j++) {
                        if (sub.get(j) instanceof GridTemplate.TrackEntry ste) {
                            subTracks.add(ste.track());
                        }
                    }
                    int subLen = subTracks.size();
                    if (subLen == 0) continue;

                    if (re.mode() == GridTemplate.RepeatMode.COUNT) {
                        int total = subLen * re.count();
                        for (int k = 0; k < total; k++) {
                            tracks.add(GridTrack.of(subTracks.get(k % subLen)));
                            tracks.add(GridTrack.gutter(gap));
                            currentTrackIndex++;
                        }
                    } else {
                        int autoRepeatedCount = counts.explicit - nonAutoRepeatingCount;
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
                                if (prev.kind == GridTrack.Kind.TRACK && !prev.isCollapsed) {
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
