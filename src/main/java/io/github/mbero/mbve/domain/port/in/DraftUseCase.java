package io.github.mbero.mbve.domain.port.in;

import io.github.mbero.mbve.domain.model.Draft;

/** Writes the storyboard of one local note and stores nothing. */
public interface DraftUseCase {

    /**
     * Checks the video settings of the note, then asks for its storyboard and validates it.
     *
     * @param note the name of the note in the answer and in the request to the model
     * @param noteText the whole note, with its front matter
     */
    Draft draft(String note, String noteText);
}
