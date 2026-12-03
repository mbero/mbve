package io.github.mbero.mbve.adapter.in.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.mbero.mbve.adapter.in.log.StepLog;
import io.github.mbero.mbve.domain.model.VideoSnapshot;
import io.github.mbero.mbve.domain.port.in.StoryboardUseCase;
import jakarta.jms.ConnectionFactory;
import jakarta.jms.JMSConsumer;
import jakarta.jms.JMSContext;
import jakarta.jms.JMSException;
import jakarta.jms.JMSRuntimeException;
import jakarta.jms.Message;
import jakarta.jms.TextMessage;
import java.time.Duration;
import org.springframework.context.SmartLifecycle;

/**
 * Takes the snapshots of mb2e from the queue on one worker thread; one message is one storyboard run. A message
 * is acknowledged in a local transaction after its run: a malformed one at once, a failed run only after
 * {@link #MAX_DELIVERIES} deliveries, so no message comes back forever. A lost broker is tried again.
 */
public class SnapshotListener implements SmartLifecycle {

    /** The deliveries of one message before a failed run gives it up. */
    public static final int MAX_DELIVERIES = 5;
    private static final long RECEIVE_MILLIS = 1000;

    private final ConnectionFactory factory;
    private final String queue;
    private final StoryboardUseCase storyboards;
    private final StepLog log;
    private final Duration retry;
    private final ObjectMapper json = new ObjectMapper();
    private volatile boolean running;
    private Thread worker;

    public SnapshotListener(ConnectionFactory factory, String queue, StoryboardUseCase storyboards, StepLog log,
            Duration retry) {
        this.factory = factory;
        this.queue = queue;
        this.storyboards = storyboards;
        this.log = log;
        this.retry = retry;
    }

    @Override
    public synchronized void start() {
        if (running) {
            return;
        }
        running = true;
        // Not a daemon: the worker keeps the process alive, as the service has no web server.
        worker = new Thread(this::loop, "mbve-snapshots");
        worker.start();
    }

    @Override
    public void stop() {
        Thread thread;
        synchronized (this) {
            if (!running) {
                return;
            }
            running = false;
            thread = worker;
        }
        try {
            // The worker sees the flag within one receive wait and finishes the run in progress first.
            thread.join();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    private void loop() {
        boolean reported = false;
        while (running) {
            try (JMSContext jms = factory.createContext(JMSContext.SESSION_TRANSACTED);
                    JMSConsumer consumer = jms.createConsumer(jms.createQueue(queue))) {
                log.broker("connected", queue, null);
                reported = false;
                while (running) {
                    Message message = consumer.receive(RECEIVE_MILLIS);
                    if (message != null) {
                        handle(jms, message);
                    }
                }
            } catch (JMSRuntimeException failure) {
                if (running && !reported) {
                    log.broker("unavailable", queue, failure.getClass().getSimpleName());
                    reported = true;
                }
                pause();
            }
        }
    }

    private void handle(JMSContext jms, Message message) {
        String traceId = property(message, "traceId");
        VideoSnapshot snapshot;
        try {
            snapshot = parse(message);
        } catch (Malformed malformed) {
            log.refused(traceId, malformed.getMessage());
            jms.commit();
            return;
        }
        int delivery = deliveries(message);
        try {
            log.run(storyboards.run(snapshot));
            jms.commit();
        } catch (RuntimeException failure) {
            boolean again = delivery < MAX_DELIVERIES;
            log.failed(snapshot.traceId(), delivery, again, failure);
            if (again) {
                jms.rollback();
            } else {
                jms.commit();
            }
        }
    }

    private VideoSnapshot parse(Message message) {
        if (!(message instanceof TextMessage text)) {
            throw new Malformed("the message is not a text message");
        }
        String version = property(message, "schemaVersion");
        if (version != null && !version.equals(Integer.toString(VideoSnapshot.SCHEMA_VERSION))) {
            throw new Malformed("the snapshot has schema version " + version + "; this mbve reads version "
                    + VideoSnapshot.SCHEMA_VERSION);
        }
        VideoSnapshot snapshot;
        try {
            snapshot = json.readValue(text.getText(), VideoSnapshot.class);
        } catch (JsonProcessingException | JMSException | IllegalArgumentException failure) {
            throw new Malformed("the message is not a snapshot in JSON (" + failure.getClass().getSimpleName() + ")");
        }
        if (snapshot == null) {
            throw new Malformed("the message is empty");
        }
        for (VideoSnapshot.Candidate candidate : snapshot.candidates()) {
            if (candidate == null || candidate.note() == null || candidate.note().isBlank()
                    || candidate.revision() < 1) {
                throw new Malformed("a candidate has no note path or no positive revision");
            }
        }
        return snapshot;
    }

    private static String property(Message message, String name) {
        try {
            return message.propertyExists(name) ? message.getStringProperty(name) : null;
        } catch (JMSException | RuntimeException unreadable) {
            return null;
        }
    }

    private static int deliveries(Message message) {
        try {
            return message.getIntProperty("JMSXDeliveryCount");
        } catch (JMSException | RuntimeException unreadable) {
            return 1;
        }
    }

    private void pause() {
        long until = System.nanoTime() + retry.toNanos();
        while (running && System.nanoTime() < until) {
            try {
                Thread.sleep(Math.min(200, retry.toMillis()));
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    /** A message that is no snapshot; it is acknowledged and never run. */
    private static final class Malformed extends RuntimeException {

        Malformed(String message) {
            super(message);
        }
    }
}
