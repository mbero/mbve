package io.github.mbero.mbve;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mbero.mbve.infrastructure.config.Settings;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MbveApplicationTest {

    @TempDir
    Path dir;

    private final ByteArrayOutputStream out = new ByteArrayOutputStream();
    private final ByteArrayOutputStream err = new ByteArrayOutputStream();

    private int run(Map<String, String> env, String... args) {
        return MbveApplication.run(args, env, path -> {
            throw new IllegalStateException("no file expected");
        }, new PrintStream(out, true, StandardCharsets.UTF_8), new PrintStream(err, true, StandardCharsets.UTF_8));
    }

    @Test
    void anUnknownCommandPrintsTheUsage() {
        for (String[] args : new String[][] {{}, {"render"}, {"storyboard"}, {"storyboard", "a.md", "--yaml"},
                {"storyboard", "--json"}, {"serve", "now"}}) {
            err.reset();
            assertThat(run(Map.of(), args)).as(String.join(" ", args)).isEqualTo(MbveApplication.USAGE);
            assertThat(err.toString(StandardCharsets.UTF_8)).startsWith(MbveApplication.USAGE_TEXT);
        }
    }

    @Test
    void aMissingSettingStopsBothCommandsWithTheConfigurationCode() {
        assertThat(run(Map.of(), "storyboard", "a.md")).isEqualTo(MbveApplication.CONFIG);
        assertThat(run(Map.of("MBVE_ANTHROPIC_API_KEY", "k"), "serve")).isEqualTo(MbveApplication.CONFIG);
        assertThat(err.toString(StandardCharsets.UTF_8)).contains("mbve: Required variable is missing: MBVE_DB_URL");
    }

    @Test
    void theStoryboardCommandReachesTheRealRefusalWithoutACall() {
        assertThat(run(Map.of("MBVE_ANTHROPIC_API_KEY", "k"), "storyboard", dir.resolve("missing.md").toString(),
                "--json")).isEqualTo(2);
        assertThat(out.toString(StandardCharsets.UTF_8)).contains("\"outcome\" : \"refused\"");
    }

    @Test
    void theStoryboardCommandWritesAStoryboardThroughTheClaudeClientAndNeverPrintsTheKey() throws Exception {
        Path note = dir.resolve("mcp.md");
        Files.writeString(note, "---\nvideo.revision: 1\nvideo.lang: en\n---\nMCP connects tools.\n");
        try (FakeClaude claude = new FakeClaude()) {
            int code = MbveApplication.storyboard(new Settings(claude.settings(), 20_000, null), note.toString(), true,
                    new PrintStream(out, true, StandardCharsets.UTF_8),
                    new PrintStream(err, true, StandardCharsets.UTF_8));
            assertThat(code).isZero();
            assertThat(claude.calls()).isEqualTo(1);
        }
        assertThat(out.toString(StandardCharsets.UTF_8)).contains("\"outcome\" : \"script_ready\"",
                "\"title\" : \"MCP\"").doesNotContain(FakeClaude.KEY);
    }
}
