package io.github.mbero.mbve.domain.service;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mbero.mbve.domain.model.StoryboardRun;
import io.github.mbero.mbve.domain.model.Video;
import io.github.mbero.mbve.domain.model.VideoSnapshot;
import io.github.mbero.mbve.domain.port.out.ScriptFailure;
import io.github.mbero.mbve.domain.port.out.ScriptWriter;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

class StoryboardServiceTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-02T10:00:00Z"), ZoneOffset.UTC);
    private static final Map<String, Object> VALID = Map.of("schemaVersion", 1, "lang", "en", "title", "MCP",
            "scenes", List.of(Map.of("type", "quote", "narration", "Hello.", "text", "Only facts.")));

    private final Map<String, VideoSnapshot.Candidate> candidates = new LinkedHashMap<>();
    private final List<VideoSnapshot.Rejection> rejected = new ArrayList<>();
    private final InMemoryVideoStore store = new InMemoryVideoStore();
    private final List<ScriptWriter.Request> requests = new ArrayList<>();
    private Function<ScriptWriter.Request, ScriptWriter.Answer> answers = request -> ScriptWriter.Answer.of(VALID);

    private final ScriptWriter writer = request -> {
        requests.add(request);
        return answers.apply(request);
    };

    private StoryboardRun run(int maxNoteCharacters, VideoSnapshot snapshot) {
        return new StoryboardService(store, writer, new StoryboardService.Limits(maxNoteCharacters, 20), CLOCK)
                .run(snapshot);
    }

    private VideoSnapshot snapshot() {
        return new VideoSnapshot(1, "t-1", "blog-ready", "video-ready", List.copyOf(candidates.values()),
                List.copyOf(rejected));
    }

    private StoryboardRun run(int maxNoteCharacters) {
        return run(maxNoteCharacters, snapshot());
    }

    private StoryboardRun run() {
        return run(60_000);
    }

    private void note(String path, int revision, String lang, String text) {
        candidates.put(path, new VideoSnapshot.Candidate(path, revision, lang, "", "", text));
    }

    @Test
    void aCandidateGetsAValidStoryboardFromItsText() {
        note("ai/mcp.md", 2, "en", "  MCP connects tools.\n");
        StoryboardRun result = run();

        assertThat(result.outcome()).isEqualTo("ok");
        assertThat(result.traceId()).isEqualTo("t-1");
        assertThat(result.count(Video.SCRIPT_READY)).isEqualTo(1);
        assertThat(requests).containsExactly(new ScriptWriter.Request("ai/mcp.md", "MCP connects tools.", "en", "short"));
        Video video = store.all().get(0);
        assertThat(video.state()).isEqualTo(Video.SCRIPT_READY);
        assertThat(video.revision()).isEqualTo(2);
        assertThat(video.storyboard().title()).isEqualTo("MCP");
        assertThat(video.detectedAt()).isEqualTo(CLOCK.instant());
        assertThat(store.prunes()).containsExactly(20);
    }

    @Test
    void aSettingThatTheSnapshotSendsAsNullIsStoredAsEmpty() {
        candidates.put("a.md", new VideoSnapshot.Candidate("a.md", 1, null, null, null, "Text."));
        run();
        Video video = store.all().get(0);
        assertThat(video).extracting(Video::lang, Video::length, Video::voice).containsExactly("", "", "");
        assertThat(requests.get(0).length()).isEqualTo("short");
    }

    @Test
    void theSameRevisionIsSkippedAndANewRevisionGetsANewVideo() {
        note("a.md", 1, "", "Text.");
        run();
        StoryboardRun again = run();
        assertThat(again.changed()).isEmpty();
        assertThat(again.skipped()).isEqualTo(1);
        assertThat(requests).hasSize(1);

        note("a.md", 2, "", "Text.");
        run();
        assertThat(store.all()).extracting(Video::revision).containsExactly(1, 2);
        assertThat(requests).hasSize(2);
    }

    @Test
    void anInvalidStoryboardIsRefusedAndNotTriedAgainForTheSameRevision() {
        note("a.md", 1, "pl", "Tekst.");
        StoryboardRun result = run();
        assertThat(result.count(Video.REFUSED)).isEqualTo(1);
        Video video = store.all().get(0);
        assertThat(video.reason()).isEqualTo("invalid storyboard: lang must be 'pl', not 'en'");
        assertThat(video.storyboard()).isNull();
        run();
        assertThat(requests).hasSize(1);
    }

    @Test
    void aRefusalOfTheWriterIsStoredWithItsReason() {
        note("a.md", 1, "", "Text.");
        answers = request -> ScriptWriter.Answer.refused("the answer reached the output token cap of 8000");
        run();
        assertThat(store.all().get(0).state()).isEqualTo(Video.REFUSED);
        assertThat(store.all().get(0).reason()).isEqualTo("the answer reached the output token cap of 8000");
    }

    @Test
    void aTemporaryFailureIsTriedAgainOnTheNextRun() {
        note("a.md", 1, "", "Text.");
        answers = request -> {
            throw new ScriptFailure("The Claude API answered 529 overloaded_error.", null);
        };
        StoryboardRun failed = run();
        assertThat(failed.count(Video.FAILED)).isEqualTo(1);
        assertThat(store.all().get(0).reason()).contains("529");

        answers = request -> ScriptWriter.Answer.of(VALID);
        run();
        assertThat(store.all()).hasSize(1);
        assertThat(store.all().get(0).state()).isEqualTo(Video.SCRIPT_READY);
        assertThat(store.all().get(0).reason()).isNull();
    }

    @Test
    void aNoteOverTheSizeLimitOrWithoutTextIsRefusedBeforeAnyCall() {
        note("long.md", 1, "", "x".repeat(101));
        note("empty.md", 1, "", "   ");
        note("null.md", 1, "", null);
        run(100);
        assertThat(requests).isEmpty();
        assertThat(store.find("long.md", 1).orElseThrow().reason())
                .isEqualTo("the note has 101 characters, more than the limit of 100");
        assertThat(store.find("empty.md", 1).orElseThrow().reason())
                .isEqualTo("the note has no text below its front matter");
        assertThat(store.find("null.md", 1).orElseThrow().state()).isEqualTo(Video.REFUSED);
    }

    @Test
    void aNoteMissingFromTheSnapshotIsWithdrawnAndComesBackWithoutANewCall() {
        note("a.md", 1, "", "Text.");
        note("b.md", 1, "", "Text.");
        run();
        candidates.clear();
        rejected.add(new VideoSnapshot.Rejection("a.md", "not on the site: the note does not carry the tag 'blog-ready'"));
        StoryboardRun withdrawn = run();
        assertThat(withdrawn.count(Video.WITHDRAWN)).isEqualTo(2);
        assertThat(store.find("a.md", 1).orElseThrow().reason())
                .isEqualTo("not on the site: the note does not carry the tag 'blog-ready'");
        assertThat(store.find("b.md", 1).orElseThrow().reason())
                .isEqualTo("the note is gone or no longer carries the tag 'video-ready'");
        assertThat(store.find("a.md", 1).orElseThrow().storyboard()).isNotNull();
        assertThat(run().changed()).as("a withdrawn video stays withdrawn").isEmpty();

        rejected.clear();
        note("a.md", 1, "", "Text.");
        StoryboardRun back = run();
        assertThat(back.count(Video.SCRIPT_READY)).isEqualTo(1);
        assertThat(requests).hasSize(2);
    }

    @Test
    void aWithdrawnVideoWithoutStoryboardIsWrittenWhenItQualifiesAgain() {
        note("a.md", 1, "", "Text.");
        answers = request -> ScriptWriter.Answer.refused("no");
        run();
        Video refused = store.all().get(0);
        store.save(refused.with(Video.WITHDRAWN, null, "gone", CLOCK.instant()));
        answers = request -> ScriptWriter.Answer.of(VALID);
        run();
        assertThat(store.all().get(0).state()).isEqualTo(Video.SCRIPT_READY);
    }

    @Test
    void aVideoLeftDetectedByAStoppedRunIsWrittenOnTheNextRun() {
        note("a.md", 1, "", "Text.");
        store.save(Video.detected(candidates.get("a.md"), CLOCK.instant()));
        StoryboardRun result = run();
        assertThat(result.count(Video.SCRIPT_READY)).isEqualTo(1);
        assertThat(store.all()).hasSize(1);
    }

    @Test
    void aSnapshotOfAnotherSchemaVersionStartsNoWork() {
        note("a.md", 1, "", "Text.");
        StoryboardRun result = run(100, new VideoSnapshot(2, "t-2", "blog-ready", "video-ready",
                List.copyOf(candidates.values()), null));
        assertThat(result.outcome()).isEqualTo("refused");
        assertThat(result.detail()).isEqualTo("the snapshot has schema version 2; this mbve reads version 1");
        assertThat(requests).isEmpty();
        assertThat(store.prunes()).isEmpty();
    }

    @Test
    void aSnapshotWithoutATraceIdGetsOne() {
        StoryboardRun result = run(100, new VideoSnapshot(1, " ", "blog-ready", "video-ready", null, null));
        assertThat(result.traceId()).isNotBlank();
        assertThat(result.outcome()).isEqualTo("ok");
    }
}
