package io.github.mbero.mbve.domain.service;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mbero.mbve.domain.model.Draft;
import io.github.mbero.mbve.domain.model.Video;
import io.github.mbero.mbve.domain.port.out.ScriptFailure;
import io.github.mbero.mbve.domain.port.out.ScriptWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

class DraftServiceTest {

    private static final Map<String, Object> VALID = Map.of("schemaVersion", 1, "lang", "pl", "title", "MCP",
            "scenes", List.of(Map.of("type", "quote", "narration", "Hello.", "text", "Only facts.")));

    private final List<ScriptWriter.Request> requests = new ArrayList<>();
    private Function<ScriptWriter.Request, ScriptWriter.Answer> answers = request -> ScriptWriter.Answer.of(VALID);

    private Draft draft(String text) {
        return new DraftService(request -> {
            requests.add(request);
            return answers.apply(request);
        }, 100).draft("ai/mcp.md", text);
    }

    @Test
    void aNoteWithValidSettingsGetsAStoryboardFromItsTextBelowTheFrontMatter() {
        Draft draft = draft("﻿---\r\ntags: [x]\r\nvideo.revision: 3\r\nvideo.lang: pl\r\n---\r\nMCP łączy narzędzia.\r\n");
        assertThat(draft.outcome()).isEqualTo(Video.SCRIPT_READY);
        assertThat(draft.storyboard().title()).isEqualTo("MCP");
        assertThat(draft.reason()).isNull();
        assertThat(requests).containsExactly(new ScriptWriter.Request("ai/mcp.md", "MCP łączy narzędzia.", "pl",
                "short"));
    }

    @Test
    void wrongSettingsAreRefusedBeforeAnyCall() {
        assertThat(draft("---\nvideo.length: long\nvideo.revision: 1\n---\nText.").reason())
                .isEqualTo("video.length must be short or standard, not 'long'");
        assertThat(draft("No front matter.").reason()).isEqualTo("video.revision is missing");
        assertThat(requests).isEmpty();
    }

    @Test
    void theSharedStepRefusesAnEmptyOrLongNoteAndAnInvalidAnswerAndFailsOnACallError() {
        assertThat(draft("---\nvideo.revision: 1\n---\n  \n").reason()).contains("no text");
        assertThat(draft("---\nvideo.revision: 1\n---\n" + "x".repeat(101)).reason())
                .isEqualTo("the note has 101 characters, more than the limit of 100");
        answers = request -> ScriptWriter.Answer.of(Map.of("schemaVersion", 2));
        assertThat(draft("---\nvideo.revision: 1\n---\nText.").reason()).startsWith("invalid storyboard: ");
        answers = request -> ScriptWriter.Answer.refused("declined");
        assertThat(draft("---\nvideo.revision: 1\n---\nText.")).extracting(Draft::outcome, Draft::reason)
                .containsExactly(Video.REFUSED, "declined");
        answers = request -> {
            throw new ScriptFailure("The Claude API answered 529.", null);
        };
        assertThat(draft("---\nvideo.revision: 1\n---\nText.")).extracting(Draft::outcome, Draft::reason)
                .containsExactly(Video.FAILED, "The Claude API answered 529.");
    }
}
