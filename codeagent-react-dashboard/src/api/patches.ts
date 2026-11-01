import type { PatchProposal } from "../types";
import { request } from "./client";
import { mapPatch, parseUnifiedDiff } from "./mappers";
import type { BackendPatchProposal, BackendValidationJob } from "./types";

export async function listPatchProposals(): Promise<PatchProposal[]> {
  const proposals = await request<BackendPatchProposal[]>(
    "/api/v1/patch-proposals",
  );
  return proposals.map(mapPatch);
}

export async function createPatchProposal(
  repositoryId: string,
  title: string,
  patchContent: string,
): Promise<PatchProposal> {
  const proposal = await request<BackendPatchProposal>(
    "/api/v1/patch-proposals",
    {
      method: "POST",
      body: JSON.stringify({ repositoryId, title, patchContent }),
    },
  );
  return mapPatch(proposal);
}

export function validatePatchProposal(
  proposalId: string,
): Promise<BackendValidationJob> {
  return request(
    `/api/v1/patch-proposals/${encodeURIComponent(proposalId)}/validate-and-publish`,
    {
      method: "POST",
    },
  );
}

export async function getPatchDiff(proposalId: string): Promise<{
  diff: PatchProposal["diff"];
  explanation: string | null;
}> {
  const result = await request<{
    patchContent: string;
    aiExplanation: string | null;
  }>(`/api/v1/patch-proposals/${encodeURIComponent(proposalId)}/diff`);
  return {
    diff: parseUnifiedDiff(result.patchContent),
    explanation: result.aiExplanation,
  };
}

export function getValidationJob(jobId: string): Promise<BackendValidationJob> {
  return request(`/api/v1/patch-validation-jobs/${encodeURIComponent(jobId)}`);
}
