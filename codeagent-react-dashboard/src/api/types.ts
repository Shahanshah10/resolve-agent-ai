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
  lineNumber?: number | null;
  description?: string | null;
  reviewDecision?: "INCLUDE" | "EXCLUDE" | "DEFER" | null;
  reviewComment?: string | null;
  pullRequestId?: string | null;
  pullRequestNumber?: number | null;
  pullRequestUrl?: string | null;
  pullRequestStatus?: string | null;
  mergeCommitSha?: string | null;
  mergedAt?: string | null;
  locked?: boolean;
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
  status: "PENDING" | "PROCESSING" | "COMPLETED" | "FAILED" | "CANCELLED";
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

export interface BackendRepositoryPullRequest {
  id: string;
  repositoryId: string;
  issueIds: string[];
  proposalIds: string[];
  status: string;
  number: number | null;
  url: string | null;
  mergeCommitSha: string | null;
  mergedAt: string | null;
  createdAt: string;
  failureMessage: string | null;
  testStatus: string | null;
  testExitCode: number | null;
  testTimedOut: boolean | null;
}

export interface BackendReviewDecisionResult {
  issueId: string;
  decision: string;
  status: string;
  error: string | null;
}

export interface BackendIssueReviewAudit {
  id: string;
  issueId: string;
  repositoryId: string;
  decision: string;
  comment: string | null;
  reviewer: string;
  occurredAt: string;
}

export interface BackendProposalGenerationResult {
  issueId: string;
  status: string;
  proposalId: string | null;
  error: string | null;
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
  testsPassed?: boolean | null;
  testExitCode?: number | null;
  testTimedOut?: boolean | null;
}

export interface BackendActivityEvent {
  id: string;
  actor: string;
  method: string;
  path: string;
  status: number;
  durationMillis: number;
  correlationId: string;
  occurredAt: string;
}
