import { Bot, CheckCircle2, ShieldCheck } from "lucide-react";

export function SettingsPage() {
  return (
    <div className="settingsgrid">
      <div className="panel setting"><Bot size={22} /><h3>Backend connection</h3><p>Set these values in your local .env file.</p>
        <label>Environment key <code>VITE_API_BASE_URL</code></label>
        <p>Configure the running Spring API in <code>.env</code>, then restart Vite.</p></div>
      <div className="panel setting"><ShieldCheck size={22} /><h3>Approval safeguards</h3><p>Keep these controls enforced by the backend.</p>
        {["Authenticated reviewer identity", "Approval bound to exact patch hash", "Isolated validation runner", "Auditable approval decisions"]
          .map((item) => <label key={item}><CheckCircle2 size={15} />{item}</label>)}</div>
    </div>
  );
}
