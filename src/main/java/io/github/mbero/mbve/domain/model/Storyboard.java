package io.github.mbero.mbve.domain.model;

import java.util.List;

/**
 * The script of one video: its language, its title and the scenes in their order. Each scene picks a type from
 * the closed scene catalog and carries only the fields of that type and its narration text.
 */
public record Storyboard(int schemaVersion, String lang, String title, List<Scene> scenes) {

    /** The storyboard schema version that this mbve reads and writes. */
    public static final int SCHEMA_VERSION = 1;

    /** The scene catalog; a new type needs a new decision. */
    public static final List<String> SCENE_TYPES = List.of("terminal", "flow", "tool-call", "compare-table", "quote");

    /**
     * One scene; a field that its type does not use is null. {@code lines} belong to {@code terminal},
     * {@code steps} to {@code flow}, {@code tool}, {@code request} and {@code response} to {@code tool-call},
     * {@code columns} and {@code rows} to {@code compare-table}, {@code text} and {@code source} to {@code quote}.
     * {@code highlight} is an optional part of the heading that the video draws as a white box.
     */
    public record Scene(String type, String heading, String narration, List<String> lines, List<String> steps,
            String tool, String request, String response, List<String> columns, List<List<String>> rows,
            String text, String source, String highlight) {

        /** A scene without a highlighted part of its heading. */
        public Scene(String type, String heading, String narration, List<String> lines, List<String> steps,
                String tool, String request, String response, List<String> columns, List<List<String>> rows,
                String text, String source) {
            this(type, heading, narration, lines, steps, tool, request, response, columns, rows, text, source, null);
        }

        /** The same scene with the given highlighted part of its heading. */
        public Scene withHighlight(String part) {
            return new Scene(type, heading, narration, lines, steps, tool, request, response, columns, rows, text,
                    source, part);
        }
    }

    public Storyboard {
        scenes = List.copyOf(scenes);
    }
}
