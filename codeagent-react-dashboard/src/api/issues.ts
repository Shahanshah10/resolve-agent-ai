import type { CodeIssue, PatchProposal, Repository } from "../types";
import { request } from "./client";
import { mapIssue, mapPatch } from "./mappers";
import type {
  BackendIssue,
  BackendPatchProposal,
  BackendProposalGenerationResult,
  BackendRepositoryPullRequest,
  BackendReviewDecisionResult,
  BackendIssueReviewAudit,
  SpringPage,
} from "./types";

export interface IssueReviewDecision {
  issueId: string;
  decision: "INCLUDE" | "EXCLUDE" | "DEFER";
  comment?: string;
}

function idempotencyKey(): string {
  return crypto.randomUUID();
}

export async function listIssues(repositories: Repository[], page = 0, size = 100, repositoryId?: string): Promise<CodeIssue[]> {
  const params = new URLSearchParams({ page: String(page), size: String(size) });
  if (repositoryId) params.set("repositoryId", repositoryId);
  const result = await request<SpringPage<BackendIssue>>(`/api/v1/issues?${params}`);
  return result.content.map((issue) => mapIssue(issue, repositories));
}

export async function proposeIssuePatch(issueId: string): Promise<PatchProposal> {
  const proposal = await request<BackendPatchProposal>(`/api/v1/issues/${encodeURIComponent(issueId)}/proposal`, {
    method: "POST",
  });
  return mapPatch(proposal);
}

export function submitIssueReview(decisions: IssueReviewDecision[]): Promise<BackendReviewDecisionResult[]> {
  return request("/api/v1/issues/reviews", {
    method: "PUT",
    headers: { "Idempotency-Key": idempotencyKey() },
    body: JSON.stringify({ decisions }),
  });
}

export function generateIncludedIssuePatches(issueIds: string[]): Promise<BackendProposalGenerationResult[]> {
  return request("/api/v1/issues/proposals", {
    method: "POST",
    headers: { "Idempotency-Key": idempotencyKey() },
    body: JSON.stringify({ issueIds }),
  });
}

export function createRepositoryPullRequest(
  repositoryId: string,
  proposalIds: string[],
): Promise<BackendRepositoryPullRequest> {
  return request("/api/v1/issues/pull-requests", {
    method: "POST",
    headers: { "Idempotency-Key": idempotencyKey() },
    body: JSON.stringify({ repositoryId, proposalIds }),
  });
}

export function listRepositoryPullRequests(repositoryId: string): Promise<BackendRepositoryPullRequest[]> {
  return request(`/api/v1/issues/pull-requests?repositoryId=${encodeURIComponent(repositoryId)}`);
}

export function releaseRepositoryPullRequest(pullRequestId: string): Promise<BackendRepositoryPullRequest> {
  return request(`/api/v1/issues/pull-requests/${encodeURIComponent(pullRequestId)}/release`, {
    method: "PUT",
  });
}

export async function listMergedIssues(repositories: Repository[]): Promise<CodeIssue[]> {
  const result = await request<SpringPage<BackendIssue>>("/api/v1/issues/merged?page=0&size=100");
  return result.content.map((issue) => mapIssue(issue, repositories));
}

export function listIssueReviewHistory(issueId: string): Promise<BackendIssueReviewAudit[]> {
  return request(`/api/v1/issues/${encodeURIComponent(issueId)}/review-history`);
}
