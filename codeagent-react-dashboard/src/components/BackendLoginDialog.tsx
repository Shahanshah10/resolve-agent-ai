import { useState, type FormEvent } from "react";

export function BackendLoginDialog({
  onAuthenticate,
}: {
  onAuthenticate: (username: string, password: string) => Promise<void>;
}) {
  const [username, setUsername] = useState("");
  const [password, setPassword] = useState("");
  const [connecting, setConnecting] = useState(false);
  const [error, setError] = useState("");

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setConnecting(true);
    setError("");
    try {
      await onAuthenticate(username.trim(), password);
      setPassword("");
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Could not sign in.");
    } finally {
      setConnecting(false);
    }
  }

  return (
    <div className="dialogbackdrop" role="presentation">
      <section className="dialog" role="dialog" aria-modal="true" aria-labelledby="login-title">
        <div className="dialoghead">
          <div>
            <b id="login-title">Sign in to ResolveAgent AI</b>
            <p>Enter your backend account to load the dashboard.</p>
          </div>
        </div>
        <form className="dialogform" onSubmit={submit}>
          <label>Backend username
            <input required autoComplete="username" value={username}
              onChange={(event) => setUsername(event.target.value)} />
          </label>
          <label>Backend password
            <input required type="password" autoComplete="current-password" value={password}
              onChange={(event) => setPassword(event.target.value)} />
          </label>
          <p className="loginhelp">Credentials are kept in this tab's session only.</p>
          {error && <div className="dialogerror" role="alert">{error}</div>}
          <div className="dialogactions">
            <button className="btn primary" type="submit" disabled={connecting}>
              {connecting ? "Signing in…" : "Sign in"}
            </button>
          </div>
        </form>
      </section>
    </div>
  );
}
