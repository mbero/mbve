package io.github.mbero.mbve.domain.port.in;

import io.github.mbero.mbve.domain.model.Render;
import java.nio.file.Path;

/** Renders one video locally, from a note or from a storyboard that is already written, and stores nothing. */
public interface RenderUseCase {

    /** Writes the storyboard of the note (a paid call), then renders it into the folder. */
    Render renderNote(String note, String noteText, Path folder, boolean preview);

    /**
     * Validates a storyboard read from a JSON file and renders it into the folder; no paid call runs.
     *
     * @param tree the parsed JSON: maps, lists, texts and numbers
     */
    Render renderStoryboard(String source, Object tree, Path folder, boolean preview);
}
