package io.github.mbero.mbve.domain.service;

import io.github.mbero.mbve.domain.model.Storyboard;
import io.github.mbero.mbve.domain.model.StoryboardRun;
import io.github.mbero.mbve.domain.model.Video;
import io.github.mbero.mbve.domain.model.VideoSnapshot;
import io.github.mbero.mbve.domain.port.in.StoryboardUseCase;
import io.github.mbero.mbve.domain.port.out.ScriptFailure;
import io.github.mbero.mbve.domain.port.out.ScriptWriter;
import io.github.mbero.mbve.domain.port.out.VideoStore;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Brings each candidate of a snapshot to a stored storyboard, once per {@code video.revision}, and marks the
 * videos of notes that are no longer candidates as withdrawn. Only the text of a candidate reaches the writer.
 */
public class StoryboardService implements StoryboardUseCase {

    /** The limits of one run: the note size that may reach the script writer, and the videos that keep files. */
    public record Limits(int maxNoteCharacters, int keepFiles) {
    }

    private final VideoStore store;
    private final ScriptWriter writer;
    private final Limits limits;
    private final Clock clock;

    public StoryboardService(VideoStore store, ScriptWriter writer, Limits limits, Clock clock) {
        this.store = store;
        this.writer = writer;
        this.limits = limits;
        this.clock = clock;
    }

    @Override
    public StoryboardRun run(VideoSnapshot snapshot) {
        String traceId = snapshot.traceId() == null || snapshot.traceId().isBlank()
                ? UUID.randomUUID().toString() : snapshot.traceId();
        if (snapshot.schemaVersion() != VideoSnapshot.SCHEMA_VERSION) {
            return StoryboardRun.refused(traceId, "the snapshot has schema version " + snapshot.schemaVersion()
                    + "; this mbve reads version " + VideoSnapshot.SCHEMA_VERSION);
        }
        List<Video> changed = new ArrayList<>(withdraw(snapshot));
        int skipped = 0;
        for (VideoSnapshot.Candidate candidate : snapshot.candidates()) {
            Optional<Video> work = next(candidate);
            if (work.isEmpty()) {
                skipped++;
            } else {
                changed.add(work.get());
            }
        }
        store.pruneFiles(limits.keepFiles());
        return new StoryboardRun(traceId, StoryboardRun.OK, null, changed, skipped);
    }

    /** Marks the newest video of each note that is no longer a candidate; its row and storyboard stay. */
    private List<Video> withdraw(VideoSnapshot snapshot) {
        Map<String, String> rejected = new HashMap<>();
        snapshot.rejected().forEach(rejection -> rejected.put(rejection.note(), rejection.reason()));
        List<String> candidates = snapshot.candidates().stream().map(VideoSnapshot.Candidate::note).toList();
        List<Video> out = new ArrayList<>();
        for (Video video : store.latestPerNote()) {
            if (candidates.contains(video.note()) || Video.WITHDRAWN.equals(video.state())) {
                continue;
            }
            String reason = rejected.getOrDefault(video.note(),
                    "the note is gone or no longer carries the tag '" + snapshot.videoTag() + "'");
            out.add(store.save(video.with(Video.WITHDRAWN, video.storyboard(), reason, clock.instant())));
        }
        return out;
    }

    /** The changed video of a candidate, or empty when its revision needs no work. */
    private Optional<Video> next(VideoSnapshot.Candidate candidate) {
        Optional<Video> stored = store.find(candidate.note(), candidate.revision());
        if (stored.isEmpty()) {
            return Optional.of(write(store.save(Video.detected(candidate, clock.instant())), candidate.text()));
        }
        Video video = stored.get();
        if (Video.FAILED.equals(video.state()) || Video.DETECTED.equals(video.state())) {
            // A temporary failure, or a run that stopped before it finished, tries the same revision again.
            return Optional.of(write(video, candidate.text()));
        }
        if (Video.WITHDRAWN.equals(video.state())) {
            // The note qualifies again: a stored storyboard comes back without a new call.
            return Optional.of(video.storyboard() == null ? write(video, candidate.text())
                    : store.save(video.with(Video.SCRIPT_READY, video.storyboard(), null, clock.instant())));
        }
        return Optional.empty();
    }

    private Video write(Video video, String noteText) {
        String text = noteText == null ? "" : noteText.strip();
        if (text.isEmpty()) {
            return finish(video, Video.REFUSED, null, "the note has no text below its front matter");
        }
        if (text.length() > limits.maxNoteCharacters()) {
            return finish(video, Video.REFUSED, null, "the note has " + text.length()
                    + " characters, more than the limit of " + limits.maxNoteCharacters());
        }
        ScriptWriter.Answer answer;
        try {
            answer = writer.write(new ScriptWriter.Request(video.note(), text, video.lang(),
                    StoryboardValidator.lengthOrDefault(video.length())));
        } catch (ScriptFailure failure) {
            return finish(video, Video.FAILED, null, failure.getMessage());
        }
        if (answer.refusal() != null) {
            return finish(video, Video.REFUSED, null, answer.refusal());
        }
        StoryboardValidator.Result result = StoryboardValidator.validate(answer.tree(), video.lang(), video.length());
        if (result.problem() != null) {
            return finish(video, Video.REFUSED, null, "invalid storyboard: " + result.problem());
        }
        return finish(video, Video.SCRIPT_READY, result.storyboard(), null);
    }

    private Video finish(Video video, String state, Storyboard storyboard, String reason) {
        return store.save(video.with(state, storyboard, reason, clock.instant()));
    }
}
