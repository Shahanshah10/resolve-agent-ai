import { Activity, ArrowRight, ShieldCheck } from "lucide-react";
import type { DashboardSummary, PatchProposal } from "../types";
import { ActivityRows } from "../components/ActivityRows";
import { Tag } from "../components/ui";

export function ApprovalsPage({ patches, open }: { patches: PatchProposal[]; open: () => void }) {
  const pending = patches.filter((patch) => patch.status === "Awaiting approval");
  return (
    <div className="panel"><div className="panelhead"><div><b>Human approval queue</b><p>Every decision is tied to the exact patch hash.</p></div>
      <Tag tone="amber">{pending.length} pending</Tag></div>
      {pending.map((patch) => (
        <div className="approvalrow" key={patch.id}><ShieldCheck /><div><b>{patch.title}</b><p>{patch.id} · {patch.repositoryName} · {patch.patchHash}</p></div>
          <button className="btn secondary" onClick={open}>Review patch <ArrowRight size={14} /></button></div>
      ))}
    </div>
  );
}

export function AuditPage({ summary }: { summary: DashboardSummary }) {
  return (
    <div className="panel"><div className="panelhead"><div><b>Recent activity</b><p>Operational events and review history</p></div><Activity size={17} /></div>
      <ActivityRows summary={summary} /></div>
  );
}
