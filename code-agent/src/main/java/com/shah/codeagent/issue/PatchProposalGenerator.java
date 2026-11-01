package com.shah.codeagent.issue;

public interface PatchProposalGenerator {

    String generateUpdatedSource(
            String filePath,
            String sourceCode,
            String issueDescription);

    default GeneratedSource generate(
            String filePath, String sourceCode, String issueDescription) {
        return new GeneratedSource(
                generateUpdatedSource(filePath, sourceCode, issueDescription), "");
    }

    record GeneratedSource(String updatedSource, String explanation) {
    }
}