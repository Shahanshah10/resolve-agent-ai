package com.shah.codeagent.analysis.pmd;

import java.util.List;

public record PmdAnalysisResult(
        String engine,
        int filesAnalyzed,
        int findingCount,
        List<PmdFinding> findings
) {
    public PmdAnalysisResult {
        findings = List.copyOf(findings);
    }
}