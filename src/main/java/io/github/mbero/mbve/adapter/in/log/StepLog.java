package io.github.mbero.mbve.adapter.in.log;

import io.github.mbero.mbve.domain.model.StoryboardRun;
import io.github.mbero.mbve.domain.model.Video;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Writes one line per step on the logger {@code mbve.step}. Each line starts with {@code step=} and
 * {@code outcome=}; free text is quoted and kept on one line. A line names notes and reasons, never note text,
 * a storyboard or a key.
 */
public class StepLog {

    private final Logger log;

    public StepLog() {
        this(LoggerFactory.getLogger("mbve.step"));
    }

    StepLog(Logger log) {
        this.log = log;
    }

    /** Logs the start of the server mode with the settings that explain the later lines. */
    public void start(String settings) {
        log.info("step=start outcome=started {}", settings);
    }

    /** Logs a change of the broker connection: {@code connected} or {@code unavailable}. */
    public void broker(String outcome, String queue, String reason) {
        if (reason == null) {
            log.info("step=broker outcome={} queue={}", outcome, queue);
        } else {
            log.warn("step=broker outcome={} queue={} reason={}", outcome, queue, quote(reason));
        }
    }

    /** Logs one snapshot run with its counts, and one line for each video that changed state. */
    public void run(StoryboardRun run) {
        if (StoryboardRun.REFUSED.equals(run.outcome())) {
            refused(run.traceId(), run.detail());
            return;
        }
        long failed = run.count(Video.FAILED);
        String line = "step=video outcome=" + (failed > 0 ? "failed" : "ok") + " traceId=" + quote(run.traceId())
                + " scriptReady=" + run.count(Video.SCRIPT_READY) + " refused=" + run.count(Video.REFUSED)
                + " failed=" + failed + " withdrawn=" + run.count(Video.WITHDRAWN) + " skipped=" + run.skipped();
        if (failed > 0) {
            log.error(line);
        } else {
            log.info(line);
        }
        for (Video video : run.changed()) {
            String detail = "step=storyboard outcome=" + video.state() + " note=" + quote(video.note())
                    + " revision=" + video.revision() + (video.reason() == null ? "" : " reason=" + quote(video.reason()));
            if (Video.FAILED.equals(video.state())) {
                log.error(detail);
            } else if (Video.REFUSED.equals(video.state())) {
                log.warn(detail);
            } else {
                log.info(detail);
            }
        }
    }

    /** Logs a snapshot that is not run: a malformed message, or a snapshot of another version. */
    public void refused(String traceId, String reason) {
        log.warn("step=video outcome=refused traceId={} reason={}", quote(traceId), quote(reason));
    }

    /** Logs a run that failed with an exception; {@code retry} tells whether the broker delivers it again. */
    public void failed(String traceId, int delivery, boolean retry, Throwable failure) {
        log.error("step=video outcome=failed traceId={} delivery={} retry={} error={}", quote(traceId), delivery,
                retry, quote(failure.getClass().getSimpleName() + ": " + failure.getMessage()));
    }

    static String quote(String value) {
        if (value == null) {
            return "-";
        }
        return "\"" + value.replaceAll("[\\r\\n\\t]+", " ").replace("\"", "'").replace("\\", "/") + "\"";
    }
}
