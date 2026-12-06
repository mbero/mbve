package io.github.mbero.mbve.domain.model;

import java.time.Instant;

/**
 * The stored state of the video of one note at one {@code video.revision}. The storyboard is null until the
 * state is {@code script_ready}; the reason explains a {@code refused}, {@code failed} or {@code withdrawn} state.
 */
public record Video(long id, String note, int revision, String state, String lang, String length, String voice,
        Storyboard storyboard, String reason, Instant detectedAt, Instant updatedAt) {

    /** The note qualifies and its storyboard is not written yet. */
    public static final String DETECTED = "detected";
    /** A valid storyboard is stored. */
    public static final String SCRIPT_READY = "script_ready";
    /** The storyboard cannot be made from this revision; only a new {@code video.revision} tries again. */
    public static final String REFUSED = "refused";
    /** A temporary failure, such as an unreachable API; the next run tries the same revision again. */
    public static final String FAILED = "failed";
    /** The note lost the site tag or the video tag; no new work starts for it. */
    public static final String WITHDRAWN = "withdrawn";
    /** The owner approved the storyboard; only now may a paid narration or a render start. */
    public static final String APPROVED = "approved";

    /** A new row for a candidate; the store gives it its id. */
    public static Video detected(VideoSnapshot.Candidate candidate, Instant now) {
        return new Video(0, candidate.note(), candidate.revision(), DETECTED, orEmpty(candidate.lang()),
                orEmpty(candidate.length()), orEmpty(candidate.voice()), null, null, now, now);
    }

    /** mb2e sends a setting that a note does not have as null; the video keeps it as an empty text. */
    private static String orEmpty(String value) {
        return value == null ? "" : value;
    }

    /** The same video in a new state. */
    public Video with(String newState, Storyboard newStoryboard, String newReason, Instant now) {
        return new Video(id, note, revision, newState, lang, length, voice, newStoryboard, newReason, detectedAt, now);
    }
}
