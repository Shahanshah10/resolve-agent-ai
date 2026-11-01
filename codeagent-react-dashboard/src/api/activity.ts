import { request } from "./client";
import type { BackendActivityEvent, SpringPage } from "./types";

export async function listActivityEvents(page = 0, size = 100): Promise<BackendActivityEvent[]> {
  const params = new URLSearchParams({ page: String(page), size: String(size) });
  const result = await request<SpringPage<BackendActivityEvent>>(`/api/v1/activity?${params}`);
  return result.content;
}
