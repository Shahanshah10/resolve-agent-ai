
package com.shah.codeagent.patch.git;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;

public final class GitProcess {

    private static final long MAX_OUTPUT_SIZE = 2_000_000;
    private static final int MAX_ERROR_LENGTH = 500;

    private GitProcess() {
    }

    public static String run(
            Path directory,
            Duration timeout,
            String... args) {

        Path outputFile = null;
        Process process = null;

        try {
            validateArguments(directory, timeout, args);

            outputFile = Files.createTempFile("codeagent-git-", ".log");

            var command = new ArrayList<String>();
            command.add("git");
            command.addAll(Arrays.asList(args));

            process = new ProcessBuilder(command)
                    .directory(directory.toFile())
                    .redirectErrorStream(true)
                    .redirectOutput(outputFile.toFile())
                    .start();

            boolean completed = process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS);

            if (!completed) {
                terminateProcess(process);
                throw new GitOperationException("Git command timed out after " + timeout + ": " + safeCommand(args));
            }

            long outputSize = Files.size(outputFile);
            if (outputSize > MAX_OUTPUT_SIZE) {
                throw new GitOperationException("Git command output exceeded safety limit.");
            }

            String output = Files.readString(outputFile, StandardCharsets.UTF_8);

            if (process.exitValue() != 0) {
                throw new GitOperationException("Git command failed (" + process.exitValue() + "): " + safeCommand(args) + " | " + sanitize(output));
            }

            return output;

        } catch (IllegalArgumentException exception) {
            if (directory == null || !Files.isDirectory(directory)) {
                throw new GitOperationException("Git executable could not be started.", exception);
            }
            if (timeout == null || timeout.isZero() || timeout.isNegative() || timeout.toMillis() == 0) {
                throw new GitOperationException("Git command timed out.", exception);
            }
            throw new GitOperationException("Git command was invalid.", exception);
        } catch (IOException exception) {
            throw new GitOperationException("Unable to execute Git command.", exception);
        } catch (InterruptedException exception) {
            if (process != null) {
                terminateProcess(process);
            }
            Thread.currentThread().interrupt();
            throw new GitOperationException("Git operation interrupted.", exception);
        } finally {
            if (outputFile != null) {
                try {
                    Files.deleteIfExists(outputFile);
                } catch (IOException ignored) {
                    // Temporary-file cleanup must not hide Git results.
                }
            }
        }
    }

    private static void validateArguments(
            Path directory,
            Duration timeout,
            String... args) {

        if (directory == null
                || !Files.isDirectory(directory)) {
            throw new IllegalArgumentException(
                    "Git working directory does not exist.");
        }

        if (timeout == null
                || timeout.isZero()
                || timeout.isNegative()
                || timeout.toMillis() == 0) {
            throw new IllegalArgumentException(
                    "Git timeout must be greater than zero.");
        }

        if (args == null || args.length == 0) {
            throw new IllegalArgumentException(
                    "Git command arguments are required.");
        }

        for (String arg : args) {
            if (arg == null || arg.isBlank()) {
                throw new IllegalArgumentException(
                        "Git command contains an empty argument.");
            }
        }
    }

    private static void terminateProcess(Process process) {
        process.descendants().forEach(ProcessHandle::destroyForcibly);
        process.destroyForcibly();

        try {
            process.waitFor(2, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    private static String safeCommand(String... args) {
        return String.join(" ", args);
    }

    private static String sanitize(String output) {
        if (output == null || output.isBlank()) {
            return "No Git error details available.";
        }

        String sanitized = output
                .replaceAll("[\\r\\n\\t]+", " ")
                .replaceAll("\\p{Cntrl}", "");

        return sanitized.length() > MAX_ERROR_LENGTH
                ? sanitized.substring(0, MAX_ERROR_LENGTH)
                : sanitized;
    }

    public static class GitOperationException
            extends RuntimeException {

        public GitOperationException(String message) {
            super(message);
        }

        public GitOperationException(
                String message,
                Throwable cause) {
            super(message, cause);
        }
    }
}
