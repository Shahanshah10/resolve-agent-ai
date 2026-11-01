package com.shah.codeagent.patch.sandbox;

import com.shah.codeagent.patch.config.PatchPipelineProperties;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Runs tests in a resource-limited, network-disabled Docker container.
 */
@Component
public class DockerSandboxRunner implements SandboxRunner {
    private final PatchPipelineProperties properties;

    public DockerSandboxRunner(PatchPipelineProperties properties) {
        this.properties = properties;
    }

    @Override
    public Result runTests(Path repositoryDirectory) {
        Path log = null;
        try {
            log = Files.createTempFile("codeagent-sandbox-", ".log");
            List<String> command = new ArrayList<>(List.of("docker", "run", "--rm", "--network=none",
                    "--cpus=" + properties.getCpuCount(), "--memory=" + properties.getMemoryMb() + "m",
                    "--pids-limit=" + properties.getPidsLimit(), "--read-only",
                    "--security-opt=no-new-privileges", "--cap-drop=ALL",
                    "--tmpfs", "/tmp:rw,noexec,nosuid,size=128m",
                    "--tmpfs", "/workspace/target:rw,nosuid,size=512m",
                    "--volume", repositoryDirectory.toAbsolutePath() + ":/workspace:ro",
                    "--workdir", "/workspace", properties.getSandboxImage(), "mvn", "-o", "-B", "test"));
            Process process = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log.toFile()).start();
            boolean completed = process.waitFor(properties.getSandboxTimeout().toMillis(), TimeUnit.MILLISECONDS);
            if (!completed) {
                process.destroyForcibly();
                process.waitFor(2, TimeUnit.SECONDS);
                return new Result(false, -1, "Sandbox timed out after " + properties.getSandboxTimeout(), true);
            }
            long size = Files.size(log);
            String output;
            try (var in = Files.newInputStream(log)) {
                output = new String(in.readNBytes(64 * 1024), StandardCharsets.UTF_8);
            }
            if (size > 64 * 1024) output += "\n[Output truncated]";
            return new Result(process.exitValue() == 0, process.exitValue(), output, false);
        } catch (IOException ex) {
            return new Result(false, -1, "Unable to start Docker sandbox. Ensure Docker is installed and the configured sandbox image is available.", false);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return new Result(false, -1, "Sandbox execution interrupted.", true);
        } finally {
            if (log != null) try {
                Files.deleteIfExists(log);
            } catch (IOException ignored) {
            }
        }
    }
}
