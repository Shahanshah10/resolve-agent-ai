package com.shah.codeagent.patch.git;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;

public final class GitProcess {
    private GitProcess() {
    }

    public static String run(Path directory, Duration timeout, String... args) {
        Path outputFile = null;
        try {
            outputFile = Files.createTempFile("codeagent-git-", ".log");
            var command = new java.util.ArrayList<String>();
            command.add("git");
            command.addAll(List.of(args));
            Process process = new ProcessBuilder(command).directory(directory.toFile()).redirectErrorStream(true)
                    .redirectOutput(outputFile.toFile()).start();
            boolean done = process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS);
            if (!done) {
                process.destroyForcibly();
                throw new GitOperationException("Git command timed out.");
            }
            long size = Files.size(outputFile);
            if (size > 2_000_000) throw new GitOperationException("Git command output exceeded safety limit.");
            String text = Files.readString(outputFile, StandardCharsets.UTF_8);
            if (process.exitValue() != 0)
                throw new GitOperationException("Git command failed (" + process.exitValue() + "): " + sanitize(text));
            return text;
        } catch (IOException ex) {
            throw new GitOperationException("Git executable could not be started.");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new GitOperationException("Git operation interrupted.");
        } finally {
            if (outputFile != null) try {
                Files.deleteIfExists(outputFile);
            } catch (IOException ignored) {
            }
        }
    }

    private static String sanitize(String s) {
        return s.length() > 500 ? s.substring(0, 500) : s;
    }

    public static class GitOperationException extends RuntimeException {
        public GitOperationException(String message) {
            super(message);
        }
    }
}
