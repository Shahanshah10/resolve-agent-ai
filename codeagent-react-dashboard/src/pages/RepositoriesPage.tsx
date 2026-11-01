import { Plus } from "lucide-react";
import type { Repository } from "../types";
import { RepositoryTable } from "../components/RepositoryTable";
import { Tag } from "../components/ui";

export function RepositoriesPage({ repositories, busy, scan, openRepository, onConnect }: {
  repositories: Repository[];
  busy: string;
  scan: (id: string) => void;
  openRepository: (id: string) => void;
  onConnect: () => void;
}) {
  return (
    <div className="panel">
      <div className="panelhead"><div><b>Connected repositories</b><p>Repositories registered with CodeAgent AI</p></div>
        <div className="panelactions"><Tag tone="green">{repositories.length} repositories</Tag>
          <button className="btn primary" onClick={onConnect}><Plus size={15} /> Connect</button></div></div>
      <RepositoryTable repositories={repositories} scan={scan} open={openRepository} busy={busy} />
    </div>
  );
}
