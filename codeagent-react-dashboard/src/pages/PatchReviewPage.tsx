import { useEffect, useState } from "react";
import { Check, CheckCircle2, FileCode2, GitPullRequest, LockKeyhole, Play, X } from "lucide-react";
import type { PatchProposal, Repository } from "../types";
import { Tag } from "../components/ui";
import type { BackendRepositoryPullRequest } from "../api/types";
import { ApprovedIssuePullRequestActions } from "../components/ApprovedIssuePullRequestActions";

export function PatchReviewPage({ patches, pullRequests, repositories, decide, validate, getDiff, createRepositoryPr, busy, back }: {
  patches: PatchProposal[];
  pullRequests: BackendRepositoryPullRequest[];
  repositories: Repository[];
  decide: (id: string, decision: "approve" | "reject") => void;
  validate: (id: string) => void;
  getDiff: (id: string) => Promise<{ diff: PatchProposal["diff"]; explanation: string | null }>;
  createRepositoryPr: (repositoryId: string, proposalIds: string[]) => void;
  busy: string;
  back: () => void;
}) {
  const [selectedId, setSelectedId] = useState(patches[0]?.id ?? "");
  const [diff, setDiff] = useState<PatchProposal["diff"]>([]);
  const [explanation, setExplanation] = useState("");
  const [diffError, setDiffError] = useState("");
  const [diffLoading, setDiffLoading] = useState(false);
  const patch = patches.find((item) => item.id === selectedId) ?? patches[0];

  useEffect(() => {
    if (!patch) {
      setDiff([]);
      setDiffLoading(false);
      return;
    }
    let active = true;
    setDiffLoading(true);
    setDiff([]);
    setExplanation("");
    setDiffError("");
    getDiff(patch.id).then((details) => {
      if (active) {
        setDiff(details.diff);
        setExplanation(details.explanation ?? "");
      }
    }).catch((error: unknown) => {
      if (active) setDiffError(error instanceof Error ? error.message : "Could not load patch diff.");
    }).finally(() => {
      if (active) setDiffLoading(false);
    });
    return () => { active = false; };
  }, [getDiff, patch?.id]);

  if (!patch) return <div className="panel empty">No patch proposals yet. Scan a repository to discover issues.</div>;
  const tone = patch.status === "Approved" ? "green" : patch.status === "Rejected" ? "red" : "amber";
  return (
    <div className="patchlayout">
      <div className="panel patchlist">
        <div className="panelhead"><div><b>Patch proposals</b><p>{patches.length} generated changes</p></div></div>
        <ApprovedIssuePullRequestActions patches={patches} pullRequests={pullRequests} repositories={repositories}
          createRepositoryPr={createRepositoryPr} busy={busy} />
        {patches.map((item) => <button className={`patchchoice ${patch.id === item.id ? "chosen" : ""}`} key={item.id} onClick={() => setSelectedId(item.id)}>
          <small>{item.id}</small><b>{item.title}</b><span>{item.repositoryName} · {item.createdAt}</span>
          <Tag tone={item.status === "Approved" ? "green" : item.status === "Rejected" ? "red" : "amber"}>{item.status}</Tag>
        </button>)}
      </div>
      <div className="patchcontent">
        <div className="panel patchsummary"><button className="backlink" onClick={back}>← All issues</button>
          <div className="patchtitle"><div><small>{patch.id} · {patch.issueId}</small><h2>{patch.title}</h2><p>{patch.repositoryName} / Proposed code change</p></div><Tag tone={tone}>{patch.status}</Tag></div>
          <div className="patchmetrics"><span><FileCode2 size={15} /> <b>{patch.filesChanged}</b> files changed</span>
            <span className="plus">+{patch.additions} additions</span><span className="minus">−{patch.deletions} deletions</span>
            <span><GitPullRequest size={15} /> PR not created</span></div>
        </div>
        <div className="panel explanation"><b>AI fix explanation</b>
          <p>{explanation || "No AI-generated explanation is stored for this proposal."}</p></div>
        <div className="panel diffpanel"><div className="diffhead"><b>Proposed diff</b><span>{diff.length} file(s)</span></div>
          {diffLoading && <p className="muted" role="status">Loading patch diff…</p>}
          {diffError && <p className="notice errornotice">{diffError}</p>}
          {diff.map((file) => <div key={file.path}><div className="filepath"><FileCode2 size={14} /><code>{file.path}</code></div>
            {file.hunks.map((hunk, index) => <div className={`diffline ${hunk.type}`} key={index}><span>{hunk.oldLine ?? ""}</span><span>{hunk.newLine ?? ""}</span>
              <code>{hunk.type === "add" ? "+ " : hunk.type === "remove" ? "− " : "  "}{hunk.text}</code></div>)}</div>)}</div>
        <div className="panel hashpanel"><LockKeyhole size={19} /><div><b>Approval is bound to this exact patch</b>
          <p>Patch hash: <code>{patch.patchHash}</code></p><small>Any patch change must invalidate prior approval. Review the diff and hash before deciding.</small></div></div>
        <div className="panel validation"><div><b>Validation status</b><p>{patch.validation.summary}</p></div>
          <Tag tone={patch.validation.status === "Passed" ? "green" : patch.validation.status === "Failed" ? "red" : "neutral"}>{patch.validation.status}</Tag>
          <div className="validationactions">
            {patch.status === "Awaiting approval" && <><button className="btn danger" disabled={!!busy} onClick={() => decide(patch.id, "reject")}><X size={15} /> Reject patch</button>
              <button className="btn primary" disabled={!!busy} onClick={() => decide(patch.id, "approve")}><Check size={15} /> Approve exact patch</button></>}
            {patch.status === "Approved" && !patch.issueId && <button className="btn primary" disabled={!!busy} onClick={() => validate(patch.id)}><Play size={15} /> Run isolated validation</button>}
            {patch.status === "Approved" && patch.issueId && <span className="muted">Included in the repository PR action above after all compatible patches are approved.</span>}
            {patch.status === "Validating" && <span className="passed"><CheckCircle2 size={16} /> Validation queued</span>}
            {patch.status === "Rejected" && <span className="muted">Rejected. Generate a new proposal to request approval.</span>}
          </div>
        </div>
      </div>
    </div>
  );
}
