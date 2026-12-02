package io.github.mbero.mbve.adapter.out.external;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.JsonValue;
import com.anthropic.errors.AnthropicException;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.models.messages.JsonOutputFormat;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.OutputConfig;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.TextBlock;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.mbero.mbve.domain.port.out.ScriptFailure;
import io.github.mbero.mbve.domain.port.out.ScriptWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Asks the Claude API for a storyboard with structured output in the storyboard schema. The key goes only to the
 * client; no answer, log line or failure message of this class holds it.
 */
public class ClaudeScriptWriter implements ScriptWriter {

    /** Where and how the client calls the API; {@code baseUrl} points a test at a local server. */
    public record Settings(String baseUrl, String model, long maxOutputTokens, Duration timeout, int maxRetries) {
    }

    private static final String SCHEMA = "/video/storyboard.schema.json";
    private static final String PROMPT = "/video/storyboard-prompt.txt";

    private final AnthropicClient client;
    private final Settings settings;
    private final String system;
    private final OutputConfig output;
    private final ObjectMapper json = new ObjectMapper();

    public ClaudeScriptWriter(String apiKey, Settings settings) {
        this.client = AnthropicOkHttpClient.builder().apiKey(apiKey).baseUrl(settings.baseUrl())
                .timeout(settings.timeout()).maxRetries(settings.maxRetries()).build();
        this.settings = settings;
        this.system = resource(PROMPT);
        JsonOutputFormat.Schema.Builder schema = JsonOutputFormat.Schema.builder();
        schema(json).forEach((key, value) -> schema.putAdditionalProperty(key, JsonValue.from(value)));
        this.output = OutputConfig.builder().effort(OutputConfig.Effort.MEDIUM)
                .format(JsonOutputFormat.builder().schema(schema.build()).build()).build();
    }

    @Override
    public Answer write(Request request) {
        MessageCreateParams params = MessageCreateParams.builder().model(settings.model())
                .maxTokens(settings.maxOutputTokens()).system(system).outputConfig(output)
                .addUserMessage(userMessage(request)).build();
        Message message = call(params);
        Optional<StopReason> stop = message.stopReason();
        if (stop.isPresent() && StopReason.REFUSAL.equals(stop.get())) {
            return Answer.refused("the model declined to write a storyboard for this note");
        }
        if (stop.isPresent() && StopReason.MAX_TOKENS.equals(stop.get())) {
            return Answer.refused("the answer reached the output token cap of " + settings.maxOutputTokens());
        }
        String text = message.content().stream().flatMap(block -> block.text().stream()).map(TextBlock::text)
                .collect(Collectors.joining());
        try {
            return Answer.of(json.readValue(text, Object.class));
        } catch (JsonProcessingException notJson) {
            return Answer.refused("the answer is not valid JSON");
        }
    }

    private Message call(MessageCreateParams params) {
        try {
            return client.messages().create(params);
        } catch (AnthropicServiceException failure) {
            String type = failure.errorType().map(Object::toString).map(name -> " " + name).orElse("");
            throw new ScriptFailure("The Claude API answered " + failure.statusCode() + type + ".", null);
        } catch (AnthropicException failure) {
            throw new ScriptFailure("The Claude API is not reachable (" + failure.getClass().getSimpleName() + ").",
                    null);
        }
    }

    private static String userMessage(Request request) {
        String lang = request.lang() == null || request.lang().isEmpty()
                ? "the language of the note; set lang to its code"
                : request.lang();
        return "Length: " + request.length() + "\nNarration language: " + lang + "\nNote: " + request.note()
                + "\n\n<note>\n" + request.text() + "\n</note>";
    }

    private static Map<String, Object> schema(ObjectMapper json) {
        try {
            return json.readValue(resource(SCHEMA), new TypeReference<>() {
            });
        } catch (JsonProcessingException failure) {
            throw new IllegalStateException("The storyboard schema is not valid JSON: " + SCHEMA, failure);
        }
    }

    private static String resource(String name) {
        try (InputStream in = ClaudeScriptWriter.class.getResourceAsStream(name)) {
            if (in == null) {
                throw new IllegalStateException("The resource is missing: " + name);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }
}
