
package com.shah.codeagent.patch.sandbox;

import com.shah.codeagent.patch.config.PatchPipelineProperties;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Component
public class LocalSandboxRunner implements SandboxRunner {

    private static final int MAX_OUTPUT_BYTES = 64 * 1024;

    private final PatchPipelineProperties properties;

    public LocalSandboxRunner(PatchPipelineProperties properties) {
        this.properties = properties;
    }

    @Override
    public Result runTests(Path repositoryDirectory) {

        Path log = null;
        Process process = null;

        try {
            if (repositoryDirectory == null
                    || !Files.isDirectory(repositoryDirectory)) {
                return new Result(
                        false, -1,
                        "Repository directory does not exist.",
                        false);
            }

            log = Files.createTempFile(
                    "codeagent-local-test-", ".log");

            List<String> command = List.of(
                    "mvn",
                    "-o",
                    "-B",
                    "-ntp",
                    "test"
            );

            ProcessBuilder builder = new ProcessBuilder(command)
                    .directory(repositoryDirectory.toFile())
                    .redirectErrorStream(true)
                    .redirectOutput(log.toFile());

            // Do not pass GitHub credentials to repository test processes.
            builder.environment().remove("GITHUB_TOKEN");

            process = builder.start();

            boolean completed = process.waitFor(
                    properties.getSandboxTimeout().toMillis(),
                    TimeUnit.MILLISECONDS);

            if (!completed) {
                process.descendants().forEach(ProcessHandle::destroyForcibly);
                process.destroyForcibly();
                process.waitFor(2, TimeUnit.SECONDS);

                return new Result(
                        false,
                        -1,
                        "Maven tests timed out after "
                                + properties.getSandboxTimeout()
                                + "\n" + readOutput(log),
                        true);
            }

            int exitCode = process.exitValue();
            String output = readOutput(log);

            return new Result(
                    exitCode == 0,
                    exitCode,
                    output,
                    false);

        } catch (IOException ex) {

            return new Result(
                    false,
                    -1,
                    "Unable to start local Maven tests: "
                            + ex.getMessage(),
                    false);

        } catch (InterruptedException ex) {
            process.descendants().forEach(ProcessHandle::destroyForcibly);
            process.destroyForcibly();

            Thread.currentThread().interrupt();

            return new Result(
                    false,
                    -1,
                    "Local Maven test execution interrupted.",
                    true);

        } finally {

            if (log != null) {
                try {
                    Files.deleteIfExists(log);
                } catch (IOException ignored) {
                    // Best-effort cleanup.
                }
            }
        }
    }

    private static String readOutput(Path log) throws IOException {

        long size = Files.size(log);

        try (var input = Files.newInputStream(log)) {

            String output = new String(
                    input.readNBytes(MAX_OUTPUT_BYTES),
                    StandardCharsets.UTF_8);

            if (size > MAX_OUTPUT_BYTES) {
                output += "\n[Output truncated at 64 KB]";
            }

            return output;
        }
    }
}
