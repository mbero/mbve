package io.github.mbero.mbve.adapter.out.external;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Runs one external program with a time budget and returns its exit code and text. A program that exceeds the
 * budget is killed together with its child processes. Secret values become {@code ***} in every text that leaves
 * this class, and the program never sees a variable of mbve.
 */
final class ProgramRunner {

    static final String MASK = "***";
    private static final Duration DRAIN = Duration.ofSeconds(10);
    private static final String OWN_PREFIX = "MBVE_";

    /** The outcome of a finished program; both texts are already masked. */
    record Result(int exit, String out, String err) {
    }

    /** The program did not finish: it could not start, ran out of its budget, or its output was lost. */
    static class Failure extends RuntimeException {

        Failure(String message, Throwable cause) {
            super(message, cause);
        }
    }

    /** The program could not be started, for example because it is not installed. */
    static final class NotStarted extends Failure {

        NotStarted(String message, Throwable cause) {
            super(message, cause);
        }
    }

    Result run(List<String> command, Path directory, Duration budget, Map<String, String> extraEnvironment,
            List<String> secrets) {
        ProcessBuilder builder = new ProcessBuilder(command).directory(directory.toFile());
        Map<String, String> environment = builder.environment();
        Map<String, String> child = childEnvironment(environment, extraEnvironment);
        environment.clear();
        environment.putAll(child);
        String what = command.getFirst();
        Process process;
        try {
            process = builder.start();
        } catch (IOException failure) {
            throw new NotStarted(what + " cannot be started: " + mask(failure.getMessage(), secrets), failure);
        }
        try {
            process.getOutputStream().close();
            CompletableFuture<String> out = read(process.getInputStream());
            CompletableFuture<String> err = read(process.getErrorStream());
            if (!process.waitFor(budget.toMillis(), TimeUnit.MILLISECONDS)) {
                kill(process);
                throw new Failure(what + " did not finish within " + budget.toSeconds() + " s and was stopped", null);
            }
            return new Result(process.exitValue(), mask(drain(out, what), secrets), mask(drain(err, what), secrets));
        } catch (IOException failure) {
            kill(process);
            throw new Failure(what + " failed: " + mask(failure.getMessage(), secrets), failure);
        } catch (InterruptedException interrupted) {
            kill(process);
            Thread.currentThread().interrupt();
            throw new Failure(what + " was interrupted", interrupted);
        }
    }

    /** Kills the children first, so that none is left holding the output pipes. */
    private static void kill(Process process) {
        process.descendants().forEach(ProcessHandle::destroyForcibly);
        process.destroyForcibly();
        try {
            process.waitFor(DRAIN.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    /** The inherited environment without the variables of mbve and {@code SPRING_APPLICATION_JSON}, plus the extras. */
    static Map<String, String> childEnvironment(Map<String, String> inherited, Map<String, String> extra) {
        Map<String, String> child = new HashMap<>();
        inherited.forEach((name, value) -> {
            if (!name.toUpperCase(Locale.ROOT).startsWith(OWN_PREFIX) && !name.equals("SPRING_APPLICATION_JSON")) {
                child.put(name, value);
            }
        });
        child.putAll(extra);
        return child;
    }

    private static String drain(CompletableFuture<String> text, String what) {
        try {
            return text.get(DRAIN.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new Failure(what + " was interrupted", interrupted);
        } catch (ExecutionException | TimeoutException failure) {
            throw new Failure("The output of " + what + " could not be read in full", failure);
        }
    }

    static String mask(String text, List<String> secrets) {
        if (text == null) {
            return null;
        }
        String masked = text;
        for (String secret : secrets) {
            if (secret != null && !secret.isBlank()) {
                masked = masked.replace(secret, MASK);
            }
        }
        return masked;
    }

    private static CompletableFuture<String> read(InputStream stream) {
        // One thread for each stream, so that a busy shared pool cannot delay the reader.
        return CompletableFuture.supplyAsync(() -> {
            try (stream) {
                return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        }, runnable -> Thread.ofVirtual().name("program-output").start(runnable));
    }
}
