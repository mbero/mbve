package io.github.mbero.mbve.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import io.github.mbero.mbve.domain.model.Storyboard;
import io.github.mbero.mbve.domain.model.Video;
import io.github.mbero.mbve.domain.model.VideoSnapshot;
import io.github.mbero.mbve.domain.port.out.StoreFailure;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.postgresql.ds.PGSimpleDataSource;

class PostgresVideoStoreTest {

    private static final Instant T0 = Instant.parse("2026-12-02T10:00:00Z");
    private static final Storyboard BOARD = new Storyboard(1, "en", "MCP", List.of(
            new Storyboard.Scene("compare-table", "Two ways", "Compare.", null, null, null, null, null,
                    List.of("MCP", "API"), List.of(List.of("tools", "endpoints")), null, null).withHighlight("ways"),
            new Storyboard.Scene("quote", null, "Quote.", null, null, null, null, null, null, null, "Żażółć", null)));

    @TempDir
    Path root;

    private PGSimpleDataSource source;
    private PostgresVideoStore store;

    @BeforeEach
    void open() {
        source = TestDatabase.freshSchema();
        DatabaseSchema.migrate(source, source.getCurrentSchema());
        store = new PostgresVideoStore(source, root.resolve("videos"));
    }

    private Video detected(String note, int revision, Instant at) {
        return store.save(Video.detected(new VideoSnapshot.Candidate(note, revision, "en", "short", "", "Text."), at));
    }

    @Test
    void aSavedVideoComesBackWithItsIdAndItsStoryboard() {
        Video video = detected("ai/mcp.md", 2, T0);
        assertThat(video.id()).isPositive();
        Video ready = store.save(video.with(Video.SCRIPT_READY, BOARD, null, T0.plusSeconds(5)));

        Video found = store.find("ai/mcp.md", 2).orElseThrow();
        assertThat(found).isEqualTo(ready);
        assertThat(found.storyboard().scenes().get(1).text()).isEqualTo("Żażółć");
        assertThat(found.storyboard().scenes()).extracting(Storyboard.Scene::highlight).containsExactly("ways", null);
        assertThat(store.find("ai/mcp.md", 3)).isEmpty();
    }

    @Test
    void theStateSurvivesANewStoreOnTheSameSchemaAndAMigrationRunsOnce() {
        detected("a.md", 1, T0);
        DatabaseSchema.migrate(source, source.getCurrentSchema());
        assertThat(new PostgresVideoStore(source, root.resolve("videos")).newest(5)).hasSize(1);
    }

    @Test
    void oneNoteHasOneRowPerRevision() {
        detected("a.md", 1, T0);
        assertThatThrownBy(() -> detected("a.md", 1, T0)).isInstanceOf(StoreFailure.class)
                .hasMessage("The video store cannot be written (SQL state 23505)");
    }

    @Test
    void newestAndLatestPerNoteOrderTheRows() {
        Video a1 = detected("a.md", 1, T0);
        detected("a.md", 2, T0.plusSeconds(1));
        detected("b.md", 1, T0.plusSeconds(2));
        store.save(a1.with(Video.REFUSED, null, "no", T0.plusSeconds(3)));

        assertThat(store.newest(2)).extracting(Video::note, Video::revision)
                .containsExactly(tuple("a.md", 1), tuple("b.md", 1));
        assertThat(store.latestPerNote()).extracting(Video::note, Video::revision)
                .containsExactly(tuple("a.md", 2), tuple("b.md", 1));
    }

    @Test
    void pruningDeletesTheFilesOfOlderVideosAndKeepsTheirRows() throws Exception {
        Video old = detected("old.md", 1, T0);
        Video mid = detected("mid.md", 1, T0.plusSeconds(1));
        Video fresh = detected("new.md", 1, T0.plusSeconds(2));
        for (Video video : List.of(old, mid, fresh)) {
            Path folder = Files.createDirectories(root.resolve("videos").resolve(Long.toString(video.id())).resolve("parts"));
            Files.writeString(folder.resolve("scene-1.mp4"), "x");
        }
        assertThat(store.pruneFiles(1)).isEqualTo(2);
        assertThat(root.resolve("videos").resolve(Long.toString(fresh.id()))).exists();
        assertThat(root.resolve("videos").resolve(Long.toString(old.id()))).doesNotExist();
        assertThat(store.newest(10)).hasSize(3);
        assertThat(store.pruneFiles(1)).isZero();
    }

    @Test
    void anUnknownIdOrAMissingTableIsAStoreFailureWithoutConnectionDetails() {
        Video ghost = new Video(99, "x.md", 1, Video.FAILED, "", "", "", null, null, T0, T0);
        assertThatThrownBy(() -> store.save(ghost)).isInstanceOf(StoreFailure.class)
                .hasMessage("The video 99 is not in the store");

        PostgresVideoStore unmigrated = new PostgresVideoStore(TestDatabase.freshSchema(), root.resolve("videos"));
        assertThatThrownBy(() -> unmigrated.newest(1)).isInstanceOf(StoreFailure.class)
                .hasMessage("The video store cannot be read (SQL state 42P01)");
        assertThatThrownBy(() -> unmigrated.save(ghost)).isInstanceOf(StoreFailure.class)
                .hasMessageStartingWith("The video store cannot be written");
    }

    @Test
    void anUnreachableDatabaseFailsTheMigrationWithTheSchemaName() {
        PGSimpleDataSource nowhere = new PGSimpleDataSource();
        nowhere.setUrl("jdbc:postgresql://127.0.0.1:1/none?connectTimeout=2");
        assertThatThrownBy(() -> DatabaseSchema.migrate(nowhere, "mbve")).isInstanceOf(StoreFailure.class)
                .hasMessage("The schema 'mbve' cannot be migrated");
    }
}
