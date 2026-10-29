import type { DashboardSummary } from "../types";

export function deriveSummary(
  repositoryCount: number,
  openIssueCount: number,
  patchesAwaitingApproval: number,
): DashboardSummary {
  return {
    repositories: repositoryCount,
    openIssues: openIssueCount,
    patchesAwaitingApproval,
    validationSuccessRate: 0,
    recentActivity: [],
  };
}
