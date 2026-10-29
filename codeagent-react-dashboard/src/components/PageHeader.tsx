import { Plus, RefreshCw } from "lucide-react";
import type { Page } from "../navigation";

export function PageHeader({
  page,
  onRefresh,
  onConnect,
}: {
  page: Page;
  onRefresh: () => void;
  onConnect: () => void;
}) {
  return (
    <div className="pagehead">
      <div>
        <div className="eyebrow"><i /> AI ENGINEERING WORKSPACE</div>
        <h1>{page === "Issues" ? "Issue explorer" : page}<em>.</em></h1>
        <p>Monitor code health, review AI-proposed fixes, and ship with confidence.</p>
      </div>
      <div className="headbuttons">
        <button className="btn secondary" onClick={onRefresh}><RefreshCw size={14} /> Refresh</button>
        <button className="btn primary" onClick={onConnect}><Plus size={15} /> Connect repository</button>
      </div>
    </div>
  );
}
