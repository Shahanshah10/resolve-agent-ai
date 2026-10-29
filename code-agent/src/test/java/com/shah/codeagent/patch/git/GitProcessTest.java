package com.shah.codeagent.patch.git;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

class GitProcessTest {
    @TempDir
    Path directory;

    @Test
    void executesGitCommandAndReturnsCombinedOutput() {
        String version = GitProcess.run(directory, Duration.ofSeconds(10), "--version");
        assertTrue(version.startsWith("git version "));
        assertEquals(0, countDirectoryEntries(directory));
    }

    @Test
    void reportsNonzeroExitAndIncludesCommandOutput() {
        GitProcess.GitOperationException error = assertThrows(GitProcess.GitOperationException.class,
                () -> GitProcess.run(directory, Duration.ofSeconds(10), "--not-a-real-git-option"));
        assertTrue(error.getMessage().contains("Git command failed"));
        assertTrue(error.getMessage().contains("unknown option"));
    }

    @Test
    void forceStopsCommandsThatExceedTimeout() {
        GitProcess.GitOperationException error = assertThrows(GitProcess.GitOperationException.class,
                () -> GitProcess.run(directory, Duration.ZERO, "--version"));
        assertEquals("Git command timed out.", error.getMessage());
    }

    @Test
    void reportsFailureWhenWorkingDirectoryCannotBeUsed() {
        Path nonexistentDirectory = directory.resolve("missing");
        GitProcess.GitOperationException error = assertThrows(GitProcess.GitOperationException.class,
                () -> GitProcess.run(nonexistentDirectory, Duration.ofSeconds(1), "--version"));
        assertEquals("Git executable could not be started.", error.getMessage());
    }

    private static long countDirectoryEntries(Path path) {
        try (var entries = Files.list(path)) {
            return entries.count();
        } catch (java.io.IOException exception) {
            throw new AssertionError(exception);
        }
    }
}
