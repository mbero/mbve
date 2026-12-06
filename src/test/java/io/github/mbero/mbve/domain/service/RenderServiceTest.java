package io.github.mbero.mbve.domain.service;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mbero.mbve.domain.model.Draft;
import io.github.mbero.mbve.domain.model.Render;
import io.github.mbero.mbve.domain.model.Rendered;
import io.github.mbero.mbve.domain.model.Storyboard;
import io.github.mbero.mbve.domain.model.Video;
import io.github.mbero.mbve.domain.port.out.RenderFailure;
import io.github.mbero.mbve.domain.port.out.RenderUnavailable;
import io.github.mbero.mbve.domain.port.out.SceneRenderer;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RenderServiceTest {

    private static final Path FOLDER = Path.of("work");

    /** A renderer that records its calls and fails on demand. */
    private static final class FakeRenderer implements SceneRenderer {
        RenderFailure checkFailure;
        RenderFailure renderFailure;
        final List<String> calls = new ArrayList<>();

        @Override
        public void check(boolean preview) {
            calls.add("check " + preview);
            if (checkFailure != null) {
                throw checkFailure;
            }
        }

        @Override
        public Rendered render(Storyboard storyboard, String crumb, Path folder, boolean preview) {
            calls.add("render " + storyboard.title() + " " + crumb + " " + preview);
            if (renderFailure != null) {
                throw renderFailure;
            }
            return new Rendered(folder.resolve("video.mp4"), List.of(), 12.5);
        }
    }

    private final FakeRenderer renderer = new FakeRenderer();
    private final List<String> draftCalls = new ArrayList<>();
    private Draft draft = new Draft("ai/mcp.md", Video.SCRIPT_READY, board(), null);
    private final RenderService service = new RenderService((note, text) -> {
        draftCalls.add(note);
        return draft;
    }, renderer);

    private static Storyboard board() {
        return new Storyboard(1, "en", "MCP", List.of(new Storyboard.Scene("quote", null, "Hello.", null, null, null,
                null, null, null, null, "Only facts.", null)));
    }

    private static Map<String, Object> tree(int scenes, int narration) {
        List<Object> list = new ArrayList<>();
        for (int i = 0; i < scenes; i++) {
            list.add(Map.of("type", "quote", "narration", "n".repeat(narration), "text", "Only facts."));
        }
        return Map.of("schemaVersion", 1, "lang", "en", "title", "MCP", "scenes", list);
    }

    @Test
    void aNoteGetsItsStoryboardAndIsRenderedWithItsPathInTheCrumb() {
        Render render = service.renderNote("vault/ai/mcp.md", "text", FOLDER, false);
        assertThat(render.outcome()).isEqualTo(Render.RENDERED);
        assertThat(render.files().seconds()).isEqualTo(12.5);
        assertThat(renderer.calls).containsExactly("check false", "render MCP ~/knowledge-hub/ai/mcp false");
    }

    @Test
    void aMissingProgramRefusesBeforeThePaidStoryboardCall() {
        renderer.checkFailure = new RenderUnavailable("ffmpeg is missing: not on the PATH");
        Render render = service.renderNote("ai/mcp.md", "text", FOLDER, false);
        assertThat(render.outcome()).isEqualTo(Render.REFUSED);
        assertThat(render.reason()).isEqualTo("ffmpeg is missing: not on the PATH");
        assertThat(draftCalls).isEmpty();
    }

    @Test
    void aRefusedOrFailedStoryboardIsNotRendered() {
        draft = new Draft("ai/mcp.md", Video.REFUSED, null, "the note has no text below its front matter");
        assertThat(service.renderNote("ai/mcp.md", "", FOLDER, true)).extracting(Render::outcome, Render::reason)
                .containsExactly(Render.REFUSED, "the note has no text below its front matter");
        draft = new Draft("ai/mcp.md", Video.FAILED, null, "the API is overloaded");
        assertThat(service.renderNote("ai/mcp.md", "x", FOLDER, true).outcome()).isEqualTo(Render.FAILED);
        assertThat(renderer.calls).containsExactly("check true", "check true");
    }

    @Test
    void aStoryboardFileIsValidatedWithoutAnyCall() {
        assertThat(service.renderStoryboard("mcp.json", tree(1, 10), FOLDER, false).outcome())
                .isEqualTo(Render.RENDERED);
        Render invalid = service.renderStoryboard("mcp.json", Map.of("schemaVersion", 2), FOLDER, false);
        assertThat(invalid.outcome()).isEqualTo(Render.REFUSED);
        assertThat(invalid.reason()).startsWith("invalid storyboard: ");
        assertThat(draftCalls).isEmpty();
        assertThat(renderer.calls).containsExactly("check false", "render MCP ~/knowledge-hub/mcp false");
    }

    @Test
    void aStoryboardFileUsesTheStandardLimitsWhenItIsLongerThanAShortVideo() {
        assertThat(RenderService.length(tree(4, 300))).isEqualTo(StoryboardValidator.SHORT);
        assertThat(RenderService.length(tree(5, 10))).isEqualTo(StoryboardValidator.STANDARD);
        assertThat(RenderService.length(tree(3, 401))).isEqualTo(StoryboardValidator.STANDARD);
        assertThat(RenderService.length(List.of())).isEqualTo(StoryboardValidator.SHORT);
        assertThat(service.renderStoryboard("long.json", tree(6, 100), FOLDER, false).outcome())
                .isEqualTo(Render.RENDERED);
    }

    @Test
    void aFailedRenderIsAFailureAndAProgramLostDuringTheRenderIsARefusal() {
        renderer.renderFailure = new RenderFailure("the renderer failed with exit code 1", null);
        assertThat(service.renderStoryboard("a.json", tree(1, 10), FOLDER, false).outcome()).isEqualTo(Render.FAILED);
        renderer.renderFailure = new RenderUnavailable("chromium is missing");
        assertThat(service.renderStoryboard("a.json", tree(1, 10), FOLDER, false).outcome())
                .isEqualTo(Render.REFUSED);
    }

    @Test
    void onlyAnApprovedVideoIsRendered() {
        Instant now = Instant.parse("2026-12-06T10:00:00Z");
        Video ready = new Video(7, "ai/mcp.md", 1, Video.SCRIPT_READY, "en", "short", "", board(), null, now, now);
        Render refused = service.renderApproved(ready, FOLDER);
        assertThat(refused.outcome()).isEqualTo(Render.REFUSED);
        assertThat(refused.reason()).contains("approved", "script_ready");
        assertThat(renderer.calls).isEmpty();
        Video approved = ready.with(Video.APPROVED, board(), null, now);
        assertThat(service.renderApproved(approved, FOLDER).outcome()).isEqualTo(Render.RENDERED);
        assertThat(renderer.calls).containsExactly("render MCP ~/knowledge-hub/ai/mcp false");
    }

    @Test
    void theCrumbKeepsTheFolderAndTheNameOfTheSource() {
        assertThat(RenderService.crumb("/home/me/vault/AI/MCP_VS_API_ENG.md")).isEqualTo("~/knowledge-hub/AI/MCP_VS_API_ENG");
        assertThat(RenderService.crumb("mcp.json")).isEqualTo("~/knowledge-hub/mcp");
        assertThat(RenderService.crumb("notes/README")).isEqualTo("~/knowledge-hub/notes/README");
    }
}
