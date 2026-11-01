import { Activity, ArrowRight, ShieldCheck } from "lucide-react";
import type { DashboardSummary, PatchProposal, Repository } from "../types";
import { ActivityRows } from "../components/ActivityRows";
import { Tag } from "../components/ui";
import type { BackendRepositoryPullRequest } from "../api/types";
import { ApprovedIssuePullRequestActions } from "../components/ApprovedIssuePullRequestActions";

export function ApprovalsPage({ patches, pullRequests, repositories, createRepositoryPr, busy, open }: {
  patches: PatchProposal[];
  pullRequests: BackendRepositoryPullRequest[];
  repositories: Repository[];
  createRepositoryPr: (repositoryId: string, proposalIds: string[]) => void;
  busy: string;
  open: () => void;
}) {
  const pending = patches.filter((patch) => patch.status === "Awaiting approval");
  return (
    <div className="approvalspage"><div className="panel"><div className="panelhead"><div><b>Human approval queue</b><p>Every decision is tied to the exact patch hash.</p></div>
      <Tag tone="amber">{pending.length} pending</Tag></div>
      {pending.map((patch) => (
        <div className="approvalrow" key={patch.id}><ShieldCheck /><div><b>{patch.title}</b><p>{patch.id} · {patch.repositoryName} · {patch.patchHash}</p></div>
          <button className="btn secondary" onClick={open}>Review patch <ArrowRight size={14} /></button></div>
      ))}
      {!pending.length && <div className="empty">No patch approvals are waiting.</div>}
    </div>
      <ApprovedIssuePullRequestActions patches={patches} pullRequests={pullRequests} repositories={repositories}
        createRepositoryPr={createRepositoryPr} busy={busy} />
    </div>
  );
}

export function AuditPage({ summary }: { summary: DashboardSummary }) {
  return (
    <div className="panel"><div className="panelhead"><div><b>Recent activity</b><p>Operational events and review history</p></div><Activity size={17} /></div>
      <ActivityRows summary={summary} /></div>
  );
}
