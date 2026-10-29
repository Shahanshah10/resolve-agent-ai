import { request } from "./client";

export interface ApiInfo {
  application: string;
  status: string;
  timestamp: string;
  message: string;
}

export function getApiInfo(): Promise<ApiInfo> {
  return request("/api/v1/info");
}
