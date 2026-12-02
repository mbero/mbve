package io.github.mbero.mbve.adapter.out.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.mbero.mbve.domain.model.Storyboard;
import io.github.mbero.mbve.domain.model.Video;
import io.github.mbero.mbve.domain.port.out.StoreFailure;
import io.github.mbero.mbve.domain.port.out.VideoStore;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Keeps the video state in the table {@code videos} of the SQLite file {@code mbve.db}, the storyboard as JSON text, and
 * the files of each video in {@code <videos>/<id>/}. Pruning deletes files only; the rows stay.
 */
public class SqliteVideoStore implements VideoStore {

    private static final String COLUMNS = "id, note, revision, state, lang, length, voice, storyboard, reason, "
            + "detected_at, updated_at";
    private static final String NEWEST_FIRST = " ORDER BY updated_at DESC, id DESC";

    private final SqliteFile database;
    private final Path videos;
    private final ObjectMapper json = new ObjectMapper();

    public SqliteVideoStore(Path file, Path videos) {
        this.database = new SqliteFile(file, "/db/videos.sql");
        this.videos = videos.toAbsolutePath();
    }

    @Override
    public synchronized Optional<Video> find(String note, int revision) {
        List<Video> found = query("SELECT " + COLUMNS + " FROM videos WHERE note = ? AND revision = ?", note, revision);
        return found.stream().findFirst();
    }

    @Override
    public synchronized Video save(Video video) {
        try (Connection connection = database.open()) {
            if (video.id() == 0) {
                return insert(connection, video);
            }
            try (PreparedStatement update = connection.prepareStatement("UPDATE videos SET state = ?, "
                    + "storyboard = ?, reason = ?, updated_at = ? WHERE id = ?")) {
                update.setString(1, video.state());
                update.setString(2, storyboardJson(video.storyboard()));
                update.setString(3, video.reason());
                update.setString(4, video.updatedAt().toString());
                update.setLong(5, video.id());
                if (update.executeUpdate() != 1) {
                    throw new StoreFailure("The video " + video.id() + " is not in the store: " + database.path(), null);
                }
                return video;
            }
        } catch (SQLException failure) {
            throw new StoreFailure("The video store cannot be written: " + database.path(), failure);
        }
    }

    private Video insert(Connection connection, Video video) throws SQLException {
        try (PreparedStatement insert = connection.prepareStatement("INSERT INTO videos (note, revision, state, "
                + "lang, length, voice, storyboard, reason, detected_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                Statement.RETURN_GENERATED_KEYS)) {
            insert.setString(1, video.note());
            insert.setInt(2, video.revision());
            insert.setString(3, video.state());
            insert.setString(4, video.lang());
            insert.setString(5, video.length());
            insert.setString(6, video.voice());
            insert.setString(7, storyboardJson(video.storyboard()));
            insert.setString(8, video.reason());
            insert.setString(9, video.detectedAt().toString());
            insert.setString(10, video.updatedAt().toString());
            insert.executeUpdate();
            try (ResultSet keys = insert.getGeneratedKeys()) {
                keys.next();
                return new Video(keys.getLong(1), video.note(), video.revision(), video.state(), video.lang(),
                        video.length(), video.voice(), video.storyboard(), video.reason(), video.detectedAt(),
                        video.updatedAt());
            }
        }
    }

    @Override
    public synchronized List<Video> newest(int limit) {
        return query("SELECT " + COLUMNS + " FROM videos" + NEWEST_FIRST + " LIMIT ?", Math.max(0, limit));
    }

    @Override
    public synchronized List<Video> latestPerNote() {
        return query("SELECT " + COLUMNS + " FROM videos v WHERE revision = "
                + "(SELECT MAX(revision) FROM videos w WHERE w.note = v.note) ORDER BY note");
    }

    @Override
    public synchronized int pruneFiles(int keep) {
        List<Video> older = query("SELECT " + COLUMNS + " FROM videos" + NEWEST_FIRST + " LIMIT -1 OFFSET ?",
                Math.max(0, keep));
        int deleted = 0;
        for (Video video : older) {
            Path folder = videos.resolve(Long.toString(video.id()));
            if (Files.isDirectory(folder)) {
                delete(folder);
                deleted++;
            }
        }
        return deleted;
    }

    private static void delete(Path folder) {
        try (Stream<Path> walk = Files.walk(folder)) {
            for (Path path : walk.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(path);
            }
        } catch (IOException failure) {
            throw new StoreFailure("The video files cannot be deleted: " + folder, failure);
        }
    }

    private List<Video> query(String sql, Object... parameters) {
        try (Connection connection = database.open(); PreparedStatement select = connection.prepareStatement(sql)) {
            for (int i = 0; i < parameters.length; i++) {
                select.setObject(i + 1, parameters[i]);
            }
            List<Video> out = new ArrayList<>();
            try (ResultSet rows = select.executeQuery()) {
                while (rows.next()) {
                    out.add(new Video(rows.getLong(1), rows.getString(2), rows.getInt(3), rows.getString(4),
                            rows.getString(5), rows.getString(6), rows.getString(7), storyboard(rows.getString(8)),
                            rows.getString(9), Instant.parse(rows.getString(10)), Instant.parse(rows.getString(11))));
                }
            }
            return out;
        } catch (SQLException failure) {
            throw new StoreFailure("The video store cannot be read: " + database.path(), failure);
        }
    }

    private String storyboardJson(Storyboard storyboard) {
        try {
            return storyboard == null ? null : json.writeValueAsString(storyboard);
        } catch (JsonProcessingException failure) {
            throw new StoreFailure("The storyboard cannot be written as JSON", failure);
        }
    }

    private Storyboard storyboard(String text) {
        try {
            return text == null ? null : json.readValue(text, Storyboard.class);
        } catch (JsonProcessingException failure) {
            throw new StoreFailure("A stored storyboard cannot be read: " + database.path(), failure);
        }
    }
}
