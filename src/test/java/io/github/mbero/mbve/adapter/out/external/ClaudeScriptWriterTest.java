package io.github.mbero.mbve.adapter.out.external;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import io.github.mbero.mbve.domain.port.out.ScriptFailure;
import io.github.mbero.mbve.domain.port.out.ScriptWriter;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Runs the writer against a local server that answers like the Messages API, so no call leaves the machine. */
class ClaudeScriptWriterTest {

    private static final String KEY = "sk-ant-test-key-that-must-not-leak";
    private static final ScriptWriter.Request REQUEST = new ScriptWriter.Request("ai/mcp.md", "MCP connects tools.",
            "en", "short");

    private HttpServer server;
    private volatile int status = 200;
    private volatile String answer;
    private volatile String requestBody;
    private volatile String requestKey;
    private volatile String requestPath;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            requestPath = exchange.getRequestURI().getPath();
            requestKey = exchange.getRequestHeaders().getFirst("Authorization");
            requestBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            byte[] body = answer.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private ClaudeScriptWriter writer() {
        return new ClaudeScriptWriter(KEY, new ClaudeScriptWriter.Settings(
                "http://127.0.0.1:" + server.getAddress().getPort(), "claude-sonnet-5-5", 8000,
                Duration.ofSeconds(10), 0));
    }

    private static String message(String stopReason, String text) throws IOException {
        return new ObjectMapper().writeValueAsString(Map.of("id", "msg_1", "type", "message", "role", "assistant",
                "model", "claude-sonnet-5-5", "content", List.of(Map.of("type", "text", "text", text)),
                "stop_reason", stopReason, "usage", Map.of("input_tokens", 10, "output_tokens", 20)));
    }

    @Test
    void theRequestCarriesTheModelTheCapTheSchemaAndTheNoteAndTheAnswerIsParsed() throws Exception {
        answer = message("end_turn", "{\"schemaVersion\":1,\"lang\":\"en\",\"title\":\"MCP\",\"scenes\":[]}");
        ScriptWriter.Answer result = writer().write(REQUEST);

        assertThat(result.refusal()).isNull();
        assertThat(result.tree()).isEqualTo(Map.of("schemaVersion", 1, "lang", "en", "title", "MCP", "scenes", List.of()));
        assertThat(requestPath).isEqualTo("/v1/messages");
        assertThat(requestKey).as("the SDK sends the key as a bearer credential").isEqualTo("Bearer " + KEY);
        JsonNode body = new ObjectMapper().readTree(requestBody);
        assertThat(body.get("model").asText()).isEqualTo("claude-sonnet-5-5");
        assertThat(body.get("max_tokens").asInt()).isEqualTo(8000);
        assertThat(body.at("/output_config/effort").asText()).isEqualTo("medium");
        assertThat(body.at("/output_config/format/type").asText()).isEqualTo("json_schema");
        assertThat(body.at("/output_config/format/schema/properties/scenes/items/properties/type/enum").toString())
                .isEqualTo("[\"terminal\",\"flow\",\"tool-call\",\"compare-table\",\"quote\"]");
        assertThat(body.get("system").toString()).contains("Use only facts that the note states");
        String user = body.at("/messages/0/content").toString();
        assertThat(user).contains("Length: short", "Narration language: en", "Note: ai/mcp.md",
                "<note>\\nMCP connects tools.\\n</note>");
        assertThat(requestBody).doesNotContain(KEY);
    }

    @Test
    void anUnsetLanguageAsksForTheLanguageOfTheNote() throws Exception {
        answer = message("end_turn", "{}");
        writer().write(new ScriptWriter.Request("a.md", "Text.", "", "standard"));
        assertThat(requestBody).contains("Narration language: the language of the note; set lang to its code",
                "Length: standard");
    }

    @Test
    void aRefusalACutOffAnswerAndTextThatIsNotJsonAreRefusedWithTheirReason() throws Exception {
        answer = message("refusal", "");
        assertThat(writer().write(REQUEST).refusal()).isEqualTo("the model declined to write a storyboard for this note");
        answer = message("max_tokens", "{\"schemaVersion\":1,");
        assertThat(writer().write(REQUEST).refusal()).isEqualTo("the answer reached the output token cap of 8000");
        answer = message("end_turn", "Here is your storyboard!");
        assertThat(writer().write(REQUEST).refusal()).isEqualTo("the answer is not valid JSON");
    }

    @Test
    void anErrorAnswerIsATemporaryFailureThatNamesTheStatusAndNeverTheKey() {
        status = 529;
        answer = "{\"type\":\"error\",\"error\":{\"type\":\"overloaded_error\",\"message\":\"Overloaded\"}}";
        assertThatThrownBy(() -> writer().write(REQUEST)).isInstanceOf(ScriptFailure.class)
                .hasMessageStartingWith("The Claude API answered 529").hasMessageNotContaining(KEY).hasNoCause();
        status = 401;
        answer = "{\"type\":\"error\",\"error\":{\"type\":\"authentication_error\",\"message\":\"invalid x-api-key\"}}";
        assertThatThrownBy(() -> writer().write(REQUEST)).isInstanceOf(ScriptFailure.class)
                .hasMessageStartingWith("The Claude API answered 401").hasMessageNotContaining(KEY);
    }

    @Test
    void anUnreachableApiIsATemporaryFailure() {
        ClaudeScriptWriter closed = new ClaudeScriptWriter(KEY, new ClaudeScriptWriter.Settings(
                "http://127.0.0.1:1", "claude-sonnet-5-5", 8000, Duration.ofSeconds(2), 0));
        assertThatThrownBy(() -> closed.write(REQUEST)).isInstanceOf(ScriptFailure.class)
                .hasMessageStartingWith("The Claude API is not reachable").hasMessageNotContaining(KEY);
    }
}
