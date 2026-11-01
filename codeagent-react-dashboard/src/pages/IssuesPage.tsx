import { useMemo, useState } from "react";
import { X } from "lucide-react";
import type { CodeIssue } from "../types";
import { Tag } from "../components/ui";
import type { IssueReviewDecision } from "../api/issues";

export function IssuesPage({ issues, busy, onReview, onGenerate }: {
  issues: CodeIssue[];
  busy: string;
  onReview: (decisions: IssueReviewDecision[]) => Promise<boolean>;
  onGenerate: (issueIds: string[]) => Promise<boolean>;
}) {
  const [selected, setSelected] = useState<Set<string>>(new Set());
  const [includeTargets, setIncludeTargets] = useState<string[]>([]);
  const [comment, setComment] = useState("");
  const [severityFilter, setSeverityFilter] = useState("");
  const [categoryFilter, setCategoryFilter] = useState("");
  const [statusFilter, setStatusFilter] = useState("");
  const [query, setQuery] = useState("");
  const categories = useMemo(() => [...new Set(issues.map((issue) => issue.category))].sort(), [issues]);
  const filtered = issues.filter((issue) =>
    (!query || `${issue.title} ${issue.description} ${issue.repositoryName} ${issue.filePath} ${issue.category}`
      .toLowerCase().includes(query.toLowerCase()))
    && (!severityFilter || issue.severity === severityFilter)
    && (!categoryFilter || issue.category === categoryFilter)
    && (!statusFilter || (statusFilter === "LOCKED" ? issue.locked : issue.reviewDecision === statusFilter)));
  const groups = useMemo(() => {
    const grouped = new Map<string, CodeIssue[]>();
    for (const issue of filtered) grouped.set(issue.repositoryId, [...(grouped.get(issue.repositoryId) ?? []), issue]);
    return [...grouped.entries()];
  }, [filtered]);
  const selectedIssues = issues.filter((issue) => selected.has(issue.id) && !issue.locked);
  const selectedForInclude = selectedIssues.filter((issue) => issue.reviewDecision !== "INCLUDE");
  const selectedForExclude = selectedIssues.filter((issue) => issue.reviewDecision !== "EXCLUDE");
  const selectedIncluded = selectedIssues.filter((issue) => issue.reviewDecision === "INCLUDE");

  function toggleIds(ids: string[], checked: boolean) {
    setSelected((current) => {
      const next = new Set(current);
      for (const id of ids) checked ? next.add(id) : next.delete(id);
      return next;
    });
  }

  async function submitExclusion(issueIds: string[]) {
    if (busy || !issueIds.length) return;
    const applied = await onReview(issueIds.map((issueId) => ({ issueId, decision: "EXCLUDE" })));
    if (applied) {
      setSelected((current) => {
        const next = new Set(current);
        issueIds.forEach((id) => next.delete(id));
        return next;
      });
    }
  }

  async function confirmInclude() {
    if (busy || !includeTargets.length) return;
    const applied = await onReview(includeTargets.map((issueId) => ({
      issueId,
      decision: "INCLUDE",
      comment: comment.trim() || undefined,
    })));
    if (applied) {
      setSelected((current) => {
        const next = new Set(current);
        includeTargets.forEach((id) => next.delete(id));
        return next;
      });
      setIncludeTargets([]);
      setComment("");
    }
  }

  async function generateSelected() {
    if (busy || !selectedIncluded.length) return;
    const generated = await onGenerate(selectedIncluded.map((issue) => issue.id));
    if (generated) {
      setSelected((current) => {
        const next = new Set(current);
        selectedIncluded.forEach((issue) => next.delete(issue.id));
        return next;
      });
    }
  }

  return (
    <div className="panel">
      <div className="panelhead">
        <div><b>Repository issues</b><p>Select multiple issues to review or generate patches in one request.</p></div>
        <Tag>{filtered.length} active issues</Tag>
      </div>
      <div className="panelhead">
        <div className="filterrow">
          <label>Search <input aria-label="Search issues" value={query} onChange={(event) => setQuery(event.target.value)}
            placeholder="Search issues" /></label>
          <label>Severity <select value={severityFilter} onChange={(event) => setSeverityFilter(event.target.value)}>
            <option value="">All</option>{["Critical", "High", "Medium", "Low"].map((item) => <option key={item}>{item}</option>)}
          </select></label>
          <label>Category <select value={categoryFilter} onChange={(event) => setCategoryFilter(event.target.value)}>
            <option value="">All</option>{categories.map((item) => <option key={item}>{item}</option>)}
          </select></label>
          <label>Review <select value={statusFilter} onChange={(event) => setStatusFilter(event.target.value)}>
            <option value="">All</option><option value="INCLUDE">Included</option><option value="EXCLUDE">Excluded</option>
            <option value="DEFER">Deferred</option><option value="LOCKED">Locked to PR</option>
          </select></label>
        </div>
        <button className="btn" onClick={() => toggleIds(filtered.filter((issue) => !issue.locked).map((issue) => issue.id), true)}>
          Select visible
        </button>
      </div>
      <div className="reviewtoolbar">
        <span>{selectedIssues.length} selected</span>
        <button className="btn primary" disabled={!selectedForInclude.length || !!busy}
          onClick={() => { setIncludeTargets(selectedForInclude.map((issue) => issue.id)); setComment(""); }}>
          Include selected
        </button>
        <button className="btn secondary" disabled={!selectedForExclude.length || !!busy}
          onClick={() => void submitExclusion(selectedForExclude.map((issue) => issue.id))}>
          Exclude selected
        </button>
        <button className="btn" disabled={!selectedIncluded.length || !!busy} onClick={() => void generateSelected()}>
          Generate patches for selected ({selectedIncluded.length})
        </button>
        <button className="btn" disabled={!selected.size} onClick={() => setSelected(new Set())}>Clear selection</button>
      </div>

      {groups.map(([repositoryId, repositoryIssues]) => {
        const selectable = repositoryIssues.filter((issue) => !issue.locked).map((issue) => issue.id);
        const checked = selectable.length > 0 && selectable.every((id) => selected.has(id));
        return <section className="issuegroup" key={repositoryId}>
          <div className="panelhead">
            <label><input type="checkbox" aria-label={`Select all ${repositoryIssues[0]?.repositoryName}`}
              checked={checked} disabled={!selectable.length}
              onChange={(event) => toggleIds(selectable, event.target.checked)} />
              <b>{repositoryIssues[0]?.repositoryName}</b></label>
            <Tag>{repositoryIssues.length} issues</Tag>
          </div>
          <div className="issuelist">
            {repositoryIssues.map((issue) => <article className="issuerow workflow-issuerow" key={issue.id}>
              <input aria-label={`Select ${issue.title}`} type="checkbox" checked={selected.has(issue.id)}
                disabled={issue.locked} onChange={(event) => toggleIds([issue.id], event.target.checked)} />
              <div className="issuetext">
                <b>{issue.title}</b>
                <p><Tag tone={issue.severity === "Critical" ? "red" : issue.severity === "High" ? "amber" : "neutral"}>{issue.severity}</Tag>
                  {" "}{issue.category} · <code>{issue.filePath}{issue.lineNumber ? `:${issue.lineNumber}` : ""}</code></p>
                <p>{issue.description || "No description provided."}</p>
                {issue.locked && <p className="lockedissue">
                  {issue.pullRequestUrl ? <a href={issue.pullRequestUrl} target="_blank" rel="noreferrer">
                    Locked to PR #{issue.pullRequestNumber} ({issue.pullRequestStatus})
                  </a> : `Locked to pull request (${issue.pullRequestStatus ?? "creating"})`}
                </p>}
                {issue.reviewDecision === "INCLUDE" && issue.reviewComment && <p className="muted">Include comment: {issue.reviewComment}</p>}
              </div>
              <div className="reviewcontrols">
                <Tag tone={issue.locked ? "neutral" : issue.reviewDecision === "INCLUDE" ? "green"
                  : issue.reviewDecision === "DEFER" ? "amber" : "red"}>
                  {issue.locked ? "PR locked" : issue.reviewDecision === "INCLUDE" ? "Included"
                    : issue.reviewDecision === "DEFER" ? "Deferred" : "Excluded"}
                </Tag>
                <button className="btn primary" disabled={issue.locked || issue.reviewDecision === "INCLUDE" || !!busy}
                  onClick={() => { setIncludeTargets([issue.id]); setComment(""); }}>
                  {issue.reviewDecision === "INCLUDE" ? "Included" : "Include"}
                </button>
                <button className="btn secondary" disabled={issue.locked || issue.reviewDecision === "EXCLUDE" || !!busy}
                  onClick={() => void submitExclusion([issue.id])}>
                  {issue.reviewDecision === "EXCLUDE" ? "Excluded" : "Exclude"}
                </button>
              </div>
            </article>)}
          </div>
        </section>;
      })}
      {!filtered.length && <div className="empty">No matching active issues.</div>}
      {!!includeTargets.length && <div className="dialogbackdrop" role="presentation">
        <section className="dialog" role="dialog" aria-modal="true" aria-labelledby="include-title">
          <div className="dialoghead">
            <div><b id="include-title">Include {includeTargets.length === 1 ? "issue" : `${includeTargets.length} issues`}?</b>
              <p>Reviewers will receive your comment with the generated patch approval request.</p></div>
            <button className="iconbtn" type="button" aria-label="Close" disabled={!!busy}
              onClick={() => { setIncludeTargets([]); setComment(""); }}><X size={17} /></button>
          </div>
          <div className="dialogform">
            <label>Reviewer comment <span>Optional · sent to configured reviewers</span>
              <textarea aria-label="Reviewer comment" maxLength={2000} value={comment}
                onChange={(event) => setComment(event.target.value)} placeholder="Add context for the reviewers" />
            </label>
            <p className="muted">Confirmation includes all selected issues in one review request.</p>
            <div className="dialogactions">
              <button className="btn secondary" disabled={!!busy} onClick={() => {
                setIncludeTargets([]);
                setComment("");
              }}>Cancel</button>
              <button className="btn primary" disabled={!!busy} onClick={() => void confirmInclude()}>
                {busy === "review" ? "Saving…" : "Confirm Include"}
              </button>
            </div>
          </div>
        </section>
      </div>}
    </div>
  );
}
