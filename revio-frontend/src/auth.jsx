import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { api, loadTokens, saveTokens, setAuthLostHandler } from './api.js';

const Ctx = createContext(null);
export const useAuth = () => useContext(Ctx);

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  const [ready, setReady] = useState(false);

  const logout = useCallback(async () => {
    const t = loadTokens();
    saveTokens(null);
    setUser(null);
    if (t && t.refreshToken) {
      try { await api('/auth/logout', { method: 'POST', body: { refreshToken: t.refreshToken }, auth: false }); } catch { /* ignore */ }
    }
  }, []);

  useEffect(() => {
    setAuthLostHandler(() => setUser(null));
    (async () => {
      if (loadTokens()) {
        try { setUser(await api('/auth/me')); } catch { saveTokens(null); }
      }
      setReady(true);
    })();
  }, []);

  const login = useCallback(async (email, password) => {
    const r = await api('/auth/login', { method: 'POST', body: { email, password }, auth: false });
    saveTokens({ accessToken: r.accessToken, refreshToken: r.refreshToken });
    setUser(r.user || (await api('/auth/me')));
  }, []);

  const value = useMemo(() => ({ user, ready, login, logout, setUser }), [user, ready, login, logout]);
  return <Ctx.Provider value={value}>{children}</Ctx.Provider>;
}
