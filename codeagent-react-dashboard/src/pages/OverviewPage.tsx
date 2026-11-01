import { ArrowRight, ArrowUpRight, Bug, Boxes, CheckCircle2, GitPullRequest, Zap } from "lucide-react";
import type { CodeIssue, DashboardSummary, Repository } from "../types";
import type { Page } from "../navigation";
import { IssueRows } from "../components/IssueRows";
import { RepositoryTable } from "../components/RepositoryTable";
import { Section } from "../components/ui";

export function OverviewPage({
  summary, repositories, issues, filteredRepositories, filteredIssues, busy, scan, openRepository, navigate,
}: {
  summary: DashboardSummary;
  repositories: Repository[];
  issues: CodeIssue[];
  filteredRepositories: Repository[];
  filteredIssues: CodeIssue[];
  busy: string;
  scan: (id: string) => void;
  openRepository: (id: string) => void;
  navigate: (page: Page) => void;
}) {
  const cards = [
    [Boxes, "Connected repositories", summary.repositories, "Live", "Across your workspace", "blue"],
    [Bug, "Open issues", summary.openIssues, "Active findings", "Prioritized by severity", "purple"],
    [GitPullRequest, "Awaiting approval", summary.patchesAwaitingApproval, "Needs review", "Human decision required", "amber"],
    [CheckCircle2, "Validation success rate", summary.validationSuccessRate === "—" ? "—" : `${summary.validationSuccessRate}%`,
      "Per-job results", "See validation details in pull request history", "green"],
  ] as const;

  return <>
    <div className="stats">
      {cards.map(([Icon, label, value, change, caption, tone]) => (
        <div className="stat" key={label}>
          <div className="statlabel">{label}<span className={`staticon ${tone}`}><Icon size={18} /></span></div>
          <div className="statvalue">{value}<small>{change}</small></div><p>{caption}</p>
        </div>
      ))}
    </div>
    <Section title="Repository health" subtitle="Latest scan status across your codebase"
      action="View all repositories" onAction={() => navigate("Repositories")} />
    <div className="panel">
      <div className="panelhead"><div><b>Connected repositories</b><p>Recent scans and unresolved findings</p></div>
        <button className="iconbtn" onClick={() => navigate("Repositories")}><ArrowUpRight size={16} /></button></div>
      <RepositoryTable repositories={filteredRepositories.slice(0, 4)} scan={scan} open={openRepository} busy={busy} />
    </div>
    <div className="lower">
      <div className="panel"><div className="panelhead"><div><b>Priority issues</b><p>Findings that may need attention</p></div>
        <button className="linkbtn" onClick={() => navigate("Issues")}>All issues <ArrowRight size={14} /></button></div>
        <IssueRows issues={filteredIssues.slice(0, 4)} open={() => navigate("Issues")} busy="" /></div>
    </div>
    {summary.patchesAwaitingApproval > 0 && <div className="next">
      <span><Zap size={20} /></span><div><b>{summary.patchesAwaitingApproval} patch proposal(s) awaiting review</b>
        <p>{summary.patchesAwaitingApproval} patch proposal(s) need a human decision.</p></div>
      <button className="btn primary" onClick={() => navigate("Patch review")}>Review patch <ArrowRight size={14} /></button>
    </div>}
  </>;
}
