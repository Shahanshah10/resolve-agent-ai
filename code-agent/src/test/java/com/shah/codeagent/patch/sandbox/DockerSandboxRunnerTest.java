package com.shah.codeagent.patch.sandbox;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import com.shah.codeagent.patch.config.PatchPipelineProperties;

class DockerSandboxRunnerTest {
    @Test
    void reportsActionableErrorWhenDockerExecutableIsUnavailable() throws Exception {
        assumeFalse(dockerExecutableAvailable(), "Avoid invoking an installed Docker daemon from this unit test.");

        SandboxRunner.Result result = new DockerSandboxRunner(new PatchPipelineProperties())
                .runTests(Path.of("."));

        assertFalse(result.passed());
        assertEquals(-1, result.exitCode());
        assertFalse(result.timedOut());
        assertTrue(result.output().contains("Unable to start Docker sandbox"));
    }

    private boolean dockerExecutableAvailable() throws Exception {
        Process process;
        try {
            process = new ProcessBuilder("docker", "--version").start();
        } catch (IOException unavailable) {
            return false;
        }
        try {
            return process.waitFor(5, TimeUnit.SECONDS);
        } finally {
            process.destroyForcibly();
        }
    }
}
