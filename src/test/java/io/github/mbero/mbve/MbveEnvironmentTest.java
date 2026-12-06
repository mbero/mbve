package io.github.mbero.mbve;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.mbero.mbve.infrastructure.config.Settings;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

class MbveEnvironmentTest {

    private static final String KEY = "sk-ant-never-printed";
    private static final Function<Path, String> NO_FILES = path -> {
        throw new IllegalStateException("no file expected");
    };

    private static Map<String, String> server() {
        Map<String, String> env = new HashMap<>();
        env.put("MBVE_ANTHROPIC_API_KEY", KEY);
        env.put("MBVE_DB_URL", "jdbc:postgresql://postgres:5432/apps");
        env.put("MBVE_DB_USER", "mbve");
        env.put("MBVE_DB_PASSWORD", "db-secret");
        env.put("MBVE_BROKER_URL", "tcp://artemis:61616");
        return env;
    }

    private static void refused(Map<String, String> env, String expected) {
        assertThatThrownBy(() -> MbveEnvironment.server(env, NO_FILES)).isInstanceOf(MbveEnvironment.Refused.class)
                .hasMessageContaining(expected).hasMessageNotContaining(KEY).hasMessageNotContaining("db-secret");
    }

    @Test
    void theRendererSettingsHaveTheirDefaultsAndRefuseAWrongValue() {
        Settings.Render render = MbveEnvironment.render(Map.of(), NO_FILES);
        assertThat(render.rendererDirectory()).isEqualTo(Path.of("/opt/mbve/renderer"));
        assertThat(render.budget()).isEqualTo(Duration.ofMinutes(15));
        render = MbveEnvironment.render(Map.of("MBVE_RENDERER_DIR", "/srv/renderer", "MBVE_RENDER_BUDGET_MINUTES",
                "40"), NO_FILES);
        assertThat(render).isEqualTo(new Settings.Render(Path.of("/srv/renderer"), Duration.ofMinutes(40)));
        assertThatThrownBy(() -> MbveEnvironment.render(Map.of("MBVE_RENDERER_DIR", "renderer"), NO_FILES))
                .hasMessageContaining("MBVE_RENDERER_DIR must be an absolute path");
        assertThatThrownBy(() -> MbveEnvironment.render(Map.of("MBVE_RENDER_BUDGET_MINUTES", "121"), NO_FILES))
                .hasMessageContaining("MBVE_RENDER_BUDGET_MINUTES must be a whole number from 1 to 120");
    }

    @Test
    void theServerSettingsHaveTheirDefaultsAndNoTextFormShowsASecret() {
        Settings settings = MbveEnvironment.server(server(), NO_FILES);
        assertThat(settings.claude().model()).isEqualTo("claude-sonnet-5-5");
        assertThat(settings.claude().baseUrl()).isEqualTo("https://api.anthropic.com");
        assertThat(settings.claude().maxOutputTokens()).isEqualTo(8000);
        assertThat(settings.claude().timeout()).isEqualTo(Duration.ofSeconds(120));
        assertThat(settings.maxNoteCharacters()).isEqualTo(60_000);
        assertThat(settings.server().database().schema()).isEqualTo("mbve");
        assertThat(settings.server().broker().queue()).isEqualTo("mb2e.video.snapshots");
        assertThat(settings.server().broker().user()).isNull();
        assertThat(settings.server().workspace()).isEqualTo(Path.of("/var/lib/mbve"));
        assertThat(settings.server().keepFiles()).isEqualTo(20);
        assertThat(settings.toString()).doesNotContain(KEY, "db-secret").contains("***");
    }

    @Test
    void theCliNeedsOnlyTheKeyAndReadsItFromAFile() {
        Map<String, String> env = Map.of("MBVE_ANTHROPIC_API_KEY_FILE", "/run/secrets/key",
                "MBVE_CLAUDE_MODEL", "claude-opus-5-5", "MBVE_MAX_NOTE_CHARACTERS", "500");
        Settings settings = MbveEnvironment.cli(env, path -> KEY + "\n");
        assertThat(settings.claude().apiKey()).isEqualTo(KEY);
        assertThat(settings.claude().model()).isEqualTo("claude-opus-5-5");
        assertThat(settings.maxNoteCharacters()).isEqualTo(500);
        assertThat(settings.server()).isNull();
        assertThatThrownBy(() -> MbveEnvironment.cli(Map.of(), NO_FILES))
                .hasMessage("Required variable is missing: MBVE_ANTHROPIC_API_KEY (or MBVE_ANTHROPIC_API_KEY_FILE)");
        assertThatThrownBy(() -> MbveEnvironment.cli(env, path -> {
            throw new IllegalStateException(KEY);
        })).hasMessage("MBVE_ANTHROPIC_API_KEY_FILE cannot be read.");
        assertThatThrownBy(() -> MbveEnvironment.cli(env, path -> " \n"))
                .hasMessage("MBVE_ANTHROPIC_API_KEY_FILE is empty.");
    }

    @Test
    void eachRequiredServerVariableIsNamedWhenItIsMissing() {
        for (String name : new String[] {"MBVE_DB_URL", "MBVE_DB_USER", "MBVE_DB_PASSWORD", "MBVE_BROKER_URL"}) {
            Map<String, String> env = server();
            env.remove(name);
            refused(env, name);
        }
        Map<String, String> both = server();
        both.put("MBVE_DB_PASSWORD_FILE", "/run/secrets/db");
        refused(both, "Set only one of MBVE_DB_PASSWORD and MBVE_DB_PASSWORD_FILE.");
    }

    @Test
    void wrongValuesAreRefusedWithoutPrintingThem() {
        String[][] cases = {
            {"MBVE_DB_URL", "jdbc:postgresql://db/apps?password=db-secret"},
            {"MBVE_DB_USER", "Mbve; DROP"},
            {"MBVE_DB_SCHEMA", "Public"},
            {"MBVE_BROKER_URL", "tcp://user:db-secret@artemis:61616"},
            {"MBVE_QUEUE", "../queue"},
            {"MBVE_CLAUDE_MODEL", "Claude Sonnet"},
            {"MBVE_CLAUDE_MAX_OUTPUT_TOKENS", "999"},
            {"MBVE_CLAUDE_TIMEOUT_SECONDS", "ten"},
            {"MBVE_KEEP_FILES", "0"},
            {"MBVE_WORKSPACE", "relative/path"},
            {"MBVE_WORKSPACE", "/"},
        };
        for (String[] wrong : cases) {
            Map<String, String> env = server();
            env.put(wrong[0], wrong[1]);
            refused(env, wrong[0]);
        }
    }

    @Test
    void theBrokerLoginNeedsBothValues() {
        Map<String, String> env = server();
        env.put("MBVE_BROKER_USER", "mbve");
        refused(env, "Set both MBVE_BROKER_USER and MBVE_BROKER_PASSWORD, or neither.");
        env.put("MBVE_BROKER_PASSWORD", "broker-secret");
        env.put("MBVE_QUEUE", "videos.in");
        env.put("MBVE_WORKSPACE", "/data/mbve");
        Settings settings = MbveEnvironment.server(env, NO_FILES);
        assertThat(settings.server().broker().password()).isEqualTo("broker-secret");
        assertThat(settings.server().broker().queue()).isEqualTo("videos.in");
        assertThat(settings.server().workspace()).isEqualTo(Path.of("/data/mbve"));
        assertThat(settings.server().broker().toString()).doesNotContain("broker-secret");
    }
}
