package io.github.mbero.mbve.domain.service;

import io.github.mbero.mbve.domain.model.Storyboard;
import io.github.mbero.mbve.domain.model.Video;
import io.github.mbero.mbve.domain.port.out.ScriptFailure;
import io.github.mbero.mbve.domain.port.out.ScriptWriter;

/**
 * Turns the text of one note into a valid storyboard or a reason. The server run and the CLI share it, so both
 * apply the same size limit, the same refusals and the same validation.
 */
final class ScriptStep {

    /** The new state of the video ({@code script_ready}, {@code refused} or {@code failed}) and its result. */
    record Result(String state, Storyboard storyboard, String reason) {
    }

    private ScriptStep() {
    }

    static Result write(ScriptWriter writer, int maxNoteCharacters, String note, String noteText, String lang,
            String length) {
        String text = noteText == null ? "" : noteText.strip();
        if (text.isEmpty()) {
            return new Result(Video.REFUSED, null, "the note has no text below its front matter");
        }
        if (text.length() > maxNoteCharacters) {
            return new Result(Video.REFUSED, null, "the note has " + text.length()
                    + " characters, more than the limit of " + maxNoteCharacters);
        }
        ScriptWriter.Answer answer;
        try {
            answer = writer.write(new ScriptWriter.Request(note, text, lang,
                    StoryboardValidator.lengthOrDefault(length)));
        } catch (ScriptFailure failure) {
            return new Result(Video.FAILED, null, failure.getMessage());
        }
        if (answer.refusal() != null) {
            return new Result(Video.REFUSED, null, answer.refusal());
        }
        StoryboardValidator.Result result = StoryboardValidator.validate(answer.tree(), lang, length);
        if (result.problem() != null) {
            return new Result(Video.REFUSED, null, "invalid storyboard: " + result.problem());
        }
        return new Result(Video.SCRIPT_READY, result.storyboard(), null);
    }
}
