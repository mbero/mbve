package io.github.mbero.mbve.adapter.out.external;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.mbero.mbve.domain.model.Rendered;
import io.github.mbero.mbve.domain.model.Storyboard;
import io.github.mbero.mbve.domain.port.out.RenderFailure;
import io.github.mbero.mbve.domain.port.out.RenderUnavailable;
import io.github.mbero.mbve.domain.port.out.SceneRenderer;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Renders a storyboard with the Node program {@code render.mjs} (Playwright, Chromium, ffmpeg). The scene template
 * is copied from the classpath into the work folder, and Chromium gets its home and temporary folders there too,
 * because the container root is read-only and {@code /tmp} may forbid running code. Node keeps its own home, where
 * Playwright finds the browser it installed.
 */
public class NodeSceneRenderer implements SceneRenderer {

    static final String PROGRAM = "render.mjs";
    static final String TEMPLATE = "template/mbs-video/";
    static final int MISSING = 3;
    private static final Duration CHECK_BUDGET = Duration.ofSeconds(60);
    private static final int ERROR_LINES = 5;

    private final String node;
    private final Path rendererDirectory;
    private final Duration budget;
    private final List<String> secrets;
    private final ProgramRunner runner = new ProgramRunner();
    private final ObjectMapper json = new ObjectMapper();

    /**
     * Creates a renderer for one program folder.
     *
     * @param node the Node command, {@code node} on the PATH
     * @param rendererDirectory the folder with {@code render.mjs} and its installed dependency
     * @param secrets the values to mask in the program output
     */
    public NodeSceneRenderer(String node, Path rendererDirectory, Duration budget, List<String> secrets) {
        this.node = node;
        this.rendererDirectory = rendererDirectory.toAbsolutePath();
        this.budget = budget;
        this.secrets = List.copyOf(secrets);
    }

    @Override
    public void check(boolean preview) {
        Path program = rendererDirectory.resolve(PROGRAM);
        if (!Files.isRegularFile(program)) {
            throw new RenderUnavailable("The renderer program is missing: " + program + " (set MBVE_RENDERER_DIR)");
        }
        List<String> command = new ArrayList<>(List.of(node, program.toString(), "--check"));
        if (preview) {
            command.add("--preview");
        }
        finished(run(command, CHECK_BUDGET, Map.of()));
    }

    @Override
    public Rendered render(Storyboard storyboard, String crumb, Path folder, boolean preview) {
        check(preview);
        Path work = folder.toAbsolutePath();
        Path template = work.resolve("template");
        Path out = work.resolve("out");
        Path input = work.resolve("input.json");
        try {
            copyTemplate(template);
            Files.createDirectories(out);
            Files.createDirectories(work.resolve("home"));
            Files.createDirectories(work.resolve("tmp"));
            Map<String, Object> request = new LinkedHashMap<>();
            request.put("storyboard", storyboard);
            request.put("crumb", crumb);
            json.writeValue(input.toFile(), request);
        } catch (IOException failure) {
            throw new RenderFailure("The render folder cannot be prepared: " + work, failure);
        }
        List<String> command = new ArrayList<>(List.of(node, rendererDirectory.resolve(PROGRAM).toString(),
                "--input", input.toString(), "--template", template.toString(), "--out", out.toString(), "--home",
                work.resolve("home").toString()));
        if (preview) {
            command.add("--preview");
        }
        Map<String, String> places = Map.of("TMPDIR", work.resolve("tmp").toString());
        return files(out, finished(run(command, budget, places)), preview);
    }

    private ProgramRunner.Result run(List<String> command, Duration limit, Map<String, String> environment) {
        try {
            return runner.run(command, rendererDirectory, limit, environment, secrets);
        } catch (ProgramRunner.NotStarted notStarted) {
            throw new RenderUnavailable("Node is missing: " + notStarted.getMessage());
        } catch (ProgramRunner.Failure failure) {
            throw new RenderFailure("The renderer failed: " + failure.getMessage(), failure);
        }
    }

    /** Returns the last output line of a successful run; exit code 3 names a missing program. */
    private JsonNode finished(ProgramRunner.Result result) {
        if (result.exit() == MISSING) {
            JsonNode answer = lastLine(result.out());
            throw new RenderUnavailable(answer.path("missing").asText("a program") + " is missing: "
                    + answer.path("detail").asText(""));
        }
        if (result.exit() != 0) {
            throw new RenderFailure("The renderer failed with exit code " + result.exit() + ": " + tail(result.err()),
                    null);
        }
        return lastLine(result.out());
    }

    private Rendered files(Path out, JsonNode answer, boolean preview) {
        List<Path> previews = new ArrayList<>();
        answer.path("previews").forEach(name -> previews.add(inside(out, name.asText())));
        Path video = preview ? null : inside(out, answer.path("video").asText(""));
        if (video != null && !Files.isRegularFile(video)) {
            throw new RenderFailure("The renderer wrote no video: " + video, null);
        }
        return new Rendered(video, previews, answer.path("seconds").asDouble());
    }

    /** A file name from the program output, resolved in the output folder and never outside it. */
    private static Path inside(Path out, String name) {
        Path file = out.resolve(name).normalize();
        if (name.isEmpty() || !file.getParent().equals(out.normalize())) {
            throw new RenderFailure("The renderer named a file outside its output folder: " + name, null);
        }
        return file;
    }

    private JsonNode lastLine(String out) {
        String[] lines = out.strip().split("\n");
        try {
            return json.readTree(lines[lines.length - 1]);
        } catch (JsonProcessingException failure) {
            throw new RenderFailure("The renderer gave no result line: " + tail(out), failure);
        }
    }

    private static String tail(String text) {
        List<String> lines = text.strip().lines().toList();
        return String.join(" | ", lines.subList(Math.max(0, lines.size() - ERROR_LINES), lines.size()));
    }

    /** Copies the files that the template manifest lists. */
    private static void copyTemplate(Path target) throws IOException {
        ClassLoader loader = NodeSceneRenderer.class.getClassLoader();
        List<String> names;
        try (InputStream manifest = loader.getResourceAsStream(TEMPLATE + "files.txt")) {
            if (manifest == null) {
                throw new IOException("The scene template is not on the classpath: " + TEMPLATE);
            }
            names = new String(manifest.readAllBytes(), StandardCharsets.UTF_8).lines()
                    .filter(line -> !line.isBlank()).toList();
        }
        for (String name : names) {
            Path file = target.resolve(name);
            Files.createDirectories(file.getParent());
            try (InputStream content = loader.getResourceAsStream(TEMPLATE + name)) {
                if (content == null) {
                    throw new IOException("The scene template lacks " + name);
                }
                Files.copy(content, file);
            }
        }
    }
}
