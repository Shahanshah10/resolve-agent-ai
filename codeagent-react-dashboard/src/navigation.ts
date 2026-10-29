import type { LucideIcon } from "lucide-react";
import {
  Activity,
  Boxes,
  Bug,
  CheckCircle2,
  GitPullRequest,
  LayoutDashboard,
  Settings2,
} from "lucide-react";

export type Page =
  | "Overview"
  | "Repositories"
  | "Issues"
  | "Patch review"
  | "Approvals"
  | "Audit log"
  | "Settings";

export const navigation: Array<{ name: Page; icon: LucideIcon; count?: string }> = [
  { name: "Overview", icon: LayoutDashboard },
  { name: "Repositories", icon: Boxes },
  { name: "Issues", icon: Bug, count: "26" },
  { name: "Patch review", icon: GitPullRequest, count: "3" },
  { name: "Approvals", icon: CheckCircle2, count: "3" },
  { name: "Audit log", icon: Activity },
  { name: "Settings", icon: Settings2 },
];
