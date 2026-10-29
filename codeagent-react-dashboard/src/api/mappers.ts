import type { CodeIssue, PatchProposal, Repository } from "../types";
import type { BackendIssue, BackendPatchProposal, BackendRepository } from "./types";

const severity: Record<BackendIssue["severity"], CodeIssue["severity"]> = {
  CRITICAL: "Critical", HIGH: "High", MEDIUM: "Medium", LOW: "Low",
};

export function mapRepository(repository: BackendRepository): Repository {
  return {
    id: repository.id,
    name: repository.name,
    fullName: [repository.owner, repository.name].filter(Boolean).join("/"),
    defaultBranch: repository.defaultBranch,
    status: repository.active ? "Connected" : "Needs attention",
    lastScanAt: repository.lastScheduledScanAt ?? "Never",
    openIssues: 0,
    language: "",
  };
}

export function mapIssue(issue: BackendIssue, repositories: Repository[]): CodeIssue {
  const repository = repositories.find((item) => item.id === issue.repositoryId);
  return {
    id: issue.id,
    repositoryId: issue.repositoryId,
    repositoryName: repository?.fullName ?? issue.repositoryId,
    title: issue.title,
    filePath: issue.filePath,
    severity: severity[issue.severity] ?? "Low",
    status: issue.status === "RESOLVED" ? "Resolved" : issue.status === "PATCH_READY" ? "Patch ready" : "Open",
    category: issue.ruleId,
    detectedAt: issue.lastDiscoveredAt,
  };
}

export function mapPatch(proposal: BackendPatchProposal): PatchProposal {
  const status = proposal.status === "APPROVED" ? "Approved"
    : proposal.status === "REJECTED" ? "Rejected"
    : proposal.status === "VALIDATING" ? "Validating"
    : proposal.status === "PR_CREATED" ? "PR created" : "Awaiting approval";
  return {
    id: proposal.proposalId,
    issueId: proposal.issueId ?? "",
    repositoryId: proposal.repositoryId,
    repositoryName: proposal.repositoryId,
    title: proposal.title,
    status,
    patchHash: proposal.patchHash,
    createdAt: proposal.createdAt,
    reviewer: "",
    filesChanged: 0,
    additions: 0,
    deletions: 0,
    diff: [],
    validation: { status: "Not run", summary: "Ready for validation." },
  };
}
