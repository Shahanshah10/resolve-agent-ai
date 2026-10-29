import { CheckCircle2, Clock3, GitPullRequest, RefreshCw, ShieldCheck } from "lucide-react";
import type { DashboardSummary } from "../types";

export function ActivityRows({ summary }: { summary: DashboardSummary }) {
  const icons = { scan: RefreshCw, patch: GitPullRequest, approval: CheckCircle2, security: ShieldCheck };
  return (
    <div className="activitylist">
      {summary.recentActivity.map((activity) => {
        const Icon = icons[activity.kind];
        return (
          <div className="activityrow" key={activity.id}>
            <span className={`activityicon ${activity.kind}`}><Icon size={15} /></span>
            <div><b>{activity.title}</b><p>{activity.detail}</p><small><Clock3 size={11} /> {activity.time}</small></div>
          </div>
        );
      })}
    </div>
  );
}
