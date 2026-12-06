package io.github.mbero.mbve.domain.service;

import io.github.mbero.mbve.domain.model.Storyboard;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Checks a storyboard answer against the schema and the scene catalog, and turns a valid one into a
 * {@link Storyboard}. A problem names the first field that breaks a rule, so the owner can read why it was refused.
 */
final class StoryboardValidator {

    /** A valid storyboard, or the first problem found. */
    record Result(Storyboard storyboard, String problem) {

        static Result ok(Storyboard storyboard) {
            return new Result(storyboard, null);
        }

        static Result problem(String problem) {
            return new Result(null, problem);
        }
    }

    /** The limits of one video length: scene count and the narration characters of all scenes together. */
    private record Length(int minScenes, int maxScenes, int maxNarration) {
    }

    static final String SHORT = "short";
    static final String STANDARD = "standard";
    private static final Length SHORT_LIMITS = new Length(1, 4, 1200);
    private static final Length STANDARD_LIMITS = new Length(3, 12, 6000);
    private static final Set<String> ROOT_FIELDS = Set.of("schemaVersion", "lang", "title", "scenes");
    private static final Map<String, Set<String>> SCENE_FIELDS = Map.of(
            "terminal", Set.of("lines"),
            "flow", Set.of("steps"),
            "tool-call", Set.of("tool", "request", "response"),
            "compare-table", Set.of("columns", "rows"),
            "quote", Set.of("text", "source"));
    private static final Set<String> COMMON_FIELDS = Set.of("type", "heading", "highlight", "narration");

    private StoryboardValidator() {
    }

    /** The length a video gets when its note sets none: the shorter, cheaper one. */
    static String lengthOrDefault(String length) {
        return length == null || length.isEmpty() ? SHORT : length;
    }

    static Result validate(Object tree, String requestedLang, String requestedLength) {
        try {
            return Result.ok(storyboard(tree, requestedLang, limits(lengthOrDefault(requestedLength))));
        } catch (Invalid invalid) {
            return Result.problem(invalid.getMessage());
        }
    }

    private static Length limits(String length) {
        return STANDARD.equals(length) ? STANDARD_LIMITS : SHORT_LIMITS;
    }

    private static Storyboard storyboard(Object tree, String requestedLang, Length limits) {
        Map<?, ?> root = object(tree, "the storyboard");
        onlyFields(root, ROOT_FIELDS, "the storyboard");
        Object version = root.get("schemaVersion");
        if (!(version instanceof Number number) || number.doubleValue() != Storyboard.SCHEMA_VERSION) {
            throw new Invalid("schemaVersion must be " + Storyboard.SCHEMA_VERSION);
        }
        String lang = text(root, "lang", "the storyboard", 1, 16);
        if (requestedLang != null && !requestedLang.isEmpty() && !requestedLang.equals(lang)) {
            throw new Invalid("lang must be '" + requestedLang + "', not '" + lang + "'");
        }
        String title = text(root, "title", "the storyboard", 1, 100);
        List<?> rawScenes = list(root.get("scenes"), "scenes", limits.minScenes(), limits.maxScenes());
        List<Storyboard.Scene> scenes = new ArrayList<>();
        int narration = 0;
        for (int i = 0; i < rawScenes.size(); i++) {
            Storyboard.Scene scene = scene(rawScenes.get(i), i + 1);
            narration += scene.narration().length();
            scenes.add(scene);
        }
        if (narration > limits.maxNarration()) {
            throw new Invalid("the narration of all scenes has " + narration + " characters, more than "
                    + limits.maxNarration());
        }
        return new Storyboard(Storyboard.SCHEMA_VERSION, lang, title, scenes);
    }

    private static Storyboard.Scene scene(Object raw, int number) {
        Map<?, ?> scene = object(raw, "scene " + number);
        Object type = scene.get("type");
        if (!(type instanceof String name) || !SCENE_FIELDS.containsKey(name)) {
            throw new Invalid("scene " + number + ": type must be one of " + String.join(", ", Storyboard.SCENE_TYPES));
        }
        String where = "scene " + number + " (" + name + ")";
        Set<String> allowed = new HashSet<>(COMMON_FIELDS);
        allowed.addAll(SCENE_FIELDS.get(name));
        onlyFields(scene, allowed, where);
        String heading = optionalText(scene, "heading", where, 80);
        String narration = text(scene, "narration", where, 1, 600);
        String highlight = optionalText(scene, "highlight", where, 40);
        if (highlight != null && (heading == null || !heading.contains(highlight))) {
            throw new Invalid(where + ": highlight must be a part of the heading");
        }
        return body(scene, name, where, heading, narration).withHighlight(highlight);
    }

    private static Storyboard.Scene body(Map<?, ?> scene, String name, String where, String heading,
            String narration) {
        return switch (name) {
            case "terminal" -> new Storyboard.Scene(name, heading, narration, texts(scene, "lines", where, 1, 12, 120),
                    null, null, null, null, null, null, null, null);
            case "flow" -> new Storyboard.Scene(name, heading, narration, null, texts(scene, "steps", where, 2, 6, 60),
                    null, null, null, null, null, null, null);
            case "tool-call" -> new Storyboard.Scene(name, heading, narration, null, null,
                    text(scene, "tool", where, 1, 60), text(scene, "request", where, 1, 400),
                    text(scene, "response", where, 1, 400), null, null, null, null);
            case "compare-table" -> table(scene, where, heading, narration);
            default -> new Storyboard.Scene(name, heading, narration, null, null, null, null, null, null, null,
                    text(scene, "text", where, 1, 300), optionalText(scene, "source", where, 100));
        };
    }

    private static Storyboard.Scene table(Map<?, ?> scene, String where, String heading, String narration) {
        List<String> columns = texts(scene, "columns", where, 2, 3, 40);
        List<?> rawRows = list(scene.get("rows"), where + ": rows", 1, 8);
        List<List<String>> rows = new ArrayList<>();
        for (int i = 0; i < rawRows.size(); i++) {
            String row = where + ": row " + (i + 1);
            List<String> cells = texts(rawRows.get(i), row, columns.size(), columns.size(), 80);
            rows.add(cells);
        }
        return new Storyboard.Scene("compare-table", heading, narration, null, null, null, null, null, columns, rows,
                null, null);
    }

    private static Map<?, ?> object(Object raw, String where) {
        if (raw instanceof Map<?, ?> map) {
            return map;
        }
        throw new Invalid(where + " must be a JSON object");
    }

    private static void onlyFields(Map<?, ?> object, Set<String> allowed, String where) {
        for (Object key : object.keySet()) {
            if (!allowed.contains(String.valueOf(key))) {
                throw new Invalid(where + ": the field '" + key + "' is not allowed");
            }
        }
    }

    private static List<?> list(Object raw, String where, int min, int max) {
        if (!(raw instanceof List<?> items)) {
            throw new Invalid(where + " must be a list");
        }
        if (items.size() < min || items.size() > max) {
            throw new Invalid(where + " must have " + min + " to " + max + " items, not " + items.size());
        }
        return items;
    }

    private static List<String> texts(Map<?, ?> object, String field, String where, int min, int max, int maxLength) {
        return texts(object.get(field), where + ": " + field, min, max, maxLength);
    }

    private static List<String> texts(Object raw, String where, int min, int max, int maxLength) {
        List<String> out = new ArrayList<>();
        for (Object item : list(raw, where, min, max)) {
            out.add(checked(item, where + " item", 1, maxLength));
        }
        return List.copyOf(out);
    }

    private static String text(Map<?, ?> object, String field, String where, int min, int max) {
        return checked(object.get(field), where + ": " + field, min, max);
    }

    private static String optionalText(Map<?, ?> object, String field, String where, int max) {
        Object raw = object.get(field);
        return raw == null ? null : checked(raw, where + ": " + field, 1, max);
    }

    private static String checked(Object raw, String where, int min, int max) {
        if (!(raw instanceof String value)) {
            throw new Invalid(where + " must be a text");
        }
        String trimmed = value.strip();
        if (trimmed.length() < min || trimmed.length() > max) {
            throw new Invalid(where + " must have " + min + " to " + max + " characters, not " + trimmed.length());
        }
        return trimmed;
    }

    /** The first broken rule; used only inside this class to stop at the first problem. */
    private static final class Invalid extends RuntimeException {

        Invalid(String message) {
            super(message, null, false, false);
        }
    }
}
