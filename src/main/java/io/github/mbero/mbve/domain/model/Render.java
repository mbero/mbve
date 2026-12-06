package io.github.mbero.mbve.domain.model;

/**
 * The result of one render request: {@code outcome} is {@code rendered} with the files, or {@code refused} or
 * {@code failed} with the reason. A refusal needs a change by a person; a failure may pass on the next attempt.
 */
public record Render(String source, String outcome, Rendered files, String reason) {

    public static final String RENDERED = "rendered";
    public static final String REFUSED = "refused";
    public static final String FAILED = "failed";

    public static Render rendered(String source, Rendered files) {
        return new Render(source, RENDERED, files, null);
    }

    public static Render refused(String source, String reason) {
        return new Render(source, REFUSED, null, reason);
    }

    public static Render failed(String source, String reason) {
        return new Render(source, FAILED, null, reason);
    }
}
