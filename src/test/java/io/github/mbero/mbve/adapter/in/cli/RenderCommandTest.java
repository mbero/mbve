package io.github.mbero.mbve.adapter.in.cli;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mbero.mbve.domain.model.Render;
import io.github.mbero.mbve.domain.model.Rendered;
import io.github.mbero.mbve.domain.port.in.RenderUseCase;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RenderCommandTest {

    @TempDir
    Path dir;

    private final ByteArrayOutputStream out = new ByteArrayOutputStream();
    private final ByteArrayOutputStream err = new ByteArrayOutputStream();
    private final List<Object> inputs = new ArrayList<>();
    private final List<Path> folders = new ArrayList<>();
    private String outcome = Render.RENDERED;

    /** Writes the files a real render writes into its folder, then answers with the chosen outcome. */
    private final RenderUseCase renders = new RenderUseCase() {
        @Override
        public Render renderNote(String note, String noteText, Path folder, boolean preview) {
            inputs.add(noteText);
            return answer(note, folder, preview);
        }

        @Override
        public Render renderStoryboard(String source, Object tree, Path folder, boolean preview) {
            inputs.add(tree);
            return answer(source, folder, preview);
        }
    };

    private Render answer(String source, Path folder, boolean preview) {
        folders.add(folder);
        if (!outcome.equals(Render.RENDERED)) {
            return new Render(source, outcome, null, "the reason");
        }
        try {
            Path video = Files.writeString(folder.resolve("video.mp4"), "mp4");
            Path still = Files.writeString(folder.resolve("preview-00.jpg"), "jpg");
            return Render.rendered(source, preview ? new Rendered(null, List.of(still), 9.5)
                    : new Rendered(video, List.of(), 9.5));
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    private int run(String source, String target, boolean preview) {
        return new RenderCommand(renders, new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(err, true, StandardCharsets.UTF_8)).run(source, target, preview);
    }

    private String file(String name, String text) throws IOException {
        return Files.writeString(dir.resolve(name), text, StandardCharsets.UTF_8).toString();
    }

    @Test
    void aStoryboardFileBecomesAVideoBesideItAndTheWorkFolderIsRemoved() throws Exception {
        String source = file("mcp.json", "{\"title\": \"MCP\"}");
        assertThat(run(source, null, false)).isEqualTo(RenderCommand.OK);
        assertThat(inputs).containsExactly(Map.of("title", "MCP"));
        assertThat(dir.resolve("mcp.mp4")).hasContent("mp4");
        assertThat(out.toString(StandardCharsets.UTF_8).strip()).isEqualTo(dir.resolve("mcp.mp4").toString());
        assertThat(err.toString(StandardCharsets.UTF_8)).contains("rendered: 9.5 s of video");
        assertThat(folders.getFirst()).doesNotExist();
    }

    @Test
    void aNoteIsReadAsTextAndTheVideoGoesWhereOutSays() throws Exception {
        String source = file("mcp.md", "---\nvideo.revision: 1\n---\nText.");
        Path target = dir.resolve("videos/out.mp4");
        assertThat(run(source, target.toString(), false)).isZero();
        assertThat(inputs).containsExactly("---\nvideo.revision: 1\n---\nText.");
        assertThat(target).hasContent("mp4");
    }

    @Test
    void aPreviewWritesOneStillPerSceneBesideTheTarget() throws Exception {
        String source = file("mcp.json", "{}");
        assertThat(run(source, null, true)).isZero();
        assertThat(dir.resolve("mcp-preview-00.jpg")).hasContent("jpg");
        assertThat(dir.resolve("mcp.mp4")).doesNotExist();
    }

    @Test
    void aRefusalAndAFailureHaveTheirExitCodes() throws Exception {
        String source = file("mcp.json", "{}");
        outcome = Render.REFUSED;
        assertThat(run(source, null, false)).isEqualTo(RenderCommand.REFUSED);
        outcome = Render.FAILED;
        assertThat(run(source, null, false)).isEqualTo(RenderCommand.FAILED);
        assertThat(err.toString(StandardCharsets.UTF_8)).contains("refused: the reason", "failed: the reason");
    }

    @Test
    void aWrongInputIsRefusedBeforeAnyRender() throws Exception {
        assertThat(run(file("mcp.txt", "x"), null, false)).isEqualTo(RenderCommand.REFUSED);
        assertThat(run(file("mcp.json", "{}"), dir.resolve("out.mov").toString(), false))
                .isEqualTo(RenderCommand.REFUSED);
        assertThat(run(dir.resolve("missing.md").toString(), null, false)).isEqualTo(RenderCommand.REFUSED);
        Files.write(dir.resolve("latin.md"), new byte[] {(byte) 0xff, (byte) 0xfe});
        assertThat(run(dir.resolve("latin.md").toString(), null, false)).isEqualTo(RenderCommand.REFUSED);
        assertThat(run(file("broken.json", "{\"title\": "), null, false)).isEqualTo(RenderCommand.REFUSED);
        assertThat(inputs).isEmpty();
        assertThat(err.toString(StandardCharsets.UTF_8)).contains("must be a note (.md) or a storyboard (.json)",
                "must be an .mp4 file", "readable UTF-8 file", "no valid JSON");
    }

    @Test
    void aTargetThatCannotBeWrittenIsAFailure() throws Exception {
        String source = file("mcp.json", "{}");
        Path blocker = Files.writeString(dir.resolve("blocker"), "a file, not a folder");
        assertThat(run(source, blocker.resolve("out.mp4").toString(), false)).isEqualTo(RenderCommand.FAILED);
        assertThat(err.toString(StandardCharsets.UTF_8)).contains("the result cannot be written");
    }
}
