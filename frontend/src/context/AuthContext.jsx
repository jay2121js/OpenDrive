import { Context } from "./useAuth";
import { useState, useEffect, useCallback } from "react";
import { session, signOut } from "../utils/driveApi";
import { toast } from "sonner";
export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  const [loading, setLoading] = useState(true);
  const login = useCallback(async (profile) => {
    // Older Render deployments only return username and avatar.
    if (profile?.id && profile.username) {
      const { id, name, username, avatar } = profile;
      setUser({ id, name, email: username, avatar });
    } else {
      setUser(await session());
    }
  }, []);
  useEffect(() => {
    let live = true;
    const expired = () => setUser(null);
    window.addEventListener("expired", expired);
    if (!new URLSearchParams(location.search).has("code")) {
      session()
        .then((u) => {
          if (live) setUser(u);
        })
        .catch(() => {})
        .finally(() => {
          if (live) setLoading(false);
        });
    } else
      queueMicrotask(() => {
        if (live) setLoading(false);
      });
    return () => {
      live = false;
      window.removeEventListener("expired", expired);
    };
  }, []);
  async function logout() {
    try {
      await signOut();
      localStorage.removeItem("user");
      setUser(null);
      history.replaceState({}, "", location.pathname);
    } catch {
      toast.error("Sign out failed. Please retry.");
    }
  }
  return (
    <Context.Provider value={{ user, login, logout }}>
      {loading ? <div className="waiting">Opening OpenDrive…</div> : children}
    </Context.Provider>
  );
}
