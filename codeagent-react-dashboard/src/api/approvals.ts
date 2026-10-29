import { request } from "./client";
import type { BackendApproval } from "./types";

export function getApproval(approvalId: string): Promise<BackendApproval> {
  return request(`/api/v1/approvals/${encodeURIComponent(approvalId)}`);
}

export function decideApproval(
  approvalId: string,
  token: string,
  decision: "APPROVE" | "REJECT",
  comment?: string,
): Promise<BackendApproval> {
  return request(`/api/v1/approvals/${encodeURIComponent(approvalId)}/decision`, {
    method: "POST",
    body: JSON.stringify({ token, decision, comment }),
  });
}
