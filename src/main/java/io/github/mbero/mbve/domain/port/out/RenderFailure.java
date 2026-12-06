package io.github.mbero.mbve.domain.port.out;

/** The render did not finish: the program failed, was killed at the end of its budget, or wrote no video. */
public class RenderFailure extends RuntimeException {

    public RenderFailure(String message, Throwable cause) {
        super(message, cause);
    }
}
