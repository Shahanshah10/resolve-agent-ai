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
  | "PR history"
  | "Settings";

export const navigation: Array<{ name: Page; icon: LucideIcon; count?: string }> = [
  { name: "Overview", icon: LayoutDashboard },
  { name: "Repositories", icon: Boxes },
  { name: "Issues", icon: Bug },
  { name: "Patch review", icon: GitPullRequest },
  { name: "Approvals", icon: CheckCircle2 },
  { name: "Audit log", icon: Activity },
  { name: "PR history", icon: GitPullRequest },
  { name: "Settings", icon: Settings2 },
];
