package com.shah.codeagent.issue.api;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record DiscoveryReportRequest(
        @NotBlank @Size(max = 100) String source,
        @NotBlank @Size(max = 100) String revision,
        @NotEmpty @Size(max = 2000) List<@Valid FindingInput> findings) {
    public record FindingInput(
            @NotBlank @Size(max = 300) String ruleId,
            @NotBlank @Size(max = 1000) String title,
            @Size(max = 8000) String description,
            @NotBlank @Size(max = 1000) String filePath,
            @Size(max = 40) String severity,
            @Size(max = 40) String confidence,
            @Size(max = 4000) String evidence,
            @Size(max = 500) String fingerprint,
            @Positive Integer lineNumber) {
        public FindingInput(String ruleId, String title, String description, String filePath,
                            String severity, String confidence, String evidence, String fingerprint) {
            this(ruleId, title, description, filePath, severity, confidence, evidence, fingerprint, null);
        }
    }
}
