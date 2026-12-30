import { useEffect, useRef, useState } from "react";
import { Cloud, FolderOpen, Star } from "lucide-react";
export default function Login({ onLoginSuccess }) {
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(() =>
    new URLSearchParams(location.search).has("code"),
  );
  const started = useRef(false);
  useEffect(() => {
    if (started.current) return;
    started.current = true;
    const q = new URLSearchParams(location.search);
    if (!q.has("code") && !q.has("error")) return;
    history.replaceState({}, "", location.pathname);
    const state = sessionStorage.getItem("oauthState");
    sessionStorage.removeItem("oauthState");
    async function finish() {
      if (!state || q.get("state") !== state || !q.get("code")) throw Error();
      const res = await fetch(
        (import.meta.env.VITE_API_BASE_URL || "http://localhost:8080") +
          "/google/signin",
        {
          method: "POST",
          credentials: "include",
          body: new URLSearchParams({ code: q.get("code") }),
        },
      );
      if (!res.ok) throw Error();
      await onLoginSuccess(await res.json());
    }
    finish().catch(() => {
      setError(
        "Sign-in failed. Check your connection and allow cookies, then retry.",
      );
      setBusy(false);
    });
  }, [onLoginSuccess]);
  function start() {
    const client_id = import.meta.env.VITE_GOOGLE_CLIENT_ID;
    if (!client_id)
      return setError(
        "Set VITE_GOOGLE_CLIENT_ID in the frontend .env file to enable sign-in.",
      );
    const state = crypto.randomUUID();
    sessionStorage.setItem("oauthState", state);
    const params = new URLSearchParams({
      client_id,
      redirect_uri: import.meta.env.VITE_REDIRECT_URI || location.origin,
      state,
      response_type: "code",
      scope: "openid email profile",
      prompt: "select_account",
    });
    location.assign("https://accounts.google.com/o/oauth2/v2/auth?" + params);
  }
  return (
    <div className="login">
      <section>
        <div className="brand">
          <img src="/mark.svg" />
          OpenDrive
        </div>
        <div className="art">
          <Cloud />
          <FolderOpen />
          <Star />
        </div>
        <h1>Welcome to OpenDrive</h1>
        <p>Sign in to organize your files and folders.</p>
        <button disabled={busy} onClick={start}>
          {busy ? "Signing in…" : "Continue with Google"}
        </button>
        {error && <p role="alert">{error}</p>}
      </section>
    </div>
  );
}
