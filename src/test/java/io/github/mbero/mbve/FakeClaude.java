package io.github.mbero.mbve;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import io.github.mbero.mbve.infrastructure.config.Settings;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/** A local server that answers like the Messages API with one valid storyboard, so no call leaves the machine. */
final class FakeClaude implements AutoCloseable {

    static final String KEY = "sk-ant-fake-key-never-logged";
    static final String STORYBOARD = "{\"schemaVersion\":1,\"lang\":\"en\",\"title\":\"MCP\",\"scenes\":"
            + "[{\"type\":\"quote\",\"narration\":\"MCP connects tools.\",\"text\":\"MCP connects tools.\"}]}";

    private final HttpServer server;
    private final AtomicInteger calls = new AtomicInteger();

    FakeClaude() {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
        server.createContext("/", exchange -> {
            calls.incrementAndGet();
            exchange.getRequestBody().readAllBytes();
            byte[] body = new ObjectMapper().writeValueAsBytes(Map.of("id", "msg_1", "type", "message",
                    "role", "assistant", "model", "claude-sonnet-5-5",
                    "content", List.of(Map.of("type", "text", "text", STORYBOARD)), "stop_reason", "end_turn",
                    "usage", Map.of("input_tokens", 10, "output_tokens", 20)));
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
    }

    Settings.Claude settings() {
        return new Settings.Claude(KEY, "http://127.0.0.1:" + server.getAddress().getPort(), "claude-sonnet-5-5",
                8000, Duration.ofSeconds(10));
    }

    int calls() {
        return calls.get();
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
