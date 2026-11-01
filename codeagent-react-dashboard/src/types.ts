export type RepoStatus = "Connected" | "Scanning" | "Needs attention";
export type Severity = "Critical" | "High" | "Medium" | "Low";
export type IssueStatus = "Open" | "Analyzing" | "Patch ready" | "Resolved";
export type PatchStatus =
  | "Awaiting approval"
  | "Approved"
  | "Rejected"
  | "Validating"
  | "PR created";
export interface Repository {
  id: string;
  name: string;
  fullName: string;
  canonicalUrl: string;
  defaultBranch: string;
  scanScheduleCron: string | null;
  status: RepoStatus;
  lastScanAt: string;
  openIssues: number;
  language: string;
}

export interface BackendRepository {
  id: string;
  canonicalUrl: string;
  owner: string;
  name: string;
  defaultBranch: string;
  active: boolean;
  scanScheduleCron?: string | null;
  createdAt: string;
  updatedAt: string;
  lastScheduledScanAt?: string | null;
}

export interface ConnectRepositoryRequest {
  url: string;
  scanScheduleCron?: string;
  active: boolean;
}

export interface BasicCredentials {
  username: string;
  password: string;
}
export interface CodeIssue {
  id: string;
  repositoryId: string;
  repositoryName: string;
  title: string;
  description: string;
  filePath: string;
  lineNumber: number | null;
  severity: Severity;
  status: IssueStatus;
  category: string;
  detectedAt: string;
  reviewDecision: "INCLUDE" | "EXCLUDE" | "DEFER" | null;
  reviewComment: string | null;
  locked: boolean;
  pullRequestNumber: number | null;
  pullRequestUrl: string | null;
  pullRequestStatus: string | null;
  mergeCommitSha: string | null;
  mergedAt: string | null;
}
export interface DiffFile {
  path: string;
  hunks: {
    type: "context" | "add" | "remove";
    text: string;
    oldLine?: number;
    newLine?: number;
  }[];
}
export interface PatchProposal {
  id: string;
  issueId: string;
  repositoryId: string;
  repositoryName: string;
  title: string;
  status: PatchStatus;
  patchHash: string;
  createdAt: string;
  reviewer: string;
  filesChanged: number;
  additions: number;
  deletions: number;
  diff: DiffFile[];
  validation: { status: "Not run" | "Passed" | "Failed"; summary: string };
}
export interface DashboardSummary {
  repositories: number;
  openIssues: number;
  patchesAwaitingApproval: number;
  validationSuccessRate: number | "—";
  recentActivity: {
    id: string;
    title: string;
    detail: string;
    time: string;
    kind: "scan" | "patch" | "approval" | "security";
    actor: string;
    status: number;
    correlationId: string;
  }[];
}
