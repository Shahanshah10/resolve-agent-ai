import type { CodeIssue, PatchProposal, Repository } from "../types";
import { request } from "./client";
import { mapIssue, mapPatch } from "./mappers";
import type { BackendIssue, BackendPatchProposal, SpringPage } from "./types";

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
