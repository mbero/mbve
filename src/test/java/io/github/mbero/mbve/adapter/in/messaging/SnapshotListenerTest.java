package io.github.mbero.mbve.adapter.in.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import io.github.mbero.mbve.adapter.in.log.StepLog;
import io.github.mbero.mbve.domain.model.StoryboardRun;
import io.github.mbero.mbve.domain.model.VideoSnapshot;
import jakarta.jms.JMSContext;
import jakarta.jms.TextMessage;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.activemq.artemis.api.core.TransportConfiguration;
import org.apache.activemq.artemis.core.config.impl.ConfigurationImpl;
import org.apache.activemq.artemis.core.remoting.impl.invm.InVMAcceptorFactory;
import org.apache.activemq.artemis.core.server.embedded.EmbeddedActiveMQ;
import org.apache.activemq.artemis.jms.client.ActiveMQConnectionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

class SnapshotListenerTest {

    private static final String QUEUE = "mb2e.video.snapshots";
    private static final String SNAPSHOT = "{\"schemaVersion\":1,\"traceId\":\"t-1\",\"siteTag\":\"blog-ready\","
            + "\"videoTag\":\"video-ready\",\"candidates\":[{\"note\":\"ai/mcp.md\",\"revision\":2,\"lang\":\"en\","
            + "\"length\":\"short\",\"voice\":null,\"text\":\"# MCP\"}],\"rejected\":[{\"note\":\"plan.md\","
            + "\"reason\":\"not on the site\"}]}";

    private final List<VideoSnapshot> runs = new CopyOnWriteArrayList<>();
    private final AtomicInteger failures = new AtomicInteger();
    private final ListAppender<ILoggingEvent> events = new ListAppender<>();
    private EmbeddedActiveMQ broker;
    private ActiveMQConnectionFactory factory;
    private SnapshotListener listener;

    @BeforeEach
    void start() throws Exception {
        broker = new EmbeddedActiveMQ().setConfiguration(new ConfigurationImpl().setPersistenceEnabled(false)
                .setSecurityEnabled(false)
                .addAcceptorConfiguration(new TransportConfiguration(InVMAcceptorFactory.class.getName())));
        broker.start();
        factory = new ActiveMQConnectionFactory("vm://0");
        Logger logger = (Logger) LoggerFactory.getLogger("mbve.step");
        logger.detachAndStopAllAppenders();
        events.start();
        logger.addAppender(events);
        listener = new SnapshotListener(factory, QUEUE, snapshot -> {
            if (failures.getAndDecrement() > 0) {
                throw new IllegalStateException("the database is down");
            }
            runs.add(snapshot);
            return new StoryboardRun(snapshot.traceId(), StoryboardRun.OK, null, List.of(), 1);
        }, new StepLog(), Duration.ofMillis(100));
    }

    @AfterEach
    void stop() throws Exception {
        listener.stop();
        factory.close();
        broker.stop();
    }

    private void send(String body, Integer schemaVersion) {
        try (JMSContext jms = factory.createContext()) {
            TextMessage message = jms.createTextMessage(body);
            if (schemaVersion != null) {
                message.setIntProperty("schemaVersion", schemaVersion);
            }
            message.setStringProperty("traceId", "t-1");
            jms.createProducer().send(jms.createQueue(QUEUE), message);
        } catch (jakarta.jms.JMSException failure) {
            throw new IllegalStateException(failure);
        }
    }

    private List<String> lines() {
        return events.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
    }

    private void awaitLine(String part) throws InterruptedException {
        for (int i = 0; i < 100 && lines().stream().noneMatch(line -> line.contains(part)); i++) {
            Thread.sleep(50);
        }
        assertThat(lines()).anyMatch(line -> line.contains(part));
    }

    private int queued() throws Exception {
        return (int) broker.getActiveMQServer().locateQueue(QUEUE).getMessageCount();
    }

    @Test
    void aSnapshotMessageIsOneRunWithEveryFieldAndIsAcknowledged() throws Exception {
        listener.start();
        listener.start();
        send(SNAPSHOT, 1);
        awaitLine("step=video outcome=ok traceId=\"t-1\"");
        assertThat(runs).singleElement().satisfies(snapshot -> {
            assertThat(snapshot.candidates()).containsExactly(
                    new VideoSnapshot.Candidate("ai/mcp.md", 2, "en", "short", null, "# MCP"));
            assertThat(snapshot.rejected()).containsExactly(new VideoSnapshot.Rejection("plan.md", "not on the site"));
        });
        assertThat(lines()).contains("step=broker outcome=connected queue=" + QUEUE);
        assertThat(listener.isRunning()).isTrue();
        listener.stop();
        listener.stop();
        assertThat(listener.isRunning()).isFalse();
        assertThat(queued()).isZero();
    }

    @Test
    void malformedMessagesAreRefusedOnceAndNeverRun() throws Exception {
        listener.start();
        send("not json", 1);
        send(SNAPSHOT, 2);
        send("{\"schemaVersion\":1,\"candidates\":[{\"note\":\"\",\"revision\":0}]}", null);
        send("null", null);
        try (JMSContext jms = factory.createContext()) {
            jms.createProducer().send(jms.createQueue(QUEUE), jms.createBytesMessage());
        }
        awaitLine("the message is not a text message");
        assertThat(lines()).contains(
                "step=video outcome=refused traceId=\"t-1\" reason=\"the message is not a snapshot in JSON"
                        + " (JsonParseException)\"",
                "step=video outcome=refused traceId=\"t-1\" reason=\"the snapshot has schema version 2;"
                        + " this mbve reads version 1\"",
                "step=video outcome=refused traceId=\"t-1\" reason=\"a candidate has no note path or no positive"
                        + " revision\"",
                "step=video outcome=refused traceId=\"t-1\" reason=\"the message is empty\"",
                "step=video outcome=refused traceId=- reason=\"the message is not a text message\"");
        assertThat(runs).isEmpty();
        assertThat(queued()).isZero();
    }

    @Test
    void aFailedRunComesBackAndSucceedsButIsGivenUpAfterTheLimit() throws Exception {
        failures.set(1);
        listener.start();
        send(SNAPSHOT, 1);
        awaitLine("step=video outcome=ok");
        assertThat(lines()).anyMatch(line -> line.startsWith("step=video outcome=failed traceId=\"t-1\" delivery=1"
                + " retry=true"));
        assertThat(runs).hasSize(1);

        failures.set(SnapshotListener.MAX_DELIVERIES);
        send(SNAPSHOT, 1);
        awaitLine("delivery=" + SnapshotListener.MAX_DELIVERIES + " retry=false");
        assertThat(runs).hasSize(1);
        assertThat(queued()).isZero();
    }

    @Test
    void aBrokerThatIsDownIsReportedOnceAndTriedAgain() throws Exception {
        broker.stop();
        listener.start();
        awaitLine("step=broker outcome=unavailable");
        Thread.sleep(300);
        assertThat(lines().stream().filter(line -> line.contains("outcome=unavailable")).count()).isEqualTo(1);
        broker.start();
        awaitLine("step=broker outcome=connected");
        send(SNAPSHOT, 1);
        awaitLine("step=video outcome=ok");
    }
}
