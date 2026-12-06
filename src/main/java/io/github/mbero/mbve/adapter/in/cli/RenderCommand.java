package io.github.mbero.mbve.adapter.in.cli;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.mbero.mbve.domain.model.Render;
import io.github.mbero.mbve.domain.port.in.RenderUseCase;
import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * {@code mbve render <note.md|storyboard.json> [--out <video.mp4>] [--preview]}: renders one silent video locally.
 * A note costs one storyboard call; a storyboard file costs none. Exit codes: 0 rendered, 1 failed, 2 refused.
 */
public class RenderCommand {

    public static final int OK = 0;
    public static final int FAILED = 1;
    public static final int REFUSED = 2;
    private static final long MAX_FILE_BYTES = 1_000_000;

    private final RenderUseCase renders;
    private final PrintStream out;
    private final PrintStream err;
    private final ObjectMapper json = new ObjectMapper();

    public RenderCommand(RenderUseCase renders, PrintStream out, PrintStream err) {
        this.renders = renders;
        this.out = out;
        this.err = err;
    }

    /**
     * Renders one input and returns the exit code.
     *
     * @param target the MP4 to write, or null for the input path with {@code .mp4}; a preview writes
     *     {@code <target>-preview-NN.jpg} beside it
     */
    public int run(String source, String target, boolean preview) {
        Path input = Path.of(source);
        String name = input.getFileName() == null ? "" : input.getFileName().toString().toLowerCase(Locale.ROOT);
        boolean storyboard = name.endsWith(".json");
        if (!storyboard && !name.endsWith(".md")) {
            return refused("the input must be a note (.md) or a storyboard (.json): " + source);
        }
        Path video = target != null ? Path.of(target) : input.resolveSibling(stem(name) + ".mp4");
        if (!video.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".mp4")) {
            return refused("the output must be an .mp4 file: " + video);
        }
        Optional<String> text = read(input);
        if (text.isEmpty()) {
            return refused("the input must be a readable UTF-8 file of at most " + MAX_FILE_BYTES + " bytes: " + source);
        }
        Path folder;
        try {
            folder = Files.createTempDirectory("mbve-render-");
        } catch (IOException failure) {
            err.println("failed: no temporary folder for the render (" + failure.getMessage() + ")");
            return FAILED;
        }
        try {
            err.println("mbve: rendering " + source + (preview ? " (preview)" : "") + "...");
            Render render;
            if (storyboard) {
                Object tree;
                try {
                    tree = json.readValue(text.get(), Object.class);
                } catch (JsonProcessingException invalid) {
                    return refused("the storyboard is no valid JSON: " + invalid.getOriginalMessage());
                }
                render = renders.renderStoryboard(source, tree, folder, preview);
            } else {
                render = renders.renderNote(source, text.get(), folder, preview);
            }
            return finish(render, video, preview);
        } finally {
            delete(folder);
        }
    }

    private int finish(Render render, Path video, boolean preview) {
        if (!Render.RENDERED.equals(render.outcome())) {
            err.println(render.outcome() + ": " + render.reason());
            return Render.FAILED.equals(render.outcome()) ? FAILED : REFUSED;
        }
        try {
            Path folder = video.toAbsolutePath().getParent();
            Files.createDirectories(folder);
            if (preview) {
                String base = stem(video.getFileName().toString());
                for (Path still : render.files().previews()) {
                    Path copy = folder.resolve(base + "-" + still.getFileName());
                    Files.copy(still, copy, StandardCopyOption.REPLACE_EXISTING);
                    out.println(copy);
                }
            } else {
                Files.move(render.files().video(), video, StandardCopyOption.REPLACE_EXISTING);
                out.println(video);
            }
        } catch (IOException failure) {
            err.println("failed: the result cannot be written to " + video + " (" + failure.getMessage() + ")");
            return FAILED;
        }
        err.println(String.format(Locale.ROOT, "rendered: %.1f s of video", render.files().seconds()));
        return OK;
    }

    private int refused(String reason) {
        err.println("refused: " + reason);
        return REFUSED;
    }

    private static String stem(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    private static Optional<String> read(Path file) {
        try {
            if (!Files.isRegularFile(file) || Files.size(file) > MAX_FILE_BYTES) {
                return Optional.empty();
            }
            return Optional.of(StandardCharsets.UTF_8.newDecoder()
                    .decode(ByteBuffer.wrap(Files.readAllBytes(file))).toString());
        } catch (IOException | RuntimeException unreadable) {
            // A decoding error is an IOException too: the file is no UTF-8 text.
            return Optional.empty();
        }
    }

    private static void delete(Path folder) {
        try (Stream<Path> walk = Files.walk(folder)) {
            for (Path path : walk.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        } catch (IOException | UncheckedIOException ignored) {
            // A left-over temporary folder is harmless; the system cleans it up.
        }
    }
}
