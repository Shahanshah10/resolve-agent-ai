package com.shah.codeagent.analysis.pmd;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PmdAnalysisServiceTest {

    @Test
    void analyzesJavaFilesWithoutMisconfiguredDesignRules(@TempDir Path repository) throws Exception {
        Files.writeString(repository.resolve("Example.java"), """
                package sample;

                public class Example {
                    public void run() {
                        if (true) {
                            if (true) {
                                if (true) {
                                    System.out.println("nested");
                                }
                            }
                        }
                    }
                }
                """);

        PmdAnalysisResult result = new PmdAnalysisService().analyze(repository);

        assertEquals(1, result.filesAnalyzed());
        assertEquals("PMD", result.engine());
        assertTrue(result.findings().stream()
                .anyMatch(finding -> finding.ruleName().equals("AvoidDeeplyNestedIfStmts")));
    }
}
