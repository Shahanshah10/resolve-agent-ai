import { request } from "./client";

export interface DiscoveryFinding {
  ruleId: string;
  title: string;
  description: string;
  filePath: string;
  severity: "CRITICAL" | "HIGH" | "MEDIUM" | "LOW";
  confidence: number;
  evidence: string;
  fingerprint: string;
}

export interface DiscoveryReportAccepted {
  repositoryId: string;
  revision: string;
  source: string;
  submittedFindings: number;
  processedFindings: number;
}

export function submitDiscoveryReport(
  repositoryId: string,
  revision: string,
  source: string,
  findings: DiscoveryFinding[],
): Promise<DiscoveryReportAccepted> {
  return request(`/api/v1/repositories/${encodeURIComponent(repositoryId)}/discovery-reports`, {
    method: "POST",
    body: JSON.stringify({ revision, source, findings }),
  });
}
