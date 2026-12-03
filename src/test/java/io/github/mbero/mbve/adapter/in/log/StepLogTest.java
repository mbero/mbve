package io.github.mbero.mbve.adapter.in.log;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import io.github.mbero.mbve.domain.model.StoryboardRun;
import io.github.mbero.mbve.domain.model.Video;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

class StepLogTest {

    private final ListAppender<ILoggingEvent> events = new ListAppender<>();
    private final StepLog log = new StepLog();

    @BeforeEach
    void capture() {
        Logger logger = (Logger) LoggerFactory.getLogger("mbve.step");
        logger.detachAndStopAllAppenders();
        events.list.clear();
        events.start();
        logger.addAppender(events);
    }

    private List<String> lines() {
        return events.list.stream().map(event -> event.getLevel() + " " + event.getFormattedMessage()).toList();
    }

    private static Video video(String state, String reason) {
        Instant now = Instant.parse("2026-12-03T10:00:00Z");
        return new Video(1, "ai/\"mcp\".md", 2, state, "en", "short", "", null, reason, now, now);
    }

    @Test
    void aRunGivesOneCountLineAndOneLinePerChangedVideoAtTheLevelOfItsOutcome() {
        log.run(new StoryboardRun("t-1", StoryboardRun.OK, null, List.of(video(Video.SCRIPT_READY, null),
                video(Video.REFUSED, "too\nlong"), video(Video.FAILED, "The Claude API answered 529.")), 3));
        assertThat(lines()).containsExactly(
                "ERROR step=video outcome=failed traceId=\"t-1\" scriptReady=1 refused=1 failed=1 withdrawn=0 skipped=3",
                "INFO step=storyboard outcome=script_ready note=\"ai/'mcp'.md\" revision=2",
                "WARN step=storyboard outcome=refused note=\"ai/'mcp'.md\" revision=2 reason=\"too long\"",
                "ERROR step=storyboard outcome=failed note=\"ai/'mcp'.md\" revision=2"
                        + " reason=\"The Claude API answered 529.\"");
    }

    @Test
    void aQuietRunIsInfoAndARefusedRunIsWarn() {
        log.run(new StoryboardRun("t-2", StoryboardRun.OK, null, List.of(), 1));
        log.run(StoryboardRun.refused(null, "the snapshot has schema version 2"));
        assertThat(lines()).containsExactly(
                "INFO step=video outcome=ok traceId=\"t-2\" scriptReady=0 refused=0 failed=0 withdrawn=0 skipped=1",
                "WARN step=video outcome=refused traceId=- reason=\"the snapshot has schema version 2\"");
    }

    @Test
    void startBrokerAndFailureLinesStayOnOneLine() {
        log.start("queue=q");
        log.broker("connected", "q", null);
        log.broker("unavailable", "q", "JMSRuntimeException");
        log.failed("t-3", 2, true, new IllegalStateException("db\r\ndown \\ now"));
        assertThat(events.list).extracting(ILoggingEvent::getLevel)
                .containsExactly(Level.INFO, Level.INFO, Level.WARN, Level.ERROR);
        assertThat(lines()).contains("WARN step=broker outcome=unavailable queue=q reason=\"JMSRuntimeException\"",
                "ERROR step=video outcome=failed traceId=\"t-3\" delivery=2 retry=true"
                        + " error=\"IllegalStateException: db down / now\"");
    }
}
