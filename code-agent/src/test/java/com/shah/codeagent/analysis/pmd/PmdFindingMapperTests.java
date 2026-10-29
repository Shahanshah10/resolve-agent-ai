package com.shah.codeagent.analysis.pmd;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class PmdFindingMapperTests {
    @Test
    void mapsPmdFindingWithLocationAwareFingerprint() {
        PmdFindingMapper mapper = new PmdFindingMapper();
        PmdFinding finding = new PmdFinding("PMD", "CloseResource", "resource was not closed",
                "src/main/java/App.java", 42, 7, "2");

        var mapped = mapper.map(finding, "repo", "revision");

        assertEquals("PMD:CloseResource", mapped.ruleId());
        assertEquals("CloseResource", mapped.title());
        assertEquals("src/main/java/App.java", mapped.filePath());
        assertEquals("high", mapped.severity());
        assertEquals("high", mapped.confidence());
        assertEquals("PMD", mapped.source());
        assertEquals(64, mapped.externalFingerprint().length());
        assertEquals("resource was not closed (src/main/java/App.java:42:7)", mapped.evidence());
    }

    @Test
    void mapsPmdPriorityToStableSeverity() {
        assertEquals("critical", PmdFindingMapper.mapSeverity("1"));
        assertEquals("high", PmdFindingMapper.mapSeverity("2"));
        assertEquals("medium", PmdFindingMapper.mapSeverity("3"));
        assertEquals("low", PmdFindingMapper.mapSeverity("4"));
        assertEquals("low", PmdFindingMapper.mapSeverity(null));
    }
}
