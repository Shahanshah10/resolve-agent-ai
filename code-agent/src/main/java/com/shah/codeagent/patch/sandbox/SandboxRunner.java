package com.shah.codeagent.patch.sandbox;

import java.nio.file.Path;

public interface SandboxRunner {
    Result runTests(Path repositoryDirectory);

    record Result(boolean passed, int exitCode, String output, boolean timedOut) {
    }
}
