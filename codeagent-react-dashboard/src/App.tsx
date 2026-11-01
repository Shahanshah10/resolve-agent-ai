import { useEffect, useMemo, useRef, useState } from "react";
import { X } from "lucide-react";
import { codeAgentApi } from "./api/codeAgentApi";
import { clearCredentials, getCredentials, saveCredentials } from "./api/client";
import { getApiInfo } from "./api/system";
import type { CodeIssue, DashboardSummary, PatchProposal, Repository } from "./types";
import type { IssueReviewDecision } from "./api/issues";
import type { BackendRepositoryPullRequest } from "./api/types";
import type { Page } from "./navigation";
import { Sidebar } from "./components/Sidebar";
import { Topbar } from "./components/Topbar";
import { PageHeader } from "./components/PageHeader";
import { ConnectRepositoryDialog } from "./components/ConnectRepositoryDialog";
import { BackendLoginDialog } from "./components/BackendLoginDialog";
import { OverviewPage } from "./pages/OverviewPage";
import { RepositoriesPage } from "./pages/RepositoriesPage";
import { IssuesPage } from "./pages/IssuesPage";
import { PatchReviewPage } from "./pages/PatchReviewPage";
import { ApprovalsPage, AuditPage } from "./pages/SupportingPages";
import { SettingsPage } from "./pages/SettingsPage";
import { HistoryPage } from "./pages/HistoryPage";

const emptySummary: DashboardSummary = {
  repositories: 0,
  openIssues: 0,
  patchesAwaitingApproval: 0,
  validationSuccessRate: "—",
  recentActivity: [],
};

export default function App() {
  const [page, setPage] = useState<Page>("Overview");
  const [search, setSearch] = useState("");
  const [summary, setSummary] = useState(emptySummary);
  const [repositories, setRepositories] = useState<Repository[]>([]);
  const [issues, setIssues] = useState<CodeIssue[]>([]);
  const [patches, setPatches] = useState<PatchProposal[]>([]);
  const [mergedIssues, setMergedIssues] = useState<CodeIssue[]>([]);
  const [pullRequests, setPullRequests] = useState<BackendRepositoryPullRequest[]>([]);
  const [busy, setBusy] = useState("");
  const [loading, setLoading] = useState(false);
  const [notice, setNotice] = useState("");
  const [error, setError] = useState("");
  const [connectOpen, setConnectOpen] = useState(false);
  const [selectedRepository, setSelectedRepository] = useState<Repository | null>(null);
  const [confirmDeactivate, setConfirmDeactivate] = useState(false);
  const [authenticated, setAuthenticated] = useState(() => getCredentials() !== null);
  const activePolls = useRef(new Set<string>());

  async function load() {
    setLoading(true);
    setError("");
    try {
      const [nextSummary, nextRepositories, nextIssues, nextPatches, nextMergedIssues] = await Promise.all([
        codeAgentApi.summary(),
        codeAgentApi.repositories(),
        codeAgentApi.issues(),
        codeAgentApi.patches(),
        codeAgentApi.mergedIssues(),
      ]);
      const nextPullRequests = await codeAgentApi.pullRequestHistory(nextRepositories.map((repository) => repository.id));
      const issueCounts = new Map<string, number>();
      for (const issue of nextIssues) issueCounts.set(issue.repositoryId, (issueCounts.get(issue.repositoryId) ?? 0) + 1);
      setSummary(nextSummary);
      setRepositories(nextRepositories.map((repository) => ({
        ...repository,
        openIssues: issueCounts.get(repository.id) ?? 0,
      })));
      setIssues(nextIssues);
      setPatches(nextPatches);
      setMergedIssues(nextMergedIssues);
      setPullRequests(nextPullRequests);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Could not load data");
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    if (authenticated) void load();
  }, []);

  useEffect(() => {
    function requireAuthentication() {
      setAuthenticated(false);
      setError("");
      setNotice("");
    }

    window.addEventListener("codeagent:auth-required", requireAuthentication);
    return () => window.removeEventListener("codeagent:auth-required", requireAuthentication);
  }, []);

  async function authenticate(username: string, password: string) {
    saveCredentials(username, password);
    try {
      await getApiInfo();
    } catch (caught) {
      clearCredentials();
      throw caught;
    }
    setAuthenticated(true);
    setError("");
    await load();
  }

  const filteredRepositories = useMemo(() => {
    const query = search.toLowerCase();
    return repositories.filter((repository) =>
      `${repository.name} ${repository.fullName}`.toLowerCase().includes(query));
  }, [repositories, search]);

  const filteredIssues = useMemo(() => {
    const query = search.toLowerCase();
    return issues.filter((issue) =>
      `${issue.id} ${issue.title} ${issue.repositoryName} ${issue.filePath}`.toLowerCase().includes(query));
  }, [issues, search]);

  async function pollScanJob(repositoryId: string, jobId: string) {
    if (activePolls.current.has(jobId)) return;
    activePolls.current.add(jobId);
    try {
      for (let attempt = 0; attempt < 150; attempt += 1) {
        await new Promise((resolve) => window.setTimeout(resolve, 2000));
        const job = await codeAgentApi.getScanJob(jobId);
        if (job.status === "COMPLETED" || job.status === "FAILED") {
          await load();
          if (job.status === "COMPLETED") {
            setNotice(`Scan completed for ${repositories.find((item) => item.id === repositoryId)?.fullName ?? repositoryId}.`);
          } else {
            setError(`Scan failed: ${job.errorMessage ?? job.errorCode ?? "See scan details."}`);
          }
          return;
        }
      }
      setNotice(`Scan job ${jobId} is still running. Refresh to check its status.`);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Could not retrieve scan status.");
      await load();
    } finally {
      activePolls.current.delete(jobId);
    }
  }

  async function scan(id: string) {
    if (activePolls.current.has(`scan:${id}`)
      || repositories.find((repository) => repository.id === id)?.status === "Scanning") return;
    activePolls.current.add(`scan:${id}`);
    setBusy(id);
    try {
      const result = await codeAgentApi.startScan(id);
      setNotice(`Scan job ${result.jobId} queued.`);
      setRepositories((current) => current.map((repository) =>
        repository.id === id ? { ...repository, status: "Scanning" } : repository));
      void pollScanJob(id, result.jobId);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Scan failed");
    } finally {
      activePolls.current.delete(`scan:${id}`);
      setBusy("");
    }
  }

  async function openRepository(id: string) {
    setBusy(`repository:${id}`);
    setError("");
    try {
      setSelectedRepository(await codeAgentApi.repository(id));
      setConfirmDeactivate(false);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Could not load repository details.");
    } finally {
      setBusy("");
    }
  }

  async function deactivateSelectedRepository() {
    if (!selectedRepository || !confirmDeactivate) return;
    setBusy(`deactivate:${selectedRepository.id}`);
    try {
      await codeAgentApi.deactivateRepository(selectedRepository.id);
      setSelectedRepository(null);
      setConfirmDeactivate(false);
      setNotice(`${selectedRepository.fullName} was deactivated.`);
      await load();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Could not deactivate repository.");
    } finally {
      setBusy("");
    }
  }

  async function reviewIssues(decisions: IssueReviewDecision[]): Promise<boolean> {
    setBusy("review");
    try {
      const results = await codeAgentApi.reviewIssues(decisions);
      const rejected = results.filter((result) => result.status !== "APPLIED");
      await load();
      if (rejected.length) {
        setError(`Applied ${results.length - rejected.length} review decision(s); ${rejected.length} were rejected: ${rejected.map((item) => item.error).join("; ")}`);
        return false;
      }
      setNotice(`${results.length} issue review decision(s) recorded.`);
      return true;
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Could not submit issue review.");
      return false;
    } finally {
      setBusy("");
    }
  }

  async function generateIncludedPatches(issueIds: string[]): Promise<boolean> {
    setBusy("generate");
    try {
      const results = await codeAgentApi.generateIncludedIssuePatches(issueIds);
      const failed = results.filter((result) => result.status === "FAILED" || result.status === "REJECTED");
      const completed = results.filter((result) => result.proposalId);
      await load();
      if (failed.length) setError(`Generated ${completed.length} proposal(s); ${failed.length} failed: ${failed.map((item) => item.error).join("; ")}`);
      else setNotice(`${completed.length} included issue patch proposal(s) are ready for individual approval.`);
      if (completed.length) setPage("Patch review");
      return failed.length === 0;
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Patch generation failed.");
      return false;
    } finally {
      setBusy("");
    }
  }

  async function createRepositoryPr(repositoryId: string, proposalIds: string[]) {
    setBusy(`pr:${repositoryId}`);
    try {
      const result = await codeAgentApi.createRepositoryPullRequest(repositoryId, proposalIds);
      await load();
      if (result.status === "OPEN" && result.url) setNotice(`Created PR #${result.number}: ${result.url}`);
      else setError(`PR creation ${result.status.toLowerCase()}: ${result.failureMessage ?? "No pull request was created."}`);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Pull request creation failed.");
    } finally {
      setBusy("");
    }
  }

  async function releasePullRequest(id: string) {
    setBusy(id);
    try {
      await codeAgentApi.releaseRepositoryPullRequest(id);
      setNotice("Pull request locks released by reviewer.");
      await load();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Could not release pull request locks.");
    } finally {
      setBusy("");
    }
  }

  async function decide(id: string, decision: "approve" | "reject") {
    setBusy(id);
    try {
      const approvalId = window.prompt("Approval ID")?.trim() ?? "";
      const token = window.prompt("Approval token")?.trim() ?? "";
      if (!approvalId || !token) throw new Error("Approval ID and token are required.");
      const approval = await codeAgentApi.getApproval(approvalId);
      if (approval.proposalId !== id) throw new Error("This approval request belongs to a different patch.");
      if (approval.status !== "PENDING") throw new Error("This approval request has already been decided or expired.");
      await codeAgentApi.decideApproval(approvalId, token, decision);
      setNotice(`${id} ${decision}d.`);
      await load();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Decision failed");
    } finally {
      setBusy("");
    }
  }

  async function validate(id: string) {
    setBusy(id);
    try {
      const result = await codeAgentApi.runValidation(id);
      setPatches((current) => current.map((patch) => patch.id === id ? {
        ...patch,
        status: "Validating",
        validation: { status: "Not run", summary: `Validation job ${result.jobId} queued.` },
      } : patch));
      setNotice(`Validation job ${result.jobId} queued.`);
      void pollValidationJob(result.jobId, id);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Validation failed");
    } finally {
      setBusy("");
    }
  }

  async function pollValidationJob(jobId: string, proposalId: string) {
    if (activePolls.current.has(jobId)) return;
    activePolls.current.add(jobId);
    try {
      for (let attempt = 0; attempt < 150; attempt += 1) {
        await new Promise((resolve) => window.setTimeout(resolve, 2000));
        const job = await codeAgentApi.getValidationJob(jobId);
        if (job.status === "PULL_REQUEST_CREATED" || job.status === "FAILED") {
          await load();
          if (job.status === "PULL_REQUEST_CREATED") {
            setNotice(`Pull request created: ${job.pullRequestUrl ?? "see PR history"}.`);
          } else {
            setError(`Validation failed: ${job.failureMessage ?? job.failureCode ?? "See validation details."}`);
          }
          return;
        }
      }
      setNotice(`Validation job ${jobId} is still running. Refresh to check its status.`);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Could not retrieve validation status.");
    } finally {
      activePolls.current.delete(jobId);
    }
  }

  function repositoryConnected(repository: Repository) {
    setRepositories((current) => [repository, ...current.filter((item) => item.id !== repository.id)]);
    setSummary((current) => ({
      ...current,
      repositories: new Set([repository.id, ...repositories.map((item) => item.id)]).size,
    }));
    setNotice(`${repository.fullName} is now connected.`);
  }

  return (
    <div className="shell">
      <Sidebar page={page} onPage={setPage} username={getCredentials()?.username} />
      <main>
        <Topbar search={search} onSearch={setSearch} />
        <div className="content">
          <PageHeader page={page} onRefresh={() => void load()} onConnect={() => setConnectOpen(true)} />
          {loading && <div className="notice" role="status">Loading live backend data…</div>}
          {error && <div className="notice errornotice" role="alert">{error}<button onClick={() => void load()}>Retry</button></div>}
          {notice && <div className="notice">{notice}<button onClick={() => setNotice("")}>Dismiss</button></div>}

          {page === "Overview" && <OverviewPage summary={summary} repositories={repositories} issues={issues}
            filteredRepositories={filteredRepositories} filteredIssues={filteredIssues} busy={busy} scan={scan}
            openRepository={openRepository} navigate={setPage} />}
          {page === "Repositories" && <RepositoriesPage repositories={filteredRepositories} busy={busy} scan={scan}
            openRepository={openRepository} onConnect={() => setConnectOpen(true)} />}
          {page === "Issues" && <IssuesPage issues={filteredIssues} busy={busy}
            onReview={reviewIssues} onGenerate={generateIncludedPatches} />}
          {page === "Patch review" && <PatchReviewPage patches={patches} pullRequests={pullRequests} repositories={repositories} decide={decide}
            validate={validate} getDiff={codeAgentApi.getPatchDiff} createRepositoryPr={createRepositoryPr}
            busy={busy} back={() => setPage("Issues")} />}
          {page === "Approvals" && <ApprovalsPage patches={patches} pullRequests={pullRequests} repositories={repositories}
            createRepositoryPr={createRepositoryPr} busy={busy} open={() => setPage("Patch review")} />}
          {page === "Audit log" && <AuditPage summary={summary} />}
          {page === "PR history" && <HistoryPage issues={mergedIssues} pullRequests={pullRequests}
            repositories={repositories} busy={busy} onRelease={releasePullRequest}
            getReviewHistory={codeAgentApi.issueReviewHistory} />}
          {page === "Settings" && <SettingsPage />}

          <footer><span>© 2026 CodeAgent AI</span><span>● All actions are auditable</span><span>Detect. Analyze. Fix. Approve. Deliver.</span></footer>
        </div>
      </main>
      <ConnectRepositoryDialog open={connectOpen} onClose={() => setConnectOpen(false)} onConnected={repositoryConnected} />
      {selectedRepository && <div className="dialogbackdrop" role="presentation">
        <section className="dialog" role="dialog" aria-modal="true" aria-labelledby="repository-details-title">
          <div className="dialoghead">
            <div><b id="repository-details-title">{selectedRepository.fullName}</b><p>Repository details from the backend</p></div>
            <button className="iconbtn" aria-label="Close repository details" onClick={() => {
              setSelectedRepository(null);
              setConfirmDeactivate(false);
            }}><X size={17} /></button>
          </div>
          <div className="dialogform">
            <p><b>GitHub URL</b><br /><a href={selectedRepository.canonicalUrl} target="_blank" rel="noreferrer">{selectedRepository.canonicalUrl}</a></p>
            <p><b>Default branch</b><br />{selectedRepository.defaultBranch}</p>
            <p><b>Scan schedule</b><br />{selectedRepository.scanScheduleCron ?? "Manual scans only"}</p>
            {confirmDeactivate && <p className="dialogerror">Confirm deactivating this repository? Existing issue and PR history will be retained.</p>}
            <div className="dialogactions">
              {!confirmDeactivate
                ? <button className="btn danger" disabled={selectedRepository.status !== "Connected" || !!busy}
                    onClick={() => setConfirmDeactivate(true)}>Deactivate repository</button>
                : <button className="btn danger" disabled={!!busy} onClick={() => void deactivateSelectedRepository()}>
                    {busy.startsWith("deactivate:") ? "Deactivating…" : "Confirm deactivation"}
                  </button>}
              <button className="btn secondary" onClick={() => {
                setSelectedRepository(null);
                setConfirmDeactivate(false);
              }}>Close</button>
            </div>
          </div>
        </section>
      </div>}
      {!authenticated && <BackendLoginDialog onAuthenticate={authenticate} />}
    </div>
  );
}
