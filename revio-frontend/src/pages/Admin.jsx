import { useCallback, useEffect, useState } from 'react';
import { api, list } from '../api.js';
import { Badge, Card, ErrorBox, Spinner, fmt, useToast } from '../components/ui.jsx';

function Users() {
  const toast = useToast();
  const [users, setUsers] = useState(null);
  const [err, setErr] = useState(null);
  const [f, setF] = useState({ name: '', email: '', password: '', role: 'REVIEWER', actorType: 'HUMAN' });
  const load = useCallback(() => api('/users').then((x) => setUsers(list(x))).catch(setErr), []);
  useEffect(() => { load(); }, [load]);
  const act = async (fn, msg) => { try { await fn(); toast(msg); load(); } catch (x) { toast(x.message, 'error'); } };
  const set = (k) => (e) => setF({ ...f, [k]: e.target.value });

  return (
    <>
      <Card title="Users" flat>
        <ErrorBox err={err} />
        {!users ? <Spinner /> : (
          <table>
            <thead><tr><th>ID</th><th>Name</th><th>Email</th><th>Role</th><th>Type</th><th>Enabled</th></tr></thead>
            <tbody>
              {users.map((u) => (
                <tr key={u.id}>
                  <td>{u.id}</td><td>{u.name}</td><td>{u.email}</td>
                  <td>
                    <select style={{ width: 140 }} value={u.role} onChange={(e) => act(() => api(`/users/${u.id}/role`, { method: 'PUT', body: { role: e.target.value } }), 'Role updated')}>
                      {['DEVELOPER', 'REVIEWER', 'ADMIN'].map((r) => <option key={r}>{r}</option>)}
                    </select>
                  </td>
                  <td><Badge v={u.actorType || 'HUMAN'}>{u.actorType || 'HUMAN'}</Badge></td>
                  <td><button className={`btn sm ${u.enabled ? '' : 'danger'}`} onClick={() => act(() => api(`/users/${u.id}/enabled`, { method: 'PUT', body: { enabled: !u.enabled } }), 'Updated')}>{u.enabled ? 'enabled' : 'disabled'}</button></td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </Card>
      <Card title="Create user (incl. BOT reviewer accounts)">
        <form onSubmit={(e) => { e.preventDefault(); act(() => api('/users', { method: 'POST', body: f }), 'User created'); }}>
          <div className="grid2">
            <div><label>Name</label><input value={f.name} onChange={set('name')} required /></div>
            <div><label>Email</label><input type="email" value={f.email} onChange={set('email')} required /></div>
            <div><label>Password</label><input type="password" value={f.password} onChange={set('password')} required /></div>
            <div><label>Role</label><select value={f.role} onChange={set('role')}>{['DEVELOPER', 'REVIEWER', 'ADMIN'].map((r) => <option key={r}>{r}</option>)}</select></div>
            <div><label>Actor type</label><select value={f.actorType} onChange={set('actorType')}><option>HUMAN</option><option>BOT</option></select></div>
          </div>
          <div style={{ marginTop: 16 }}><button className="btn">Create</button></div>
        </form>
      </Card>
    </>
  );
}

function Logs() {
  const [data, setData] = useState(null);
  const [page, setPage] = useState(0);
  const [err, setErr] = useState(null);
  useEffect(() => { setData(null); api(`/admin/logs?page=${page}&size=25`).then(setData).catch(setErr); }, [page]);
  return (
    <Card title="Audit log (read-only)" flat>
      <ErrorBox err={err} />
      {!data && !err && <Spinner />}
      {data && (
        <>
          <table>
            <thead><tr><th>When</th><th>Action</th><th>By</th><th>Entity</th><th>Details</th></tr></thead>
            <tbody>{data.content.map((l) => (
              <tr key={l.id}><td className="small muted">{fmt(l.timestamp)}</td><td><Badge v="ACTIVE">{l.action}</Badge></td><td>{l.performedBy}</td><td>{l.entityType} {l.entityId}</td><td className="small muted">{l.details}</td></tr>
            ))}</tbody>
          </table>
          <div className="row" style={{ marginTop: 12 }}>
            <button className="btn sm ghost" disabled={page === 0} onClick={() => setPage(page - 1)}>‹ prev</button>
            <span className="muted small">page {data.page + 1} / {Math.max(1, data.totalPages)}</span>
            <button className="btn sm ghost" disabled={page + 1 >= data.totalPages} onClick={() => setPage(page + 1)}>next ›</button>
          </div>
        </>
      )}
    </Card>
  );
}

function Chain() {
  const [r, setR] = useState(null);
  const [err, setErr] = useState(null);
  const [busy, setBusy] = useState(false);
  const run = async () => { setBusy(true); setErr(null); try { setR(await api('/receipts/admin/chain-verify')); } catch (x) { setErr(x); } finally { setBusy(false); } };
  return (
    <Card title="Receipt chain integrity">
      <p className="muted">Re-checks every receipt: hashes, links and signatures. If anyone edits a row in the database, the first broken receipt is reported.</p>
      <button className="btn" onClick={run} disabled={busy}>{busy ? 'Verifying…' : 'Verify whole chain'}</button>
      <ErrorBox err={err} />
      {r && (
        <p style={{ marginTop: 14 }}>
          <span className="big" style={{ color: r.valid ? 'var(--lime)' : 'var(--red)' }}>{r.valid ? 'CHAIN INTACT' : 'CHAIN BROKEN'}</span><br />
          {r.checked} receipt(s) checked{r.firstFailureSeq != null ? ` · first failure at #${r.firstFailureSeq}` : ''} — {r.message}
        </p>
      )}
    </Card>
  );
}

export default function Admin() {
  const [tab, setTab] = useState('users');
  return (
    <>
      <h1 style={{ marginTop: 28 }}>Admin console</h1>
      <div className="tabs">
        {[['users', 'Users'], ['logs', 'Audit log'], ['chain', 'Receipt chain']].map(([k, l]) => <button key={k} className={`tab ${tab === k ? 'on' : ''}`} onClick={() => setTab(k)}>{l}</button>)}
      </div>
      {tab === 'users' && <Users />}
      {tab === 'logs' && <Logs />}
      {tab === 'chain' && <Chain />}
    </>
  );
}
