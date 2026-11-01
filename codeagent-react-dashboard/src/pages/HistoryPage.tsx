import { useEffect, useState } from "react";
import type { BackendIssueReviewAudit, BackendRepositoryPullRequest } from "../api/types";
import type { CodeIssue, Repository } from "../types";
import { Tag } from "../components/ui";

export function HistoryPage({ issues, pullRequests, repositories, busy, onRelease, getReviewHistory }: {
  issues: CodeIssue[];
  pullRequests: BackendRepositoryPullRequest[];
  repositories: Repository[];
  busy: string;
  onRelease: (id: string) => void;
  getReviewHistory: (id: string) => Promise<BackendIssueReviewAudit[]>;
}) {
  const [selectedIssue, setSelectedIssue] = useState("");
  const [audit, setAudit] = useState<BackendIssueReviewAudit[]>([]);
  const [auditError, setAuditError] = useState("");

  useEffect(() => {
    if (!selectedIssue) {
      setAudit([]);
      setAuditError("");
      return;
    }
    let active = true;
    getReviewHistory(selectedIssue).then((events) => {
      if (active) {
        setAudit(events);
        setAuditError("");
      }
    }).catch((error: unknown) => {
      if (active) setAuditError(error instanceof Error ? error.message : "Could not load review history.");
    });
    return () => { active = false; };
  }, [getReviewHistory, selectedIssue]);

  function repositoryName(id: string) {
    return repositories.find((repository) => repository.id === id)?.fullName ?? id;
  }

  return <div className="historylayout">
    <section className="panel">
      <div className="panelhead"><div><b>Pull request history</b><p>Closed PRs remain locked until a reviewer releases them; merged issues remain archived.</p></div>
        <Tag>{pullRequests.length} records</Tag></div>
      {pullRequests.map((pr) => <article className="historyrow" key={pr.id}>
        <div><b>{repositoryName(pr.repositoryId)} · {pr.number ? `#${pr.number}` : "PR pending"}</b>
          <p>{pr.issueIds.length} issue(s) · {pr.proposalIds.length} approved patch(es) · {pr.createdAt}</p>
          <Tag tone={pr.status === "MERGED" ? "green" : pr.status === "CLOSED" ? "amber" : pr.status === "FAILED" ? "red" : "neutral"}>
            {pr.status}
          </Tag>
          <p>Tests: {pr.testStatus ?? "NOT_RUN"}{pr.testExitCode !== null ? ` (exit ${pr.testExitCode})` : ""}</p>
          {pr.failureMessage && <p>{pr.failureMessage}</p>}
        </div>
        <div>{pr.url && <a href={pr.url} target="_blank" rel="noreferrer">Open PR</a>}
          {pr.mergeCommitSha && <p>Merge commit <code>{pr.mergeCommitSha}</code></p>}
          {pr.mergedAt && <p>Merged {pr.mergedAt}</p>}
          {(pr.status === "CLOSED" || pr.status === "FAILED") && <button className="btn" disabled={!!busy} onClick={() => onRelease(pr.id)}>Release issue locks</button>}
        </div>
      </article>)}
      {!pullRequests.length && <div className="empty">No pull request history.</div>}
    </section>

    <section className="panel">
      <div className="panelhead"><div><b>Merged issues</b><p>Retained for traceability; removed from the active issue dashboard.</p></div>
        <Tag>{issues.length} archived</Tag></div>
      {issues.map((issue) => <article className="historyrow" key={issue.id}>
        <div><b>{issue.title}</b><p>{issue.repositoryName} · <code>{issue.filePath}{issue.lineNumber ? `:${issue.lineNumber}` : ""}</code></p>
          <p>{issue.description}</p><small>PR #{issue.pullRequestNumber} · {issue.mergedAt}</small></div>
        <div><a href={issue.pullRequestUrl ?? "#"} target="_blank" rel="noreferrer">Pull request</a>
          <button className="btn" onClick={() => setSelectedIssue((current) => current === issue.id ? "" : issue.id)}>
            {selectedIssue === issue.id ? "Hide review audit" : "Review audit"}
          </button></div>
        {selectedIssue === issue.id && <div className="reviewaudit">
          {auditError && <p className="notice errornotice">{auditError}</p>}
          {audit.map((event) => <p key={event.id}><b>{event.decision}</b> by {event.reviewer} · {event.occurredAt}
            {event.comment && <> — {event.comment}</>}</p>)}
          {!auditError && !audit.length && <p>No review audit events.</p>}
        </div>}
      </article>)}
      {!issues.length && <div className="empty">No merged issues yet.</div>}
    </section>
  </div>;
}
