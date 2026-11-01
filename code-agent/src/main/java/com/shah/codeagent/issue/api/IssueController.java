package com.shah.codeagent.issue.api;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.shah.codeagent.issue.domain.CodeIssue;
import com.shah.codeagent.issue.persistence.CodeIssueRepository;
import com.shah.codeagent.issue.service.IssuePatchProposalService;
import com.shah.codeagent.patch.api.PatchProposalController.PatchProposalResponse;

@RestController
@RequestMapping("/api/v1/issues")
public class IssueController {
    private final CodeIssueRepository issues;
    private final IssuePatchProposalService proposals;

    public IssueController(CodeIssueRepository issues, IssuePatchProposalService proposals) {
        this.issues = issues;
        this.proposals = proposals;
    }

    @PostMapping("/{issueId}/proposal")
    @org.springframework.web.bind.annotation.ResponseStatus(HttpStatus.CREATED)
    public PatchProposalResponse propose(@org.springframework.web.bind.annotation.PathVariable String issueId,
                                         Authentication authentication) throws Exception {
        var proposal = proposals.propose(issueId, authentication.getName());
        return new PatchProposalResponse(proposal.getId(), proposal.getRepositoryId(), proposal.getIssueId(),
                proposal.getSourceRevision(), proposal.getTitle(), proposal.getPatchHash(), proposal.getStatus(),
                proposal.getCreatedAt());
    }

    @GetMapping
    public Page<CodeIssue> list(@RequestParam(required = false) String repositoryId, Pageable pageable) {
        int size = Math.clamp(pageable.getPageSize(), 1, 100);
        Pageable safePage = PageRequest.of(Math.max(0, pageable.getPageNumber()), size,
                Sort.by(Sort.Direction.DESC, "lastDiscoveredAt"));
        return repositoryId == null || repositoryId.isBlank()
                ? issues.findByStatusNotOrStatusIsNull("MERGED", safePage)
                : issues.findByRepositoryIdAndStatusNot(repositoryId, "MERGED", safePage);
    }
}
