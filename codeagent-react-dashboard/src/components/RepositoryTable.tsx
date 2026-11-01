import { ArrowUpRight, Play, RefreshCw } from "lucide-react";
import type { Repository } from "../types";
import { Tag } from "./ui";

export function RepositoryTable({
  repositories,
  scan,
  open,
  busy,
}: {
  repositories: Repository[];
  scan: (id: string) => void;
  open: (id: string) => void;
  busy: string;
}) {
  return (
    <div className="tablewrap">
      <table>
        <thead><tr><th>REPOSITORY</th><th>STATUS</th><th>OPEN ISSUES</th><th>LAST SCHEDULED SCAN</th><th>ACTIONS</th></tr></thead>
        <tbody>
          {repositories.map((repository) => (
            <tr key={repository.id}>
              <td><div className="repocell">
                <span className="repologo">GH</span>
                <div><b>{repository.name}</b><small>{repository.fullName}</small></div>
              </div></td>
              <td><Tag tone={repository.status === "Connected" ? "green" : repository.status === "Scanning" ? "blue" : "amber"}>{repository.status}</Tag></td>
              <td>{repository.openIssues}</td>
              <td className="muted">{repository.lastScanAt}</td>
              <td><div className="actions">
                <button className="scanbtn" disabled={busy === repository.id || repository.status === "Scanning"}
                  onClick={() => scan(repository.id)}>
                  {busy === repository.id ? <RefreshCw size={13} /> : <Play size={13} />} Scan
                </button>
                <button className="iconbtn" aria-label={`View ${repository.fullName}`} onClick={() => open(repository.id)}>
                  <ArrowUpRight size={15} />
                </button>
              </div></td>
            </tr>
          ))}
        </tbody>
      </table>
      {!repositories.length && <div className="empty">No matching repositories.</div>}
    </div>
  );
}
