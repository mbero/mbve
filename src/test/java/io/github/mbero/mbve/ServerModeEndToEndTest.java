package io.github.mbero.mbve;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import io.github.mbero.mbve.adapter.in.messaging.SnapshotListener;
import io.github.mbero.mbve.adapter.out.persistence.TestDatabase;
import io.github.mbero.mbve.domain.model.Video;
import io.github.mbero.mbve.domain.port.out.VideoStore;
import io.github.mbero.mbve.infrastructure.config.Settings;
import jakarta.jms.JMSContext;
import jakarta.jms.TextMessage;
import java.net.ServerSocket;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Predicate;
import org.apache.activemq.artemis.core.config.impl.ConfigurationImpl;
import org.apache.activemq.artemis.core.server.embedded.EmbeddedActiveMQ;
import org.apache.activemq.artemis.jms.client.ActiveMQConnectionFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * Starts the real server mode on PostgreSQL in Docker, an embedded broker and a local Claude stand-in, and sends
 * the snapshots as mb2e sends them.
 */
class ServerModeEndToEndTest {

    private static final String QUEUE = "mb2e.video.snapshots";

    @TempDir
    Path workspace;

    private static String snapshot(String traceId, String candidates) {
        return "{\"schemaVersion\":1,\"traceId\":\"" + traceId + "\",\"siteTag\":\"blog-ready\","
                + "\"videoTag\":\"video-ready\",\"candidates\":[" + candidates + "],\"rejected\":[]}";
    }

    private static void send(String url, String body) throws Exception {
        try (ActiveMQConnectionFactory factory = new ActiveMQConnectionFactory(url);
                JMSContext jms = factory.createContext()) {
            TextMessage message = jms.createTextMessage(body);
            message.setIntProperty("schemaVersion", 1);
            jms.createProducer().send(jms.createQueue(QUEUE), message);
        }
    }

    private static List<Video> await(VideoStore store, Predicate<List<Video>> done) throws InterruptedException {
        for (int i = 0; i < 200; i++) {
            List<Video> videos = store.newest(10);
            if (done.test(videos)) {
                return videos;
            }
            Thread.sleep(50);
        }
        return store.newest(10);
    }

    @Test
    void aSnapshotCandidateReachesScriptReadyAndANoteThatLeavesIsWithdrawn() throws Exception {
        int port;
        try (ServerSocket free = new ServerSocket(0)) {
            port = free.getLocalPort();
        }
        String url = "tcp://127.0.0.1:" + port;
        EmbeddedActiveMQ broker = new EmbeddedActiveMQ().setConfiguration(new ConfigurationImpl()
                .setPersistenceEnabled(false).setSecurityEnabled(false).addAcceptorConfiguration("tcp", url));
        broker.start();
        ListAppender<ILoggingEvent> events = new ListAppender<>();
        try (FakeClaude claude = new FakeClaude()) {
            Settings settings = new Settings(claude.settings(), 20_000, new Settings.Server(
                    new Settings.Database(TestDatabase.url(), TestDatabase.user(), TestDatabase.password(),
                            TestDatabase.newSchema()),
                    new Settings.Broker(url, null, null, QUEUE), workspace, 20));
            try (ConfigurableApplicationContext context = MbveApplication.serve(settings)) {
                // Spring Boot configures the logging at start, so the test listens from here on.
                Logger logger = (Logger) LoggerFactory.getLogger("mbve.step");
                events.start();
                logger.addAppender(events);
                VideoStore store = context.getBean(VideoStore.class);
                assertThat(context.getBean(SnapshotListener.class).isRunning()).isTrue();

                send(url, snapshot("t-1", "{\"note\":\"ai/mcp.md\",\"revision\":2,\"lang\":\"en\","
                        + "\"length\":\"short\",\"voice\":null,\"text\":\"MCP connects tools.\"}"));
                List<Video> videos = await(store, list -> !list.isEmpty()
                        && Video.SCRIPT_READY.equals(list.get(0).state()));
                assertThat(videos).as(() -> String.join("\n", events.list.stream()
                        .map(ILoggingEvent::getFormattedMessage).toList())).singleElement().satisfies(video -> {
                    assertThat(video.note()).isEqualTo("ai/mcp.md");
                    assertThat(video.state()).isEqualTo(Video.SCRIPT_READY);
                    assertThat(video.storyboard().title()).isEqualTo("MCP");
                });

                send(url, "not a snapshot");
                send(url, snapshot("t-2", ""));
                videos = await(store, list -> Video.WITHDRAWN.equals(list.get(0).state()));
                assertThat(videos.get(0).state()).isEqualTo(Video.WITHDRAWN);
                assertThat(claude.calls()).isEqualTo(1);
            }
        } finally {
            broker.stop();
        }
        List<String> lines = events.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
        assertThat(lines).contains("step=broker outcome=connected queue=" + QUEUE,
                        "step=storyboard outcome=script_ready note=\"ai/mcp.md\" revision=2")
                .anyMatch(line -> line.startsWith("step=video outcome=refused traceId=- reason=\"the message is not"))
                .anyMatch(line -> line.startsWith("step=video outcome=ok traceId=\"t-2\""))
                .noneMatch(line -> line.contains(FakeClaude.KEY) || line.contains("MCP connects tools"));
    }
}
