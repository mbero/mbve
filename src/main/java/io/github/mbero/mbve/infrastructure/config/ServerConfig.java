package io.github.mbero.mbve.infrastructure.config;

import io.github.mbero.mbve.adapter.in.log.StepLog;
import io.github.mbero.mbve.adapter.in.messaging.SnapshotListener;
import io.github.mbero.mbve.adapter.out.external.ClaudeScriptWriter;
import io.github.mbero.mbve.adapter.out.persistence.DatabaseSchema;
import io.github.mbero.mbve.adapter.out.persistence.PostgresVideoStore;
import io.github.mbero.mbve.domain.port.in.StoryboardUseCase;
import io.github.mbero.mbve.domain.port.out.ScriptWriter;
import io.github.mbero.mbve.domain.port.out.VideoStore;
import io.github.mbero.mbve.domain.service.StoryboardService;
import java.time.Clock;
import java.time.Duration;
import org.apache.activemq.artemis.jms.client.ActiveMQConnectionFactory;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Beans of the server mode: the video store, the Claude writer, the storyboard runs and the snapshot listener. */
@Configuration(proxyBeanMethods = false)
public class ServerConfig {

    private static final int DB_CONNECT_SECONDS = 5;
    private static final int DB_SOCKET_SECONDS = 30;
    private static final Duration BROKER_RETRY = Duration.ofSeconds(5);

    @Bean
    StepLog stepLog() {
        return new StepLog();
    }

    @Bean
    VideoStore videoStore(Settings settings) {
        Settings.Database db = settings.server().database();
        PGSimpleDataSource database = new PGSimpleDataSource();
        database.setUrl(db.url());
        database.setUser(db.user());
        database.setPassword(db.password());
        database.setCurrentSchema(db.schema());
        database.setConnectTimeout(DB_CONNECT_SECONDS);
        database.setLoginTimeout(DB_CONNECT_SECONDS);
        database.setSocketTimeout(DB_SOCKET_SECONDS);
        database.setApplicationName("mbve");
        // A database that cannot be reached or migrated stops the start with a StoreFailure that names the schema.
        DatabaseSchema.migrate(database, db.schema());
        return new PostgresVideoStore(database, settings.server().workspace().resolve("videos"));
    }

    @Bean
    ScriptWriter scriptWriter(Settings settings) {
        return writer(settings.claude());
    }

    /** The Claude writer of both modes; one retry for a temporary error, within the time budget of one call. */
    public static ScriptWriter writer(Settings.Claude claude) {
        return new ClaudeScriptWriter(claude.apiKey(), new ClaudeScriptWriter.Settings(claude.baseUrl(),
                claude.model(), claude.maxOutputTokens(), claude.timeout(), 1));
    }

    @Bean
    StoryboardUseCase storyboards(VideoStore store, ScriptWriter writer, Settings settings) {
        return new StoryboardService(store, writer,
                new StoryboardService.Limits(settings.maxNoteCharacters(), settings.server().keepFiles()),
                Clock.systemUTC());
    }

    @Bean(destroyMethod = "close")
    ActiveMQConnectionFactory brokerConnections(Settings settings) {
        Settings.Broker broker = settings.server().broker();
        ActiveMQConnectionFactory factory = new ActiveMQConnectionFactory(broker.url());
        if (broker.user() != null) {
            factory.setUser(broker.user());
            factory.setPassword(broker.password());
        }
        factory.setCallTimeout(10_000);
        factory.setConnectionTTL(30_000);
        factory.setInitialConnectAttempts(1);
        factory.setReconnectAttempts(0);
        return factory;
    }

    @Bean
    SnapshotListener snapshotListener(ActiveMQConnectionFactory brokerConnections, StoryboardUseCase storyboards,
            StepLog log, Settings settings) {
        log.start("queue=" + settings.server().broker().queue() + " schema=" + settings.server().database().schema()
                + " model=" + settings.claude().model() + " keepFiles=" + settings.server().keepFiles()
                + " maxNoteCharacters=" + settings.maxNoteCharacters());
        return new SnapshotListener(brokerConnections, settings.server().broker().queue(), storyboards, log,
                BROKER_RETRY);
    }
}
