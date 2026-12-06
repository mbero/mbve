package io.github.mbero.mbve.domain.port.out;

import io.github.mbero.mbve.domain.model.Rendered;
import io.github.mbero.mbve.domain.model.Storyboard;
import java.nio.file.Path;

/** Draws a storyboard as a silent video with captions, by an external program. */
public interface SceneRenderer {

    /**
     * Checks that every program the renderer needs exists, before any paid step runs; a preview needs no encoder.
     *
     * @throws RenderUnavailable naming the missing program
     */
    void check(boolean preview);

    /**
     * Renders the storyboard into the folder, or with {@code preview} one still image per scene.
     *
     * @param crumb the path line in the top-left corner of each scene, such as the note path
     * @throws RenderUnavailable when a program is missing
     * @throws RenderFailure when the render fails or exceeds its time budget
     */
    Rendered render(Storyboard storyboard, String crumb, Path folder, boolean preview);
}
