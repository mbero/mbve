package io.github.mbero.mbve.domain.service;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mbero.mbve.domain.model.Storyboard;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class StoryboardValidatorTest {

    private static Map<String, Object> scene(String type, Object... fields) {
        Map<String, Object> scene = new HashMap<>();
        scene.put("type", type);
        scene.put("narration", "Narration of " + type + ".");
        for (int i = 0; i < fields.length; i += 2) {
            scene.put((String) fields[i], fields[i + 1]);
        }
        return scene;
    }

    private static Map<String, Object> board(Object... scenes) {
        Map<String, Object> root = new HashMap<>();
        root.put("schemaVersion", 1);
        root.put("lang", "en");
        root.put("title", "MCP or API");
        root.put("scenes", new ArrayList<>(List.of(scenes)));
        return root;
    }

    private static String problem(Object tree) {
        return StoryboardValidator.validate(tree, "", "short").problem();
    }

    @Test
    void aHighlightMustBeAPartOfTheHeading() {
        Storyboard storyboard = StoryboardValidator.validate(board(scene("quote", "text", "x", "heading",
                "MCP: the model asks", "highlight", " asks ")), "", "short").storyboard();
        assertThat(storyboard.scenes().getFirst().highlight()).isEqualTo("asks");
        assertThat(problem(board(scene("quote", "text", "x", "heading", "MCP", "highlight", "API"))))
                .isEqualTo("scene 1 (quote): highlight must be a part of the heading");
        assertThat(problem(board(scene("quote", "text", "x", "highlight", "API"))))
                .isEqualTo("scene 1 (quote): highlight must be a part of the heading");
        assertThat(problem(board(scene("quote", "text", "x", "heading", "h".repeat(60), "highlight", "h".repeat(41)))))
                .contains("highlight must have 1 to 40 characters");
    }

    @Test
    void everySceneTypeOfTheCatalogIsReadWithItsOwnFields() {
        Map<String, Object> tree = board(
                scene("terminal", "heading", "  Shell  ", "lines", List.of("$ mcp list", "tools: 3")),
                scene("flow", "steps", List.of("Client", "Server", "Tool")),
                scene("tool-call", "tool", "search", "request", "{\"q\":\"x\"}", "response", "3 hits"),
                scene("compare-table", "columns", List.of("MCP", "API"), "rows", List.of(List.of("tools", "endpoints"))));
        StoryboardValidator.Result result = StoryboardValidator.validate(tree, "en", "short");
        assertThat(result.problem()).isNull();
        Storyboard storyboard = result.storyboard();
        assertThat(storyboard.schemaVersion()).isEqualTo(1);
        assertThat(storyboard.title()).isEqualTo("MCP or API");
        assertThat(storyboard.scenes()).extracting(Storyboard.Scene::type)
                .containsExactly("terminal", "flow", "tool-call", "compare-table");
        assertThat(storyboard.scenes().get(0).heading()).isEqualTo("Shell");
        assertThat(storyboard.scenes().get(0).lines()).containsExactly("$ mcp list", "tools: 3");
        assertThat(storyboard.scenes().get(0).steps()).isNull();
        assertThat(storyboard.scenes().get(2).response()).isEqualTo("3 hits");
        assertThat(storyboard.scenes().get(3).rows()).containsExactly(List.of("tools", "endpoints"));

        Storyboard quote = StoryboardValidator.validate(board(scene("quote", "text", "Less is more.")), "", "")
                .storyboard();
        assertThat(quote.scenes().get(0).text()).isEqualTo("Less is more.");
        assertThat(quote.scenes().get(0).source()).isNull();
    }

    @Test
    void aTypeOutsideTheCatalogOrAFieldOfAnotherTypeIsRefused() {
        assertThat(problem(board(scene("html", "text", "<b>x</b>"))))
                .isEqualTo("scene 1: type must be one of terminal, flow, tool-call, compare-table, quote");
        assertThat(problem(board(scene("quote", "text", "x", "lines", List.of("y")))))
                .isEqualTo("scene 1 (quote): the field 'lines' is not allowed");
        Map<String, Object> extra = board(scene("quote", "text", "x"));
        extra.put("html", "<script>");
        assertThat(problem(extra)).isEqualTo("the storyboard: the field 'html' is not allowed");
    }

    @Test
    void theRootNeedsTheSchemaVersionTheRequestedLanguageAndATitle() {
        assertThat(problem("text")).isEqualTo("the storyboard must be a JSON object");
        Map<String, Object> version = board(scene("quote", "text", "x"));
        version.put("schemaVersion", 2);
        assertThat(problem(version)).isEqualTo("schemaVersion must be 1");
        assertThat(StoryboardValidator.validate(board(scene("quote", "text", "x")), "pl", "short").problem())
                .isEqualTo("lang must be 'pl', not 'en'");
        Map<String, Object> title = board(scene("quote", "text", "x"));
        title.put("title", "  ");
        assertThat(problem(title)).isEqualTo("the storyboard: title must have 1 to 100 characters, not 0");
        Map<String, Object> scenes = board();
        scenes.put("scenes", "none");
        assertThat(problem(scenes)).isEqualTo("scenes must be a list");
    }

    @Test
    void theLengthLimitsTheSceneCountAndTheNarration() {
        Object[] five = new Object[5];
        for (int i = 0; i < 5; i++) {
            five[i] = scene("quote", "text", "q" + i);
        }
        assertThat(problem(board(five))).isEqualTo("scenes must have 1 to 4 items, not 5");
        assertThat(StoryboardValidator.validate(board(five), "", "standard").problem()).isNull();
        assertThat(StoryboardValidator.validate(board(scene("quote", "text", "x")), "", "standard").problem())
                .isEqualTo("scenes must have 3 to 12 items, not 1");

        Map<String, Object> a = scene("quote", "text", "x", "narration", "n".repeat(600));
        Map<String, Object> b = scene("quote", "text", "y", "narration", "n".repeat(601));
        assertThat(problem(board(b))).isEqualTo("scene 1 (quote): narration must have 1 to 600 characters, not 601");
        assertThat(problem(board(a, a, a)))
                .isEqualTo("the narration of all scenes has 1800 characters, more than 1200");
    }

    @Test
    void theFieldsOfEachTypeHaveTheirCountsAndLengths() {
        assertThat(problem(board(scene("flow", "steps", List.of("one")))))
                .isEqualTo("scene 1 (flow): steps must have 2 to 6 items, not 1");
        assertThat(problem(board(scene("terminal", "lines", List.of(3)))))
                .isEqualTo("scene 1 (terminal): lines item must be a text");
        assertThat(problem(board(scene("tool-call", "tool", "t", "request", "r"))))
                .isEqualTo("scene 1 (tool-call): response must be a text");
        assertThat(problem(board(scene("compare-table", "columns", List.of("a", "b"),
                "rows", List.of(List.of("only one"))))))
                .isEqualTo("scene 1 (compare-table): row 1 must have 2 to 2 items, not 1");
        assertThat(problem(board(scene("quote", "text", "x", "heading", "h".repeat(81)))))
                .isEqualTo("scene 1 (quote): heading must have 1 to 80 characters, not 81");
        assertThat(problem(board("not a scene"))).isEqualTo("scene 1 must be a JSON object");
    }
}
