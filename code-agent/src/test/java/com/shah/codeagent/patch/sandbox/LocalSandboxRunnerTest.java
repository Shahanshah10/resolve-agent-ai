package com.shah.codeagent.patch.sandbox;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import com.shah.codeagent.patch.config.PatchPipelineProperties;

class LocalSandboxRunnerTest {
    @Test
    void rejectsMissingRepositoryWithoutStartingTestProcesses() {
        SandboxRunner.Result result = new LocalSandboxRunner(new PatchPipelineProperties())
                .runTests(Path.of("target", "does-not-exist"));

        assertFalse(result.passed());
        assertEquals(-1, result.exitCode());
        assertFalse(result.timedOut());
        assertEquals("Repository directory does not exist.", result.output());
    }
}
