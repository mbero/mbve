package io.github.mbero.mbve;

import io.github.mbero.mbve.adapter.in.cli.RenderCommand;
import io.github.mbero.mbve.adapter.in.cli.StoryboardCommand;
import io.github.mbero.mbve.adapter.out.external.NodeSceneRenderer;
import io.github.mbero.mbve.domain.port.in.DraftUseCase;
import io.github.mbero.mbve.domain.service.DraftService;
import io.github.mbero.mbve.domain.service.RenderService;
import io.github.mbero.mbve.infrastructure.config.ServerConfig;
import io.github.mbero.mbve.infrastructure.config.Settings;
import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import org.springframework.boot.Banner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * Starts mbve, the service that turns published notes into short narrated videos: {@code mbve serve} takes the
 * snapshots of mb2e from the broker, {@code mbve storyboard <note.md> [--json]} writes one storyboard locally,
 * {@code mbve render <note.md|storyboard.json>} renders one silent video locally.
 */
@SpringBootApplication
public class MbveApplication {

    static final int USAGE = 64;
    static final int CONFIG = 78;
    static final String USAGE_TEXT = "usage: mbve serve | mbve storyboard <note.md> [--json]"
            + " | mbve render <note.md|storyboard.json> [--out <video.mp4>] [--preview]";
    /** Spring Boot must not build its own broker client; the server configuration owns it. */
    private static final String EXCLUDE =
            "org.springframework.boot.autoconfigure.jms.artemis.ArtemisAutoConfiguration";
    private static final Function<Path, String> FILES = path -> {
        try {
            return Files.readString(path, StandardCharsets.UTF_8);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    };

    /** The draft step of a storyboard file, which never writes a storyboard. */
    private static final DraftUseCase NO_DRAFTS = (note, text) -> {
        throw new IllegalStateException("A storyboard file needs no storyboard call");
    };

    public static void main(String[] args) {
        int code = run(args, System.getenv(), FILES, System.out, System.err);
        if (code >= 0) {
            System.exit(code);
        }
    }

    /** Runs one command; a negative result means that the server runs on and the process must not exit. */
    static int run(String[] args, Map<String, String> environment, Function<Path, String> files, PrintStream out,
            PrintStream err) {
        List<String> words = List.of(args);
        try {
            if (words.equals(List.of("serve"))) {
                serve(MbveEnvironment.server(environment, files));
                return -1;
            }
            if (words.size() >= 2 && words.size() <= 3 && words.get(0).equals("storyboard")
                    && (words.size() == 2 || words.get(2).equals("--json")) && !words.get(1).startsWith("-")) {
                return storyboard(MbveEnvironment.cli(environment, files), words.get(1), words.size() == 3, out, err);
            }
            if (words.size() >= 2 && words.get(0).equals("render") && !words.get(1).startsWith("-")) {
                Integer code = render(words, environment, files, out, err);
                if (code != null) {
                    return code;
                }
            }
        } catch (MbveEnvironment.Refused refused) {
            err.println("mbve: " + refused.getMessage());
            return CONFIG;
        }
        err.println(USAGE_TEXT);
        return USAGE;
    }

    static int storyboard(Settings settings, String note, boolean json, PrintStream out, PrintStream err) {
        return new StoryboardCommand(drafts(settings), out, err).run(note, json);
    }

    /** Runs {@code render} when its options are valid; null means a usage error. */
    private static Integer render(List<String> words, Map<String, String> environment, Function<Path, String> files,
            PrintStream out, PrintStream err) {
        String target = null;
        boolean preview = false;
        for (int i = 2; i < words.size(); i++) {
            if (words.get(i).equals("--preview") && !preview) {
                preview = true;
            } else if (words.get(i).equals("--out") && target == null && i + 1 < words.size()) {
                target = words.get(++i);
            } else {
                return null;
            }
        }
        String source = words.get(1);
        // A storyboard file needs no API key; only a note asks Claude for its storyboard.
        Settings cli = source.toLowerCase(Locale.ROOT).endsWith(".md") ? MbveEnvironment.cli(environment, files) : null;
        DraftUseCase drafts = cli == null ? NO_DRAFTS : drafts(cli);
        Settings.Render settings = MbveEnvironment.render(environment, files);
        NodeSceneRenderer renderer = new NodeSceneRenderer("node", settings.rendererDirectory(), settings.budget(),
                cli == null ? List.of() : List.of(cli.claude().apiKey()));
        return new RenderCommand(new RenderService(drafts, renderer), out, err).run(source, target, preview);
    }

    private static DraftService drafts(Settings settings) {
        return new DraftService(ServerConfig.writer(settings.claude()), settings.maxNoteCharacters());
    }

    /** Starts the server mode with settings that are already validated. */
    static ConfigurableApplicationContext serve(Settings settings) {
        SpringApplication application = new SpringApplication(MbveApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.setBannerMode(Banner.Mode.OFF);
        application.setDefaultProperties(Map.of("spring.autoconfigure.exclude", EXCLUDE));
        application.addInitializers(context -> context.getBeanFactory().registerSingleton("settings", settings));
        return application.run();
    }
}
