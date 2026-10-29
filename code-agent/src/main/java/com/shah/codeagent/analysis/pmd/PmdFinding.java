package com.shah.codeagent.analysis.pmd;

public record PmdFinding(
        String engine,
        String ruleName,
        String description,
        String filePath,
        int line,
        int column,
        String priority
) {
}