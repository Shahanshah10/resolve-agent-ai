import type { CodeIssue } from "../types";
import { IssueRows } from "../components/IssueRows";
import { Tag } from "../components/ui";

export function IssuesPage({ issues, propose, busy }: { issues: CodeIssue[]; propose: (id: string) => void; busy: string }) {
  return (
    <div className="panel">
      <div className="panelhead"><div><b>Detected issues</b><p>Prioritized findings across your repositories</p></div><Tag>{issues.length} issues</Tag></div>
      <IssueRows issues={issues} open={propose} busy={busy} />
    </div>
  );
}
