package io.github.mbero.mbve.domain.service;

import io.github.mbero.mbve.domain.model.Draft;
import io.github.mbero.mbve.domain.model.Video;
import io.github.mbero.mbve.domain.port.in.DraftUseCase;
import io.github.mbero.mbve.domain.port.out.ScriptWriter;

/** Writes the storyboard of a local note with the same rules as a server run; the tags of the note do not count. */
public class DraftService implements DraftUseCase {

    private final ScriptWriter writer;
    private final int maxNoteCharacters;

    public DraftService(ScriptWriter writer, int maxNoteCharacters) {
        this.writer = writer;
        this.maxNoteCharacters = maxNoteCharacters;
    }

    @Override
    public Draft draft(String note, String noteText) {
        String text = noteText.replaceFirst("^﻿", "").replaceAll("\r\n?", "\n");
        VideoSettings.Read settings = VideoSettings.read(text);
        if (settings.problem() != null) {
            return new Draft(note, Video.REFUSED, null, settings.problem());
        }
        ScriptStep.Result result = ScriptStep.write(writer, maxNoteCharacters, note, FrontMatter.parse(text).body(),
                settings.lang(), settings.length());
        return new Draft(note, result.state(), result.storyboard(), result.reason());
    }
}
