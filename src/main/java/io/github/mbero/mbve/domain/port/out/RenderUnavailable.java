package io.github.mbero.mbve.domain.port.out;

/** A program that the renderer needs (Node, Chromium or ffmpeg) is missing; the message names it. */
public class RenderUnavailable extends RenderFailure {

    public RenderUnavailable(String message) {
        super(message, null);
    }
}
