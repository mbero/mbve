package io.github.mbero.mbve.domain.model;

import java.nio.file.Path;
import java.util.List;

/**
 * The files that one render wrote: the joined MP4 (null for a preview) and, for a preview, one still image per scene
 * at its busiest moment. {@code seconds} is the length of the whole video.
 */
public record Rendered(Path video, List<Path> previews, double seconds) {

    public Rendered {
        previews = List.copyOf(previews);
    }
}
