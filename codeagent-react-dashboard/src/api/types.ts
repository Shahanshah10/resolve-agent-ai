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

export interface BackendIssue {
  id: string;
  repositoryId: string;
  ruleId: string;
  title: string;
  description: string;
  filePath: string;
  severity: "CRITICAL" | "HIGH" | "MEDIUM" | "LOW";
  confidence: string;
  evidence: string;
  source: string;
  fingerprint: string;
  firstDiscoveredAt: string;
  lastDiscoveredAt: string;
  occurrenceCount: number;
  status: string;
}

export interface SpringPage<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  size: number;
  number: number;
}

export interface BackendScanJob {
  id: string;
  repositoryId: string;
  idempotencyKey: string | null;
  trigger: string;
  status: "PENDING" | "RUNNING" | "COMPLETED" | "FAILED";
  attempts: number;
  createdAt: string;
  updatedAt: string;
  errorCode?: string | null;
  errorMessage?: string | null;
  scanId?: string | null;
}

export interface BackendPatchProposal {
  proposalId: string;
  repositoryId: string;
  issueId: string | null;
  sourceRevision: string | null;
  title: string;
  patchHash: string;
  status: string;
  createdAt: string;
}

export interface BackendApproval {
  approvalId: string;
  proposalId: string;
  reviewerUsername: string;
  status: string;
  decision: "APPROVE" | "REJECT" | null;
  patchHash: string;
  expiresAt: string;
  decidedAt: string | null;
}

export interface BackendValidationJob {
  jobId: string;
  proposalId: string;
  status: string;
  approvedPatchHash: string | null;
  branchName: string | null;
  pullRequestUrl: string | null;
  failureCode: string | null;
  failureMessage: string | null;
  requestedBy: string;
  createdAt: string;
  startedAt: string | null;
  finishedAt: string | null;
  attempts: number;
}
