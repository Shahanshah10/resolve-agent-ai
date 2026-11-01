package com.shah.codeagent.issue.ai;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Comparator;
import java.util.stream.Stream;

import com.shah.codeagent.patch.git.GitProcess;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class UnifiedDiffGenerator {

    private final Duration timeout;

    public UnifiedDiffGenerator(
            @Value("${code-agent.patch-ai.diff-timeout:PT20S}")
            Duration timeout) {
        this.timeout = timeout;
    }

    public String generate(
            String filePath,
            String originalSource,
            String updatedSource) {

        validateInputs(filePath, originalSource, updatedSource);

        Path temporaryRepository = null;

        try {
            temporaryRepository = Files.createTempDirectory(
                    "codeagent-diff-");

            // Initialize an isolated Git repository.
            GitProcess.run(
                    temporaryRepository,
                    timeout,
                    "init",
                    "--quiet");

            Path relativePath = Path.of(filePath).normalize();

            Path sourceFile = temporaryRepository.resolve(relativePath);

            Files.createDirectories(sourceFile.getParent());

            // Save original source and add it to the Git index.
            Files.writeString(sourceFile, originalSource);

            GitProcess.run(
                    temporaryRepository,
                    timeout,
                    "add",
                    "--",
                    filePath);

            // Replace working-tree source with AI-generated source.
            Files.writeString(sourceFile, updatedSource);

            // Git calculates correct unified diff headers and line counts.
            String patch = GitProcess.run(
                    temporaryRepository,
                    timeout,
                    "diff",
                    "--no-ext-diff",
                    "--no-renames",
                    "--no-color",
                    "--",
                    filePath);

            if (patch == null || patch.isBlank()) {
                throw new IllegalStateException(
                        "AI generated no source changes.");
            }

            if (!patch.startsWith("diff --git ")) {
                throw new IllegalStateException(
                        "Git did not generate a valid unified diff.");
            }

            return patch;

        } catch (IOException exception) {
            throw new IllegalStateException(
                    "Unable to generate unified Git diff.",
                    exception);
        } finally {
            deleteTemporaryRepository(temporaryRepository);
        }
    }

    private void validateInputs(
            String filePath,
            String originalSource,
            String updatedSource) {

        if (filePath == null || filePath.isBlank()) {
            throw new IllegalArgumentException(
                    "File path is required.");
        }

        Path path = Path.of(filePath);

        if (path.isAbsolute()
                || path.normalize().startsWith("..")
                || path.toString().isBlank()
                || filePath.contains("\\")
                || filePath.contains("\n")
                || filePath.contains("\r")) {
            throw new IllegalArgumentException(
                    "Invalid repository-relative file path.");
        }

        if (originalSource == null || originalSource.isBlank()) {
            throw new IllegalArgumentException(
                    "Original source is required.");
        }

        if (updatedSource == null || updatedSource.isBlank()) {
            throw new IllegalArgumentException(
                    "Updated source is required.");
        }
    }

    private void deleteTemporaryRepository(Path directory) {

        if (directory == null || !Files.exists(directory)) {
            return;
        }

        try (Stream<Path> paths = Files.walk(directory)) {
            paths.sorted(Comparator.reverseOrder())
                    .forEach(path -> {
                        try {
                            Files.deleteIfExists(path);
                        } catch (IOException ignored) {
                            // Cleanup failure must not hide the main result.
                        }
                    });
        } catch (IOException ignored) {
            // Best-effort cleanup.
        }
    }
}
