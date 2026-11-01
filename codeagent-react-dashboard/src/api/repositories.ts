import type { ConnectRepositoryRequest, Repository } from "../types";
import { request } from "./client";
import { mapRepository } from "./mappers";
import type { BackendRepository, BackendScanJob } from "./types";

const base = "/api/v1/repositories";

export async function listRepositories(): Promise<Repository[]> {
  const repositories = await request<BackendRepository[]>(base);
  return repositories.map(mapRepository);
}

export async function getRepository(id: string): Promise<Repository> {
  return mapRepository(
    await request<BackendRepository>(`${base}/${encodeURIComponent(id)}`),
  );
}

export async function connectRepository(
  input: ConnectRepositoryRequest,
): Promise<Repository> {
  const repository = await request<BackendRepository>(base, {
    method: "POST",
    body: JSON.stringify({
      url: input.url,
      active: input.active,
      ...(input.scanScheduleCron
        ? { scanScheduleCron: input.scanScheduleCron }
        : {}),
    }),
  });
  return mapRepository(repository);
}

export function deactivateRepository(id: string): Promise<void> {
  return request(`${base}/${encodeURIComponent(id)}`, { method: "DELETE" });
}

export async function startRepositoryScan(
  id: string,
): Promise<{ jobId: string }> {
  const job = await request<BackendScanJob>(
    `${base}/${encodeURIComponent(id)}/scans`,
    { method: "POST", headers: { "Idempotency-Key": crypto.randomUUID() } },
  );
  return { jobId: job.id };
}

export async function getScanJob(jobId: string): Promise<BackendScanJob> {
  return request(`/api/v1/scans/${encodeURIComponent(jobId)}`);
}
