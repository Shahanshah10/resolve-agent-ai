import { Bug, ShieldAlert, WandSparkles } from "lucide-react";
import type { CodeIssue } from "../types";
import { Tag } from "./ui";

export function IssueRows({ issues, open, busy }: { issues: CodeIssue[]; open: (id: string) => void; busy: string }) {
  return (
    <div className="issuelist">
      {issues.map((issue) => (
        <div className="issuerow" key={issue.id}>
          <span className={`issueicon ${issue.severity === "Critical" ? "critical" : issue.severity === "High" ? "high" : ""}`}>
            {issue.category === "Security" ? <ShieldAlert size={16} /> : <Bug size={16} />}
          </span>
          <div className="issuetext">
            <b>{issue.title}</b>
            <p>{issue.repositoryName} <span>·</span> <code>{issue.filePath.split("/").slice(-1)[0]}</code> <span>·</span> {issue.detectedAt}</p>
          </div>
          <div className="issuebadges">
            <Tag tone={issue.severity === "Critical" ? "red" : issue.severity === "High" ? "amber" : issue.severity === "Medium" ? "blue" : "neutral"}>{issue.severity}</Tag>
            <Tag tone={issue.status === "Patch ready" ? "purple" : issue.status === "Analyzing" ? "blue" : "neutral"}>{issue.status}</Tag>
            <button className="iconbtn" onClick={() => open(issue.id)} disabled={busy === issue.id} aria-label="Generate patch proposal"><WandSparkles size={15} /></button>
          </div>
        </div>
      ))}
      {!issues.length && <div className="empty">No matching issues.</div>}
    </div>
  );
}
