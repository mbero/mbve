package io.github.mbero.mbve.domain.port.out;

import io.github.mbero.mbve.domain.model.Video;
import java.util.List;
import java.util.Optional;

/** Keeps the state of every video across restarts, and the files of the newest videos. */
public interface VideoStore {

    /**
     * Returns the video of the note at this revision.
     *
     * @throws StoreFailure when the store cannot be read
     */
    Optional<Video> find(String note, int revision);

    /**
     * Stores a new video (id 0) and returns it with its id, or replaces the stored row with the same id.
     *
     * @throws StoreFailure when the store cannot be written
     */
    Video save(Video video);

    /**
     * Returns at most {@code limit} videos, the most recently changed first.
     *
     * @throws StoreFailure when the store cannot be read
     */
    List<Video> newest(int limit);

    /**
     * Returns the newest revision of every note that has a video.
     *
     * @throws StoreFailure when the store cannot be read
     */
    List<Video> latestPerNote();

    /**
     * Deletes the files of every video beyond the {@code keep} most recently changed; the rows stay.
     *
     * @return the number of videos whose files were deleted
     * @throws StoreFailure when the files cannot be deleted
     */
    int pruneFiles(int keep);
}
