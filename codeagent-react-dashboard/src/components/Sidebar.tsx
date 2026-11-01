import { Bot, ChevronDown, ShieldCheck } from "lucide-react";
import { navigation, type Page } from "../navigation";

export function Sidebar({ page, onPage, username }: { page: Page; onPage: (page: Page) => void; username?: string }) {
  return (
    <aside className="sidebar">
      <div className="brand">
        <div className="brandicon"><Bot size={22} /></div>
        <div><b>CodeAgent <i>AI</i></b><small>ENGINEERING CONTROL</small></div>
      </div>
      <div className="workspace">
        <span className="workspace-icon">S</span>
        <div><b>Shah Labs</b><small>Workspace</small></div>
        <ChevronDown size={15} />
      </div>
      <div className="navlabel">WORKSPACE</div>
      <nav>
        {navigation.map(({ name, icon: Icon, count }) => (
          <button key={name} onClick={() => onPage(name)}
            className={page === name ? "nav active" : "nav"}>
            <Icon size={17} /><span>{name}</span>{count && <small>{count}</small>}
          </button>
        ))}
      </nav>
      <div className="sidebottom">
        <div className="security">
          <ShieldCheck size={18} />
          <div><b>Human approval enabled</b><small>AI proposes. You decide.</small></div>
        </div>
        <div className="profile">
          <span>{username?.slice(0, 2).toUpperCase() ?? "AI"}</span>
            <div><b>{username ?? "Authenticated user"}</b><small>Backend account</small></div>
          <ChevronDown size={14} />
        </div>
      </div>
    </aside>
  );
}
