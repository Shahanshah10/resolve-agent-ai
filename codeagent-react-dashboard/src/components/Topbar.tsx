import { Bell, Search, Sparkles } from "lucide-react";

export function Topbar({
  search,
  onSearch,
}: {
  search: string;
  onSearch: (value: string) => void;
}) {
  return (
    <header className="topbar">
      <div className="crumb">
        CodeAgent AI <span>/</span> <b>Control Center</b>
      </div>
      <div className="topactions">
        <label className="search">
          <Search size={15} />
          <input
            placeholder="Search repositories, issues..."
            value={search}
            onChange={(event) => onSearch(event.target.value)}
          />
          <kbd>⌘ K</kbd>
        </label>
        <button className="bell" aria-label="Notifications">
          <Bell size={17} />
          <i />
        </button>
        <span className="divider" />
        <span className="operational">
          <i /> <Sparkles size={14} /> AI systems operational
        </span>
      </div>
    </header>
  );
}
