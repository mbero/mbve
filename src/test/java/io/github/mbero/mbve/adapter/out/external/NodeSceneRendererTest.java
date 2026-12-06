package io.github.mbero.mbve.adapter.out.external;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.mbero.mbve.domain.model.Rendered;
import io.github.mbero.mbve.domain.model.Storyboard;
import io.github.mbero.mbve.domain.port.out.RenderFailure;
import io.github.mbero.mbve.domain.port.out.RenderUnavailable;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Runs the adapter against a shell script in place of {@code render.mjs}; a file {@code mode} picks its answer. */
class NodeSceneRendererTest {

    private static final String SECRET = "sk-ant-test-secret";
    private static final String PROGRAM = """
            dir=$(dirname "$0"); mode=$(cat "$dir/mode")
            if [ "$1" = "--check" ]; then
              [ "$mode" = missing ] && { echo '{"missing":"ffmpeg","detail":"ffmpeg is not on the PATH"}'; exit 3; }
              echo "$*" >> "$dir/checks"; echo '{"ok":true}'; exit 0
            fi
            while [ $# -gt 0 ]; do
              case "$1" in --input) input=$2; shift;; --template) template=$2; shift;; --out) out=$2; shift;;
                --home) home=$2; shift;;
                --preview) preview=1;; esac; shift
            done
            printf '%s\\n%s\\n' "$home" "$TMPDIR" > "$dir/places"
            [ -f "$template/index.html" ] && [ -f "$template/fonts/OFL-Inter.txt" ] && cp "$input" "$dir/input"
            case "$mode" in
              fail) for i in 1 2 3 4 5 6; do echo "line $i" >&2; done; echo "key SECRET rejected" >&2; exit 1;;
              slow) sleep 30;;
              outside) echo '{"video":"../escape.mp4","seconds":1}';;
              novideo) echo '{"video":"video.mp4","seconds":1}';;
              garbage) echo 'not json';;
              *) if [ -n "$preview" ]; then : > "$out/preview-00.jpg"; echo '{"previews":["preview-00.jpg"],"seconds":12.5}'
                 else : > "$out/video.mp4"; echo 'progress'; echo '{"video":"video.mp4","seconds":12.5}'; fi;;
            esac
            """.replace("SECRET", SECRET);

    @TempDir
    Path renderer;
    @TempDir
    Path folder;

    @BeforeEach
    void program() throws Exception {
        Files.writeString(renderer.resolve(NodeSceneRenderer.PROGRAM), PROGRAM);
        mode("ok");
    }

    private void mode(String mode) throws Exception {
        Files.writeString(renderer.resolve("mode"), mode);
    }

    private NodeSceneRenderer adapter(Duration budget) {
        return new NodeSceneRenderer("sh", renderer, budget, List.of(SECRET));
    }

    private static Storyboard board() {
        return new Storyboard(1, "pl", "Zażółć", List.of(new Storyboard.Scene("quote", null, "Hello.", null, null,
                null, null, null, null, null, "Only facts.", null)));
    }

    @Test
    void aRenderCopiesTheTemplateAndReturnsTheVideoOfTheLastLine() throws Exception {
        Rendered rendered = adapter(Duration.ofMinutes(1)).render(board(), "~/knowledge-hub/ai/mcp", folder, false);
        assertThat(rendered.video()).isEqualTo(folder.resolve("out/video.mp4").toAbsolutePath());
        assertThat(rendered.seconds()).isEqualTo(12.5);
        String input = Files.readString(renderer.resolve("input"), StandardCharsets.UTF_8);
        assertThat(input).contains("\"crumb\":\"~/knowledge-hub/ai/mcp\"", "\"title\":\"Zażółć\"");
        assertThat(Files.readAllLines(renderer.resolve("places"))).containsExactly(
                folder.resolve("home").toAbsolutePath().toString(), folder.resolve("tmp").toAbsolutePath().toString());
        assertThat(Files.readString(renderer.resolve("checks")).strip()).isEqualTo("--check");
    }

    @Test
    void aPreviewReturnsTheStillsAndChecksWithoutTheEncoder() throws Exception {
        Rendered rendered = adapter(Duration.ofMinutes(1)).render(board(), "", folder, true);
        assertThat(rendered.video()).isNull();
        assertThat(rendered.previews()).containsExactly(folder.resolve("out/preview-00.jpg").toAbsolutePath());
        assertThat(Files.readString(renderer.resolve("checks")).strip()).isEqualTo("--check --preview");
    }

    @Test
    void theCheckNamesTheMissingProgram() throws Exception {
        mode("missing");
        assertThatThrownBy(() -> adapter(Duration.ofMinutes(1)).check(false)).isInstanceOf(RenderUnavailable.class)
                .hasMessage("ffmpeg is missing: ffmpeg is not on the PATH");
        assertThatThrownBy(() -> new NodeSceneRenderer("no-such-node-program", renderer, Duration.ofMinutes(1),
                List.of()).check(false)).isInstanceOf(RenderUnavailable.class).hasMessageStartingWith("Node is missing");
        Files.delete(renderer.resolve(NodeSceneRenderer.PROGRAM));
        assertThatThrownBy(() -> adapter(Duration.ofMinutes(1)).check(true)).isInstanceOf(RenderUnavailable.class)
                .hasMessageContaining("The renderer program is missing", "MBVE_RENDERER_DIR");
    }

    @Test
    void aFailedRenderNamesTheLastErrorLinesWithTheSecretMasked() throws Exception {
        mode("fail");
        assertThatThrownBy(() -> adapter(Duration.ofMinutes(1)).render(board(), "", folder, false))
                .isInstanceOf(RenderFailure.class).isNotInstanceOf(RenderUnavailable.class)
                .hasMessageContaining("exit code 1", "line 3 | line 4", "key *** rejected")
                .hasMessageNotContaining(SECRET).hasMessageNotContaining("line 2");
    }

    @Test
    void aRenderOverItsBudgetIsStoppedAndFails() throws Exception {
        mode("slow");
        long start = System.nanoTime();
        assertThatThrownBy(() -> adapter(Duration.ofSeconds(1)).render(board(), "", folder, false))
                .isInstanceOf(RenderFailure.class).hasMessageContaining("did not finish within 1 s");
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(20));
    }

    @Test
    void anAnswerThatNamesNoUsableVideoFails() throws Exception {
        for (Map.Entry<String, String> answer : Map.of("outside", "outside its output folder", "novideo",
                "wrote no video", "garbage", "no result line").entrySet()) {
            mode(answer.getKey());
            Path work = Files.createTempDirectory(folder, answer.getKey());
            assertThatThrownBy(() -> adapter(Duration.ofMinutes(1)).render(board(), "", work, false))
                    .as(answer.getKey()).isInstanceOf(RenderFailure.class).hasMessageContaining(answer.getValue());
        }
    }

    @Test
    void aFolderThatCannotBePreparedFails() throws Exception {
        Path blocker = Files.writeString(folder.resolve("blocker"), "a file, not a folder");
        assertThatThrownBy(() -> adapter(Duration.ofMinutes(1)).render(board(), "", blocker, false))
                .isInstanceOf(RenderFailure.class).hasMessageContaining("cannot be prepared");
    }

    @Test
    void theProgramNeverSeesAVariableOfMbve() {
        Map<String, String> child = ProgramRunner.childEnvironment(Map.of("PATH", "/bin", "MBVE_ANTHROPIC_API_KEY",
                SECRET, "mbve_db_password", "x", "SPRING_APPLICATION_JSON", "{}"), Map.of("HOME", "/work/home"));
        assertThat(child).containsOnly(Map.entry("PATH", "/bin"), Map.entry("HOME", "/work/home"));
        assertThat(ProgramRunner.mask(null, List.of(SECRET))).isNull();
        assertThat(ProgramRunner.mask("a " + SECRET, java.util.Arrays.asList(null, " ", SECRET))).isEqualTo("a ***");
    }
}
