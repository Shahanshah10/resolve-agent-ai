import type {
  CodeIssue,
  ConnectRepositoryRequest,
  DashboardSummary,
  PatchProposal,
  Repository,
} from "../types";
import { decideApproval as decideBackendApproval, getApproval } from "./approvals";
import { deriveSummary } from "./dashboard";
import { mapActivity } from "./dashboard";
import { listActivityEvents } from "./activity";
import {
  createRepositoryPullRequest,
  generateIncludedIssuePatches,
  listIssueReviewHistory,
  listIssues,
  listMergedIssues,
  listRepositoryPullRequests,
  proposeIssuePatch,
  releaseRepositoryPullRequest,
  submitIssueReview,
} from "./issues";
import {
  getPatchDiff,
  getValidationJob,
  listPatchProposals,
  validatePatchProposal,
} from "./patches";
import {
  connectRepository,
  deactivateRepository,
  getRepository,
  getScanJob,
  listRepositories,
  startRepositoryScan,
} from "./repositories";

export const codeAgentApi = {
  summary: async (): Promise<DashboardSummary> => {
    const repositories = await listRepositories();
    const [issues, patches, activity] = await Promise.all([
      listIssues(repositories),
      listPatchProposals(),
      listActivityEvents(),
    ]);
    return deriveSummary(
      repositories.length,
      issues.filter((issue) => issue.status !== "Resolved").length,
      patches.filter((patch) => patch.status === "Awaiting approval").length,
      mapActivity(activity),
    );
  },
  activity: listActivityEvents,
  repositories: (): Promise<Repository[]> => listRepositories(),
  repository: getRepository,
  deactivateRepository,
  connectRepository,
  proposeIssuePatch,
  reviewIssues: submitIssueReview,
  generateIncludedIssuePatches,
  createRepositoryPullRequest,
  releaseRepositoryPullRequest,
  issues: async (): Promise<CodeIssue[]> => {
    const repositories = await listRepositories();
    return listIssues(repositories);
  },
  mergedIssues: async (): Promise<CodeIssue[]> => {
    const repositories = await listRepositories();
    return listMergedIssues(repositories);
  },
  pullRequestHistory: async (repositoryIds: string[]) => {
    const histories = await Promise.all(
      repositoryIds.map((id) => listRepositoryPullRequests(id)),
    );
    return histories.flat();
  },
  issueReviewHistory: listIssueReviewHistory,
  patches: (): Promise<PatchProposal[]> => listPatchProposals(),
  getPatchDiff,
  startScan: (id: string): Promise<{ jobId: string }> =>
    startRepositoryScan(id),
  getScanJob,
  decideApproval: async (
    approvalId: string,
    token: string,
    decision: "approve" | "reject",
    comment?: string,
  ): Promise<void> => {
    await decideBackendApproval(
      approvalId,
      token,
      decision === "approve" ? "APPROVE" : "REJECT",
      comment,
    );
  },
  getApproval,
  runValidation: async (id: string): Promise<{ jobId: string }> => {
    const job = await validatePatchProposal(id);
    return { jobId: job.jobId };
  },
  getValidationJob,
};
