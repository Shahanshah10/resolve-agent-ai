import type {
  CodeIssue,
  ConnectRepositoryRequest,
  DashboardSummary,
  PatchProposal,
  Repository,
} from "../types";
import { decideApproval as decideBackendApproval } from "./approvals";
import { deriveSummary } from "./dashboard";
import { listIssues, proposeIssuePatch } from "./issues";
import { getValidationJob, listPatchProposals, validatePatchProposal } from "./patches";
import {
  connectRepository,
  getScanJob,
  listRepositories,
  startRepositoryScan,
} from "./repositories";

export const codeAgentApi = {
  summary: async (): Promise<DashboardSummary> => {
    const repositories = await listRepositories();
    const [issues, patches] = await Promise.all([
      listIssues(repositories),
      listPatchProposals(),
    ]);
    return deriveSummary(
      repositories.length,
      issues.filter((issue) => issue.status !== "Resolved").length,
      patches.filter((patch) => patch.status === "Awaiting approval").length,
    );
  },
  repositories: (): Promise<Repository[]> => listRepositories(),
  connectRepository,
  proposeIssuePatch,
  issues: async (): Promise<CodeIssue[]> => {
    const repositories = await listRepositories();
    return listIssues(repositories);
  },
  patches: (): Promise<PatchProposal[]> => listPatchProposals(),
  startScan: (id: string): Promise<{ jobId: string }> => startRepositoryScan(id),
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
  runValidation: async (id: string): Promise<{ jobId: string }> => {
    const job = await validatePatchProposal(id);
    return { jobId: job.jobId };
  },
  getValidationJob,
};
