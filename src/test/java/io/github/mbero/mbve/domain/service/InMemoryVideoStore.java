package io.github.mbero.mbve.domain.service;

import io.github.mbero.mbve.domain.model.Video;
import io.github.mbero.mbve.domain.port.out.VideoStore;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** A video store in memory for tests; it records the retention limit of each prune. */
public class InMemoryVideoStore implements VideoStore {

    private final Map<Long, Video> rows = new LinkedHashMap<>();
    private final List<Integer> prunes = new ArrayList<>();
    private long nextId = 1;

    @Override
    public Optional<Video> find(String note, int revision) {
        return rows.values().stream().filter(v -> v.note().equals(note) && v.revision() == revision).findFirst();
    }

    @Override
    public Video save(Video video) {
        Video stored = video.id() == 0 ? new Video(nextId++, video.note(), video.revision(), video.state(),
                video.lang(), video.length(), video.voice(), video.storyboard(), video.reason(), video.detectedAt(),
                video.updatedAt()) : video;
        rows.put(stored.id(), stored);
        return stored;
    }

    @Override
    public List<Video> newest(int limit) {
        return rows.values().stream().sorted(Comparator.comparing(Video::updatedAt).reversed()).limit(limit).toList();
    }

    @Override
    public List<Video> latestPerNote() {
        Map<String, Video> latest = new LinkedHashMap<>();
        rows.values().forEach(v -> latest.merge(v.note(), v, (a, b) -> a.revision() >= b.revision() ? a : b));
        return List.copyOf(latest.values());
    }

    @Override
    public int pruneFiles(int keep) {
        prunes.add(keep);
        return 0;
    }

    public List<Video> all() {
        return List.copyOf(rows.values());
    }

    public List<Integer> prunes() {
        return List.copyOf(prunes);
    }
}
