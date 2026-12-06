package io.github.mbero.mbve.domain.service;

import io.github.mbero.mbve.domain.model.Draft;
import io.github.mbero.mbve.domain.model.Render;
import io.github.mbero.mbve.domain.model.Storyboard;
import io.github.mbero.mbve.domain.model.Video;
import io.github.mbero.mbve.domain.port.in.DraftUseCase;
import io.github.mbero.mbve.domain.port.in.RenderUseCase;
import io.github.mbero.mbve.domain.port.out.RenderFailure;
import io.github.mbero.mbve.domain.port.out.RenderUnavailable;
import io.github.mbero.mbve.domain.port.out.SceneRenderer;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * Renders a video from a note, from a storyboard file, or from a stored video. The renderer is checked before the
 * paid storyboard call, so a missing program never costs an API call. A stored video renders only when approved.
 */
public class RenderService implements RenderUseCase {

    private static final String CRUMB_ROOT = "~/knowledge-hub/";

    private final DraftUseCase drafts;
    private final SceneRenderer renderer;

    public RenderService(DraftUseCase drafts, SceneRenderer renderer) {
        this.drafts = drafts;
        this.renderer = renderer;
    }

    @Override
    public Render renderNote(String note, String noteText, Path folder, boolean preview) {
        String missing = missingProgram(preview);
        if (missing != null) {
            return Render.refused(note, missing);
        }
        Draft draft = drafts.draft(note, noteText);
        if (draft.storyboard() == null) {
            return Video.FAILED.equals(draft.outcome()) ? Render.failed(note, draft.reason())
                    : Render.refused(note, draft.reason());
        }
        return draw(note, draft.storyboard(), folder, preview);
    }

    @Override
    public Render renderStoryboard(String source, Object tree, Path folder, boolean preview) {
        StoryboardValidator.Result result = StoryboardValidator.validate(tree, null, length(tree));
        if (result.problem() != null) {
            return Render.refused(source, "invalid storyboard: " + result.problem());
        }
        String missing = missingProgram(preview);
        return missing != null ? Render.refused(source, missing) : draw(source, result.storyboard(), folder, preview);
    }

    /** Renders a stored video; rendering starts only after the owner approved its storyboard. */
    public Render renderApproved(Video video, Path folder) {
        if (!Video.APPROVED.equals(video.state())) {
            return Render.refused(video.note(), "rendering starts only for an approved video, not for one in the state "
                    + video.state());
        }
        return draw(video.note(), video.storyboard(), folder, false);
    }

    private String missingProgram(boolean preview) {
        try {
            renderer.check(preview);
            return null;
        } catch (RenderUnavailable unavailable) {
            return unavailable.getMessage();
        }
    }

    private Render draw(String source, Storyboard storyboard, Path folder, boolean preview) {
        try {
            return Render.rendered(source, renderer.render(storyboard, crumb(source), folder, preview));
        } catch (RenderUnavailable unavailable) {
            return Render.refused(source, unavailable.getMessage());
        } catch (RenderFailure failure) {
            return Render.failed(source, failure.getMessage());
        }
    }

    /** The limits of a file follow its size: more than 4 scenes or 1200 narration characters is a standard video. */
    static String length(Object tree) {
        if (tree instanceof Map<?, ?> root && root.get("scenes") instanceof List<?> scenes) {
            int narration = 0;
            for (Object scene : scenes) {
                if (scene instanceof Map<?, ?> fields && fields.get("narration") instanceof String text) {
                    narration += text.length();
                }
            }
            if (scenes.size() > 4 || narration > 1200) {
                return StoryboardValidator.STANDARD;
            }
        }
        return StoryboardValidator.SHORT;
    }

    /** The path line of each scene: the folder and the name of the note, without its extension. */
    static String crumb(String source) {
        Path path = Path.of(source).normalize();
        int count = path.getNameCount();
        Path tail = count >= 2 ? path.subpath(count - 2, count) : path.getFileName();
        String text = tail == null ? "" : tail.toString().replace('\\', '/');
        int dot = text.lastIndexOf('.');
        return CRUMB_ROOT + (dot > text.lastIndexOf('/') ? text.substring(0, dot) : text);
    }
}
