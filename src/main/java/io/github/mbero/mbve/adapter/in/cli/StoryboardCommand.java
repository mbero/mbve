package io.github.mbero.mbve.adapter.in.cli;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import io.github.mbero.mbve.domain.model.Draft;
import io.github.mbero.mbve.domain.model.Video;
import io.github.mbero.mbve.domain.port.in.DraftUseCase;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * {@code mbve storyboard <note.md> [--json]}: prints the storyboard of one local note, or why there is none.
 * It uses no broker and no database. Exit codes: 0 a storyboard, 1 a failed call, 2 a refused note.
 */
public class StoryboardCommand {

    public static final int OK = 0;
    public static final int FAILED = 1;
    public static final int REFUSED = 2;
    /** The largest note file that the command reads; the note limit of the settings is checked afterwards. */
    private static final long MAX_FILE_BYTES = 1_000_000;

    private final DraftUseCase drafts;
    private final PrintStream out;
    private final PrintStream err;
    private final ObjectMapper json = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);

    public StoryboardCommand(DraftUseCase drafts, PrintStream out, PrintStream err) {
        this.drafts = drafts;
        this.out = out;
        this.err = err;
    }

    public int run(String note, boolean asJson) {
        Draft draft = read(Path.of(note)).map(text -> drafts.draft(note, text))
                .orElseGet(() -> new Draft(note, Video.REFUSED, null, unreadable(Path.of(note))));
        if (asJson) {
            out.println(write(answer(draft)));
        } else if (draft.storyboard() != null) {
            out.println(write(draft.storyboard()));
        } else {
            err.println(draft.outcome() + ": " + draft.reason());
        }
        return switch (draft.outcome()) {
            case Video.SCRIPT_READY -> OK;
            case Video.FAILED -> FAILED;
            default -> REFUSED;
        };
    }

    private static Optional<String> read(Path file) {
        try {
            if (!Files.isRegularFile(file) || !file.getFileName().toString().endsWith(".md")
                    || Files.size(file) > MAX_FILE_BYTES) {
                return Optional.empty();
            }
            return Optional.of(StandardCharsets.UTF_8.newDecoder()
                    .decode(ByteBuffer.wrap(Files.readAllBytes(file))).toString());
        } catch (IOException | RuntimeException unreadable) {
            // A decoding error is an IOException too: the note is no UTF-8 text.
            return Optional.empty();
        }
    }

    private static String unreadable(Path file) {
        return "the note must be a readable UTF-8 .md file of at most " + MAX_FILE_BYTES + " bytes: " + file;
    }

    private static Map<String, Object> answer(Draft draft) {
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("outcome", draft.outcome());
        answer.put("note", draft.note());
        answer.put("reason", draft.reason());
        answer.put("storyboard", draft.storyboard());
        return answer;
    }

    private String write(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (JsonProcessingException failure) {
            throw new IllegalStateException("The answer cannot be written as JSON", failure);
        }
    }
}
