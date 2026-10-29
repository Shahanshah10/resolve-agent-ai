import { useEffect, useMemo, useState } from "react";
import { codeAgentApi } from "./api/codeAgentApi";
import type { CodeIssue, DashboardSummary, PatchProposal, Repository } from "./types";
import type { Page } from "./navigation";
import { Sidebar } from "./components/Sidebar";
import { Topbar } from "./components/Topbar";
import { PageHeader } from "./components/PageHeader";
import { ConnectRepositoryDialog } from "./components/ConnectRepositoryDialog";
import { OverviewPage } from "./pages/OverviewPage";
import { RepositoriesPage } from "./pages/RepositoriesPage";
import { IssuesPage } from "./pages/IssuesPage";
import { PatchReviewPage } from "./pages/PatchReviewPage";
import { ApprovalsPage, AuditPage } from "./pages/SupportingPages";
import { SettingsPage } from "./pages/SettingsPage";

const emptySummary: DashboardSummary = {
  repositories: 0,
  openIssues: 0,
  patchesAwaitingApproval: 0,
  validationSuccessRate: 0,
  recentActivity: [],
};

export default function App() {
  const [page, setPage] = useState<Page>("Overview");
  const [search, setSearch] = useState("");
  const [summary, setSummary] = useState(emptySummary);
  const [repositories, setRepositories] = useState<Repository[]>([]);
  const [issues, setIssues] = useState<CodeIssue[]>([]);
  const [patches, setPatches] = useState<PatchProposal[]>([]);
  const [busy, setBusy] = useState("");
  const [notice, setNotice] = useState("");
  const [error, setError] = useState("");
  const [connectOpen, setConnectOpen] = useState(false);

  async function load() {
    setError("");
    try {
      const [nextSummary, nextRepositories, nextIssues, nextPatches] = await Promise.all([
        codeAgentApi.summary(),
        codeAgentApi.repositories(),
        codeAgentApi.issues(),
        codeAgentApi.patches(),
      ]);
      setSummary(nextSummary);
      setRepositories(nextRepositories);
      setIssues(nextIssues);
      setPatches(nextPatches);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Could not load data");
    }
  }

  useEffect(() => {
    void load();
  }, []);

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

  async function scan(id: string) {
    setBusy(id);
    try {
      const result = await codeAgentApi.startScan(id);
      setNotice(`Scan job ${result.jobId} queued.`);
    } catch (caught) {
      setNotice(caught instanceof Error ? caught.message : "Scan failed");
    } finally {
      setBusy("");
    }
  }

  async function proposeIssuePatch(id: string) {
    setBusy(id);
    try {
      const proposal = await codeAgentApi.proposeIssuePatch(id);
      setPatches((current) => [proposal, ...current.filter((patch) => patch.id !== proposal.id)]);
      setNotice(`Patch proposal ${proposal.id} created and awaiting approval.`);
      setPage("Patch review");
    } catch (caught) {
      setNotice(caught instanceof Error ? caught.message : "Patch proposal failed");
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
      await codeAgentApi.decideApproval(approvalId, token, decision);
      setPatches((current) => current.map((patch) =>
        patch.id === id ? { ...patch, status: decision === "approve" ? "Approved" : "Rejected" } : patch));
      setNotice(`${id} ${decision}d.`);
    } catch (caught) {
      setNotice(caught instanceof Error ? caught.message : "Decision failed");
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
    } catch (caught) {
      setNotice(caught instanceof Error ? caught.message : "Validation failed");
    } finally {
      setBusy("");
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
      <Sidebar page={page} onPage={setPage} />
      <main>
        <Topbar search={search} onSearch={setSearch} />
        <div className="content">
          <PageHeader page={page} onRefresh={() => void load()} onConnect={() => setConnectOpen(true)} />
          {error && <div className="notice">{error}<button onClick={() => void load()}>Retry</button></div>}
          {notice && <div className="notice">{notice}<button onClick={() => setNotice("")}>Dismiss</button></div>}

          {page === "Overview" && <OverviewPage summary={summary} repositories={repositories} issues={issues}
            filteredRepositories={filteredRepositories} filteredIssues={filteredIssues} busy={busy} scan={scan} navigate={setPage} />}
          {page === "Repositories" && <RepositoriesPage repositories={filteredRepositories} busy={busy} scan={scan} onConnect={() => setConnectOpen(true)} />}
          {page === "Issues" && <IssuesPage issues={filteredIssues} propose={proposeIssuePatch} busy={busy} />}
          {page === "Patch review" && <PatchReviewPage patches={patches} decide={decide} validate={validate} busy={busy} back={() => setPage("Issues")} />}
          {page === "Approvals" && <ApprovalsPage patches={patches} open={() => setPage("Patch review")} />}
          {page === "Audit log" && <AuditPage summary={summary} />}
          {page === "Settings" && <SettingsPage />}

          <footer><span>© 2026 CodeAgent AI</span><span>● All actions are auditable</span><span>Detect. Analyze. Fix. Approve. Deliver.</span></footer>
        </div>
      </main>
      <ConnectRepositoryDialog open={connectOpen} onClose={() => setConnectOpen(false)} onConnected={repositoryConnected} />
    </div>
  );
}
