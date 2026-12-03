package io.github.mbero.mbve.adapter.in.cli;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mbero.mbve.domain.model.Draft;
import io.github.mbero.mbve.domain.model.Storyboard;
import io.github.mbero.mbve.domain.model.Video;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StoryboardCommandTest {

    @TempDir
    Path dir;

    private final ByteArrayOutputStream out = new ByteArrayOutputStream();
    private final ByteArrayOutputStream err = new ByteArrayOutputStream();
    private final List<String> texts = new ArrayList<>();
    private BiFunction<String, String, Draft> drafts;

    private int run(String note, boolean json) {
        return new StoryboardCommand((name, text) -> {
            texts.add(text);
            return drafts.apply(name, text);
        }, new PrintStream(out, true, StandardCharsets.UTF_8), new PrintStream(err, true, StandardCharsets.UTF_8))
                .run(note, json);
    }

    private String note(String name, String text) throws Exception {
        Path file = dir.resolve(name);
        Files.writeString(file, text, StandardCharsets.UTF_8);
        return file.toString();
    }

    private static Storyboard board() {
        return new Storyboard(1, "en", "MCP", List.of(new Storyboard.Scene("quote", null, "Hello.", null, null, null,
                null, null, null, null, "Only facts.", null)));
    }

    @Test
    void aStoryboardIsPrintedAsJsonAndTheExitCodeIsZero() throws Exception {
        drafts = (name, text) -> new Draft(name, Video.SCRIPT_READY, board(), null);
        String path = note("mcp.md", "---\nvideo.revision: 1\n---\nText.");
        assertThat(run(path, false)).isEqualTo(StoryboardCommand.OK);
        assertThat(out.toString(StandardCharsets.UTF_8)).contains("\"title\" : \"MCP\"");
        assertThat(texts).containsExactly("---\nvideo.revision: 1\n---\nText.");
        out.reset();
        assertThat(run(path, true)).isZero();
        assertThat(out.toString(StandardCharsets.UTF_8)).contains("\"outcome\" : \"script_ready\"",
                "\"note\" : \"" + path.replace("\\", "\\\\") + "\"", "\"reason\" : null", "\"title\" : \"MCP\"");
    }

    @Test
    void aRefusalGoesToTheErrorStreamOrIntoTheJsonAnswer() throws Exception {
        drafts = (name, text) -> new Draft(name, Video.REFUSED, null, "video.revision is missing");
        String path = note("plain.md", "Text.");
        assertThat(run(path, false)).isEqualTo(StoryboardCommand.REFUSED);
        assertThat(err.toString(StandardCharsets.UTF_8)).isEqualTo("refused: video.revision is missing"
                + System.lineSeparator());
        assertThat(run(path, true)).isEqualTo(StoryboardCommand.REFUSED);
        assertThat(out.toString(StandardCharsets.UTF_8)).contains("\"storyboard\" : null");
        drafts = (name, text) -> new Draft(name, Video.FAILED, null, "The Claude API answered 529.");
        assertThat(run(path, false)).isEqualTo(StoryboardCommand.FAILED);
    }

    @Test
    void aMissingOtherOrBinaryFileIsRefusedWithoutACall() throws Exception {
        drafts = (name, text) -> {
            throw new AssertionError("no draft expected");
        };
        Path binary = dir.resolve("bin.md");
        Files.write(binary, new byte[] {(byte) 0xC3, (byte) 0x28});
        for (String path : new String[] {dir.resolve("missing.md").toString(), note("note.txt", "Text."),
                binary.toString(), dir.toString()}) {
            err.reset();
            assertThat(run(path, false)).isEqualTo(StoryboardCommand.REFUSED);
            assertThat(err.toString(StandardCharsets.UTF_8)).startsWith("refused: the note must be a readable UTF-8"
                    + " .md file");
        }
        Files.writeString(dir.resolve("big.md"), "x".repeat(1_000_001));
        assertThat(run(dir.resolve("big.md").toString(), false)).isEqualTo(StoryboardCommand.REFUSED);
    }
}
