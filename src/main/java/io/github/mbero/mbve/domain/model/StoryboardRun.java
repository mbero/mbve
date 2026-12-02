package io.github.mbero.mbve.domain.model;

import java.util.List;

/**
 * Result of one storyboard run: the videos that changed state, the number of candidates that needed no work, and,
 * for a refused run, why it did not start.
 */
public record StoryboardRun(String traceId, String outcome, String detail, List<Video> changed, int skipped) {

    public static final String OK = "ok";
    public static final String REFUSED = "refused";

    public StoryboardRun {
        changed = List.copyOf(changed);
    }

    public static StoryboardRun refused(String traceId, String detail) {
        return new StoryboardRun(traceId, REFUSED, detail, List.of(), 0);
    }

    /** Counts the changed videos in one state. */
    public long count(String state) {
        return changed.stream().filter(video -> video.state().equals(state)).count();
    }
}
