import type { CodeIssue, PatchProposal, Repository } from "../types";
import type {
  BackendIssue,
  BackendPatchProposal,
  BackendRepository,
} from "./types";

const severity: Record<BackendIssue["severity"], CodeIssue["severity"]> = {
  CRITICAL: "Critical",
  HIGH: "High",
  MEDIUM: "Medium",
  LOW: "Low",
};

export function mapRepository(repository: BackendRepository): Repository {
  return {
    id: repository.id,
    name: repository.name,
    fullName: [repository.owner, repository.name].filter(Boolean).join("/"),
    canonicalUrl: repository.canonicalUrl,
    defaultBranch: repository.defaultBranch,
    scanScheduleCron: repository.scanScheduleCron ?? null,
    status: repository.active ? "Connected" : "Needs attention",
    lastScanAt: repository.lastScheduledScanAt ?? "Never",
    openIssues: 0,
    language: "",
  };
}

export function mapIssue(
  issue: BackendIssue,
  repositories: Repository[],
): CodeIssue {
  const repository = repositories.find(
    (item) => item.id === issue.repositoryId,
  );
  return {
    id: issue.id,
    repositoryId: issue.repositoryId,
    repositoryName: repository?.fullName ?? issue.repositoryId,
    title: issue.title,
    description: issue.description ?? "",
    filePath: issue.filePath,
    lineNumber: issue.lineNumber ?? null,
    severity: severity[issue.severity] ?? "Low",
    status:
      issue.status === "RESOLVED"
        ? "Resolved"
        : issue.status === "PATCH_READY"
          ? "Patch ready"
          : "Open",
    category: issue.ruleId,
    detectedAt: issue.lastDiscoveredAt,
    reviewDecision: issue.reviewDecision ?? "EXCLUDE",
    reviewComment: issue.reviewComment ?? null,
    locked: issue.locked ?? Boolean(issue.pullRequestId),
    pullRequestNumber: issue.pullRequestNumber ?? null,
    pullRequestUrl: issue.pullRequestUrl ?? null,
    pullRequestStatus: issue.pullRequestStatus ?? null,
    mergeCommitSha: issue.mergeCommitSha ?? null,
    mergedAt: issue.mergedAt ?? null,
  };
}

export function mapPatch(proposal: BackendPatchProposal): PatchProposal {
  const status =
    proposal.status === "APPROVED"
      ? "Approved"
      : proposal.status === "REJECTED"
        ? "Rejected"
        : proposal.status === "VALIDATING"
          ? "Validating"
          : proposal.status === "PR_CREATED"
            ? "PR created"
            : "Awaiting approval";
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

export function parseUnifiedDiff(patch: string): PatchProposal["diff"] {
  const files: PatchProposal["diff"] = [];
  let current: PatchProposal["diff"][number] | undefined;
  let oldLine = 0;
  let newLine = 0;
  let inHunk = false;
  for (const line of patch.split(/\r?\n/)) {
    const header = line.match(/^diff --git a\/(.+) b\/(.+)$/);
    if (header) {
      current = { path: header[2], hunks: [] };
      files.push(current);
      inHunk = false;
      continue;
    }
    if (!current) continue;
    const hunk = line.match(/^@@ -(\d+)(?:,\d+)? \+(\d+)(?:,\d+)? @@/);
    if (hunk) {
      oldLine = Number(hunk[1]);
      newLine = Number(hunk[2]);
      inHunk = true;
      continue;
    }
    if (!inHunk || line.startsWith("\\ No newline")) continue;
    if (line.startsWith("+") && !line.startsWith("+++")) {
      current.hunks.push({
        type: "add",
        text: line.slice(1),
        newLine: newLine++,
      });
    } else if (line.startsWith("-") && !line.startsWith("---")) {
      current.hunks.push({
        type: "remove",
        text: line.slice(1),
        oldLine: oldLine++,
      });
    } else if (line.startsWith(" ")) {
      current.hunks.push({
        type: "context",
        text: line.slice(1),
        oldLine: oldLine++,
        newLine: newLine++,
      });
    }
  }
  return files;
}
