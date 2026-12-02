package io.github.mbero.mbve.domain.port.in;

import io.github.mbero.mbve.domain.model.StoryboardRun;
import io.github.mbero.mbve.domain.model.VideoSnapshot;

/** Brings every candidate of a snapshot to a storyboard, once per {@code video.revision}. */
public interface StoryboardUseCase {

    StoryboardRun run(VideoSnapshot snapshot);
}
