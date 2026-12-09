import { useEffect, useState } from "react";
import { AuthContext } from "./auth-context";
import { api, SESSION_EXPIRED_EVENT } from "./api";

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  const [loading, setLoading] = useState(true);
  const [sessionExpired, setSessionExpired] = useState(false);

  // Any API call that gets 401 after login means the server session timed out (30 min idle).
  useEffect(() => {
    const onExpired = () => {
      setSessionExpired(true);
      setUser(null);
    };
    window.addEventListener(SESSION_EXPIRED_EVENT, onExpired);
    return () => window.removeEventListener(SESSION_EXPIRED_EVENT, onExpired);
  }, []);

  // Restore the session after a page refresh
  useEffect(() => {
    api("/api/auth/me")
      .then(setUser)
      .catch(() => setUser(null))
      .finally(() => setLoading(false));
  }, []);

  const login = async (email, password) => {
    const u = await api("/api/auth/login", { method: "POST", body: { email, password } });
    setSessionExpired(false);
    setUser(u);
    return u;
  };

  const register = (data) => api("/api/auth/register", { method: "POST", body: data });

  const updateProfile = async (data) => {
    const updatedUser = await api("/api/auth/profile", { method: "PUT", body: data });
    setUser(updatedUser);
    return updatedUser;
  };

  const changePassword = (data) =>
    api("/api/auth/change-password", { method: "POST", body: data });

  const logout = async () => {
    try { await api("/api/auth/logout", { method: "POST" }); } finally { setUser(null); }
  };

  return (
    <AuthContext.Provider value={{ user, loading, sessionExpired, login, register, updateProfile, changePassword, logout }}>
      {children}
    </AuthContext.Provider>
  );
}
