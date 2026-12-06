package io.github.mbero.mbve.infrastructure.config;

import java.nio.file.Path;
import java.time.Duration;

/**
 * The validated settings of one start; the launcher builds them from the {@code MBVE_*} variables. No text form
 * shows a key or a password. {@code server} is null in the CLI, which has no broker and no database.
 */
public record Settings(Claude claude, int maxNoteCharacters, Server server) {

    /** The Claude API: the key, the address (a test points it at a local server), the model and the limits. */
    public record Claude(String apiKey, String baseUrl, String model, long maxOutputTokens, Duration timeout) {

        @Override
        public String toString() {
            return "Claude[apiKey=***, baseUrl=" + baseUrl + ", model=" + model + ", maxOutputTokens="
                    + maxOutputTokens + ", timeout=" + timeout + "]";
        }
    }

    /** The renderer of {@code mbve render}: the folder of {@code render.mjs} and the time budget of one render. */
    public record Render(Path rendererDirectory, Duration budget) {
    }

    /** The database, the broker and the files of the server mode. */
    public record Server(Database database, Broker broker, Path workspace, int keepFiles) {
    }

    /** A PostgreSQL URL without parameters, the role, its password and the schema of mbve. */
    public record Database(String url, String user, String password, String schema) {

        @Override
        public String toString() {
            return "Database[url=" + url + ", user=" + user + ", password=***, schema=" + schema + "]";
        }
    }

    /** The ActiveMQ Artemis broker and the queue of the snapshots; user and password are both set or both null. */
    public record Broker(String url, String user, String password, String queue) {

        @Override
        public String toString() {
            return "Broker[url=" + url + ", user=" + user + ", password=" + (password == null ? null : "***")
                    + ", queue=" + queue + "]";
        }
    }
}
