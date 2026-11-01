import { useMemo } from "react";
import { GitPullRequest } from "lucide-react";
import type { BackendRepositoryPullRequest } from "../api/types";
import type { PatchProposal, Repository } from "../types";

export function ApprovedIssuePullRequestActions({ patches, pullRequests, repositories, createRepositoryPr, busy }: {
  patches: PatchProposal[];
  pullRequests: BackendRepositoryPullRequest[];
  repositories: Repository[];
  createRepositoryPr: (repositoryId: string, proposalIds: string[]) => void;
  busy: string;
}) {
  const approvedByRepository = useMemo(() => {
    const groups = new Map<string, PatchProposal[]>();
    const lockedProposalIds = new Set(pullRequests
      .filter((request) => ["CREATING", "OPEN", "CLOSED", "MERGED"].includes(request.status))
      .flatMap((request) => request.proposalIds));
    for (const patch of patches) {
      if (patch.status === "Approved" && patch.issueId && !lockedProposalIds.has(patch.id)) {
        groups.set(patch.repositoryId, [...(groups.get(patch.repositoryId) ?? []), patch]);
      }
    }
    return [...groups.entries()];
  }, [patches, pullRequests]);

  if (!approvedByRepository.length) return null;

  return <section className="approved-pr-actions" aria-label="Approved issue fixes ready for pull requests">
    <div className="panelhead">
      <div><b>Approved issue fixes</b><p>Create one pull request per repository from all eligible approved fixes.</p></div>
    </div>
    {approvedByRepository.map(([repositoryId, approved]) => {
      const repositoryName = repositories.find((repository) => repository.id === repositoryId)?.fullName ?? repositoryId;
      return <div className="approved-repo" key={repositoryId}>
        <div><b>{repositoryName}</b><small>{approved.length} approved issue fix(es) ready</small></div>
        <button className="btn primary" disabled={!!busy}
          aria-label={`Create PR for all approved fixes in ${repositoryName}`}
          onClick={() => createRepositoryPr(repositoryId, approved.map((patch) => patch.id))}>
          <GitPullRequest size={15} /> Create PR for all approved fixes
        </button>
      </div>;
    })}
  </section>;
}
