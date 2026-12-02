package io.github.mbero.mbve.domain.port.out;

/** Writes the storyboard of one note with a language model; the domain validates every answer. */
public interface ScriptWriter {

    /** What the model gets: the note path, its text without front matter, and the requested settings. */
    record Request(String note, String text, String lang, String length) {
    }

    /**
     * The answer: the parsed JSON tree (maps, lists, strings, numbers, booleans and nulls), or the reason why the
     * model gave no usable answer for this note, such as a refusal or an answer cut off at the token cap.
     */
    record Answer(Object tree, String refusal) {

        public static Answer of(Object tree) {
            return new Answer(tree, null);
        }

        public static Answer refused(String reason) {
            return new Answer(null, reason);
        }
    }

    /**
     * Asks the model for one storyboard.
     *
     * @throws ScriptFailure when the call fails for a reason that a later call may not have
     */
    Answer write(Request request);
}
