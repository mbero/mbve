package io.github.mbero.mbve.domain.port.out;

/** The script writer could not answer now, for example because the API is unreachable or overloaded. */
public class ScriptFailure extends RuntimeException {

    public ScriptFailure(String message, Throwable cause) {
        super(message, cause);
    }
}
