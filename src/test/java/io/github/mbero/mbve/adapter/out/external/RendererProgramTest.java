package io.github.mbero.mbve.adapter.out.external;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.mbero.mbve.domain.model.Rendered;
import io.github.mbero.mbve.domain.model.Storyboard;
import io.github.mbero.mbve.domain.port.out.RenderFailure;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Renders the sample storyboard with the real program, template, fonts and Chromium. It runs where
 * {@code renderer/node_modules} and the Playwright Chromium exist (CI installs them); elsewhere it is skipped.
 */
class RendererProgramTest {

    private static final Path RENDERER = Path.of("renderer");
    private static boolean previewReady;
    private static boolean videoReady;

    @TempDir
    Path folder;

    @BeforeAll
    static void programs() {
        previewReady = ready(true);
        videoReady = ready(false);
    }

    private static boolean ready(boolean preview) {
        if (!Files.isDirectory(RENDERER.resolve("node_modules"))) {
            return false;
        }
        try {
            new NodeSceneRenderer("node", RENDERER, Duration.ofMinutes(1), List.of()).check(preview);
            return true;
        } catch (RenderFailure missing) {
            return false;
        }
    }

    private static Storyboard sample() throws Exception {
        return new ObjectMapper().readValue(RendererProgramTest.class.getResource("/video/sample-storyboard.json"),
                Storyboard.class);
    }

    @Test
    void everySceneTypeIsDrawnWithTheBrandFonts() throws Exception {
        assumeTrue(previewReady, "Node, the renderer dependency or Chromium is missing");
        Rendered rendered = new NodeSceneRenderer("node", RENDERER, Duration.ofMinutes(5), List.of())
                .render(sample(), "~/knowledge-hub/ai/mcp-vs-api", folder, true);
        assertThat(rendered.previews()).hasSize(5).allSatisfy(still -> assertThat(Files.size(still)).isGreaterThan(20_000));
        assertThat(rendered.seconds()).isBetween(30.0, 90.0);
    }

    @Test
    void aTemplateWhoseFontsDoNotLoadIsRefused() throws Exception {
        assumeTrue(previewReady, "Node, the renderer dependency or Chromium is missing");
        new NodeSceneRenderer("node", RENDERER, Duration.ofMinutes(5), List.of()).render(sample(), "", folder, true);
        // The first render copied the template; now its fonts go missing, as on a machine without them.
        Path template = folder.resolve("template");
        try (var fonts = Files.list(template.resolve("fonts"))) {
            for (Path font : fonts.filter(f -> f.toString().endsWith(".woff2")).toList()) {
                Files.delete(font);
            }
        }
        Path input = Files.writeString(folder.resolve("fallback.json"), new ObjectMapper().writeValueAsString(
                Map.of("storyboard", sample(), "crumb", "")));
        ProgramRunner.Result result = new ProgramRunner().run(List.of("node", NodeSceneRenderer.PROGRAM, "--input",
                input.toAbsolutePath().toString(), "--template", template.toAbsolutePath().toString(), "--out",
                folder.resolve("fallback").toAbsolutePath().toString(), "--preview"), RENDERER, Duration.ofMinutes(5),
                Map.of(), List.of());
        assertThat(result.exit()).isEqualTo(1);
        assertThat(result.err()).contains("a brand font did not load");
    }

    @Test
    void theFullRenderJoinsTheScenesIntoOneVideo() throws Exception {
        assumeTrue(videoReady, "ffmpeg, Node, the renderer dependency or Chromium is missing");
        Rendered rendered = new NodeSceneRenderer("node", RENDERER, Duration.ofMinutes(15), List.of())
                .render(sample(), "~/knowledge-hub/ai/mcp-vs-api", folder, false);
        assertThat(rendered.video()).isRegularFile();
        assertThat(Files.size(rendered.video())).isGreaterThan(200_000);
    }
}
