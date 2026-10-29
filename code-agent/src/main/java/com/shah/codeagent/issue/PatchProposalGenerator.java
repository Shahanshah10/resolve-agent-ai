package com.shah.codeagent.issue;

import com.shah.codeagent.issue.domain.CodeIssue;

public interface PatchProposalGenerator {
    String generate(CodeIssue issue, String sourceText);
}
