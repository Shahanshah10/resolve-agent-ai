import type { BackendActivityEvent } from "./types";
import type { DashboardSummary } from "../types";

export function mapActivity(events: BackendActivityEvent[]): DashboardSummary["recentActivity"] {
  return events.map((event) => {
    const path = event.path.toLowerCase();
    const kind = path.includes("/scans") ? "scan"
      : path.includes("/approvals") || path.includes("/reviews") ? "approval"
        : path.includes("patch") || path.includes("pull-requests") ? "patch" : "security";
    return {
      id: event.id,
      title: `${event.method} ${event.path}`,
      detail: `HTTP ${event.status} · ${event.durationMillis} ms`,
      time: event.occurredAt,
      kind,
      actor: event.actor,
      status: event.status,
      correlationId: event.correlationId,
    };
  });
}

export function deriveSummary(
  repositoryCount: number,
  openIssueCount: number,
  patchesAwaitingApproval: number,
  recentActivity: DashboardSummary["recentActivity"] = [],
): DashboardSummary {
  return {
    repositories: repositoryCount,
    openIssues: openIssueCount,
    patchesAwaitingApproval,
    validationSuccessRate: "—",
    recentActivity,
  };
}
