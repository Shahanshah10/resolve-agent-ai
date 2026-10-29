import { X } from "lucide-react";
import { useState, type FormEvent } from "react";
import { codeAgentApi } from "../api/codeAgentApi";
import { saveCredentials } from "../api/client";
import type { Repository } from "../types";

export function ConnectRepositoryDialog({
  open,
  onClose,
  onConnected,
}: {
  open: boolean;
  onClose: () => void;
  onConnected: (repository: Repository) => void;
}) {
  const [url, setUrl] = useState("");
  const [cron, setCron] = useState("");
  const [username, setUsername] = useState("");
  const [password, setPassword] = useState("");
  const [connecting, setConnecting] = useState(false);
  const [error, setError] = useState("");

  if (!open) return null;

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setConnecting(true);
    setError("");
    try {
      saveCredentials(username, password);
      const repository = await codeAgentApi.connectRepository({
        url: url.trim(),
        scanScheduleCron: cron.trim() || undefined,
        active: true,
      });
      onConnected(repository);
      setUrl("");
      setCron("");
      setPassword("");
      onClose();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Could not connect repository");
    } finally {
      setConnecting(false);
    }
  }

  return (
    <div className="dialogbackdrop" role="presentation" onMouseDown={(event) => {
      if (event.target === event.currentTarget) onClose();
    }}>
      <section className="dialog" role="dialog" aria-modal="true" aria-labelledby="connect-title">
        <div className="dialoghead">
          <div>
            <b id="connect-title">Connect repository</b>
            <p>Register a GitHub repository with CodeAgent AI.</p>
          </div>
          <button className="iconbtn" type="button" aria-label="Close" onClick={onClose}><X size={17} /></button>
        </div>
        <form className="dialogform" onSubmit={submit}>
          <label>Repository URL
            <input required type="url" value={url} onChange={(event) => setUrl(event.target.value)}
              placeholder="https://github.com/org/repository" maxLength={500} />
          </label>
          <label>Scan schedule <span>Optional</span>
            <input value={cron} onChange={(event) => setCron(event.target.value)}
              placeholder="0 0 * * * *" maxLength={100} />
          </label>
          <div className="authfields">
            <label>Backend username
              <input required autoComplete="username" value={username}
                onChange={(event) => setUsername(event.target.value)} />
            </label>
            <label>Backend password
              <input required type="password" autoComplete="current-password" value={password}
                onChange={(event) => setPassword(event.target.value)} />
            </label>
          </div>
          {error && <div className="dialogerror">{error}</div>}
          <div className="dialogactions">
            <button className="btn secondary" type="button" disabled={connecting} onClick={onClose}>Cancel</button>
            <button className="btn primary" type="submit" disabled={connecting || !url.trim()}>
              {connecting ? "Connecting…" : "Connect repository"}
            </button>
          </div>
        </form>
      </section>
    </div>
  );
}
