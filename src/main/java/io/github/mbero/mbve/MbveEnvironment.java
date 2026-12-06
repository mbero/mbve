package io.github.mbero.mbve;

import io.github.mbero.mbve.infrastructure.config.Settings;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * Turns the {@code MBVE_*} variables into validated settings. Only the listed names are read. A secret comes from
 * {@code NAME} or from the file named by {@code NAME_FILE}, never both. A refusal names the variable, never a value.
 */
final class MbveEnvironment {

    /** The Claude API address; only a test replaces it, no variable does. */
    static final String CLAUDE_URL = "https://api.anthropic.com";
    static final String DEFAULT_MODEL = "claude-sonnet-5-5";
    static final String DEFAULT_QUEUE = "mb2e.video.snapshots";
    static final String DEFAULT_WORKSPACE = "/var/lib/mbve";
    static final String DEFAULT_RENDERER_DIR = "/opt/mbve/renderer";

    private static final Pattern MODEL = Pattern.compile("^[a-z0-9][a-z0-9.-]{0,63}$");
    private static final Pattern DB_URL =
            Pattern.compile("^jdbc:postgresql://(\\[[0-9A-Fa-f:]+]|[A-Za-z0-9.-]+)(:[0-9]{1,5})?/[A-Za-z0-9_-]{1,63}$");
    private static final Pattern DB_NAME = Pattern.compile("^[a-z_][a-z0-9_]{0,62}$");
    private static final Pattern BROKER_URL = Pattern.compile("^tcp://(\\[[0-9A-Fa-f:]+]|[A-Za-z0-9.-]+):[0-9]{1,5}$");
    private static final Pattern QUEUE = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9._-]{0,99}$");

    /** A variable is missing or wrong; the message is safe to print. */
    static final class Refused extends RuntimeException {

        Refused(String message) {
            super(message);
        }
    }

    private final Map<String, String> environment;
    private final Function<Path, String> fileReader;

    private MbveEnvironment(Map<String, String> environment, Function<Path, String> fileReader) {
        this.environment = environment;
        this.fileReader = fileReader;
    }

    /** The settings of {@code mbve storyboard}: the Claude API and the note limit only. */
    static Settings cli(Map<String, String> environment, Function<Path, String> fileReader) {
        MbveEnvironment reader = new MbveEnvironment(environment, fileReader);
        return new Settings(reader.claude(), reader.maxNoteCharacters(), null);
    }

    /** The settings of the renderer: its folder and the time budget of one render in minutes. */
    static Settings.Render render(Map<String, String> environment, Function<Path, String> fileReader) {
        MbveEnvironment reader = new MbveEnvironment(environment, fileReader);
        return new Settings.Render(Path.of(reader.absolute("MBVE_RENDERER_DIR", DEFAULT_RENDERER_DIR)),
                Duration.ofMinutes(reader.number("MBVE_RENDER_BUDGET_MINUTES", 15, 1, 120)));
    }

    /** The settings of {@code mbve serve}: the CLI settings plus the database, the broker and the files. */
    static Settings server(Map<String, String> environment, Function<Path, String> fileReader) {
        MbveEnvironment reader = new MbveEnvironment(environment, fileReader);
        Settings.Claude claude = reader.claude();
        int maxNoteCharacters = reader.maxNoteCharacters();
        return new Settings(claude, maxNoteCharacters, new Settings.Server(reader.database(), reader.broker(),
                Path.of(reader.absolute("MBVE_WORKSPACE", DEFAULT_WORKSPACE)),
                (int) reader.number("MBVE_KEEP_FILES", 20, 1, 1000)));
    }

    private Settings.Claude claude() {
        String key = secret("MBVE_ANTHROPIC_API_KEY", true);
        String model = optional("MBVE_CLAUDE_MODEL", DEFAULT_MODEL);
        if (!MODEL.matcher(model).matches()) {
            throw new Refused("MBVE_CLAUDE_MODEL must be a model id such as " + DEFAULT_MODEL + ".");
        }
        return new Settings.Claude(key, CLAUDE_URL, model, number("MBVE_CLAUDE_MAX_OUTPUT_TOKENS", 8000, 1000, 64_000),
                Duration.ofSeconds(number("MBVE_CLAUDE_TIMEOUT_SECONDS", 120, 10, 600)));
    }

    private int maxNoteCharacters() {
        return (int) number("MBVE_MAX_NOTE_CHARACTERS", 60_000, 100, 200_000);
    }

    private Settings.Database database() {
        String url = required("MBVE_DB_URL");
        if (!DB_URL.matcher(url).matches()) {
            throw new Refused("MBVE_DB_URL must be jdbc:postgresql://<host>[:<port>]/<database> with no parameters.");
        }
        String user = name("MBVE_DB_USER", required("MBVE_DB_USER"), "role");
        String password = secret("MBVE_DB_PASSWORD", true);
        return new Settings.Database(url, user, password, name("MBVE_DB_SCHEMA", optional("MBVE_DB_SCHEMA", "mbve"),
                "schema"));
    }

    private Settings.Broker broker() {
        String url = required("MBVE_BROKER_URL");
        if (!BROKER_URL.matcher(url).matches()) {
            throw new Refused("MBVE_BROKER_URL must be tcp://<host>:<port>.");
        }
        String user = raw("MBVE_BROKER_USER");
        String password = secret("MBVE_BROKER_PASSWORD", false);
        if ((user == null) != (password == null)) {
            throw new Refused("Set both MBVE_BROKER_USER and MBVE_BROKER_PASSWORD, or neither.");
        }
        String queue = optional("MBVE_QUEUE", DEFAULT_QUEUE);
        if (!QUEUE.matcher(queue).matches()) {
            throw new Refused("MBVE_QUEUE must be a queue name of letters, digits, '.', '_' and '-'.");
        }
        return new Settings.Broker(url, user, password, queue);
    }

    private static String name(String variable, String value, String what) {
        if (!DB_NAME.matcher(value).matches()) {
            throw new Refused(variable + " must be a lower-case PostgreSQL " + what + " name.");
        }
        return value;
    }

    private String raw(String name) {
        String value = environment.get(name);
        return value == null || value.isBlank() ? null : value.strip();
    }

    private String optional(String name, String fallback) {
        String value = raw(name);
        return value == null ? fallback : value;
    }

    private String required(String name) {
        String value = raw(name);
        if (value == null) {
            throw new Refused("Required variable is missing: " + name);
        }
        return value;
    }

    private String secret(String name, boolean required) {
        String direct = raw(name);
        String file = raw(name + "_FILE");
        if (direct != null && file != null) {
            throw new Refused("Set only one of " + name + " and " + name + "_FILE.");
        }
        if (file != null) {
            String content;
            try {
                content = fileReader.apply(Path.of(file));
            } catch (RuntimeException failure) {
                throw new Refused(name + "_FILE cannot be read.");
            }
            direct = content == null || content.isBlank() ? null : content.strip();
            if (direct == null) {
                throw new Refused(name + "_FILE is empty.");
            }
        }
        if (direct == null && required) {
            throw new Refused("Required variable is missing: " + name + " (or " + name + "_FILE)");
        }
        return direct;
    }

    private long number(String name, long fallback, long min, long max) {
        String value = raw(name);
        if (value == null) {
            return fallback;
        }
        try {
            long parsed = Long.parseLong(value);
            if (parsed >= min && parsed <= max) {
                return parsed;
            }
        } catch (NumberFormatException notANumber) {
            // refused below with the allowed range
        }
        throw new Refused(name + " must be a whole number from " + min + " to " + max + ".");
    }

    private String absolute(String name, String fallback) {
        String value = optional(name, fallback);
        if (!value.startsWith("/") || value.contains("\0") || Path.of(value).getParent() == null) {
            throw new Refused(name + " must be an absolute path below the file-system root.");
        }
        return value;
    }
}
