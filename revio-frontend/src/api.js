// Thin API client. Everything goes through the API gateway; the browser never touches MySQL.
const BASE = (import.meta.env.VITE_API_URL || 'http://localhost:9000').replace(/\/$/, '');
const KEY = 'revio.tokens';

export function loadTokens() {
  try { return JSON.parse(localStorage.getItem(KEY)) || null; } catch { return null; }
}
export function saveTokens(t) {
  try { t ? localStorage.setItem(KEY, JSON.stringify(t)) : localStorage.removeItem(KEY); } catch { /* ignore */ }
}

export class ApiError extends Error {
  constructor(status, body) {
    super((body && body.message) || `Request failed (${status})`);
    this.status = status;
    this.code = body && body.code;
    this.fieldErrors = (body && body.fieldErrors) || null;
  }
}

let onAuthLost = () => {};
export function setAuthLostHandler(fn) { onAuthLost = fn; }

let refreshing = null;
async function refreshTokens() {
  const t = loadTokens();
  if (!t || !t.refreshToken) throw new ApiError(401, { message: 'Session expired' });
  if (!refreshing) {
    refreshing = fetch(`${BASE}/auth/refresh`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ refreshToken: t.refreshToken }),
    })
      .then(async (r) => {
        if (!r.ok) throw new ApiError(r.status, await safeJson(r));
        const j = await r.json();
        const next = { accessToken: j.accessToken, refreshToken: j.refreshToken };
        saveTokens(next);
        return next;
      })
      .finally(() => { refreshing = null; });
  }
  return refreshing;
}

async function safeJson(res) {
  try { return await res.json(); } catch { return null; }
}

export async function api(path, { method = 'GET', body, auth = true, retry = true } = {}) {
  const headers = {};
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  const tokens = loadTokens();
  if (auth && tokens && tokens.accessToken) headers.Authorization = `Bearer ${tokens.accessToken}`;

  let res;
  try {
    res = await fetch(`${BASE}${path}`, { method, headers, body: body !== undefined ? JSON.stringify(body) : undefined });
  } catch {
    throw new ApiError(0, { message: `Cannot reach the API at ${BASE}. Is the gateway running?` });
  }

  if (res.status === 401 && auth && retry && tokens && tokens.refreshToken) {
    try {
      await refreshTokens();
      return api(path, { method, body, auth, retry: false });
    } catch {
      saveTokens(null);
      onAuthLost();
      throw new ApiError(401, { message: 'Session expired. Please sign in again.' });
    }
  }
  if (res.status === 204) return null;
  const data = await safeJson(res);
  if (!res.ok) throw new ApiError(res.status, data);
  return data;
}

export const qs = (o) => {
  const p = new URLSearchParams();
  Object.entries(o).forEach(([k, v]) => { if (v !== undefined && v !== null && v !== '') p.set(k, v); });
  const s = p.toString();
  return s ? `?${s}` : '';
};
export const list = (x) => (Array.isArray(x) ? x : (x && x.content) || []);
export { BASE as API_BASE };
