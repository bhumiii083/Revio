import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { api, qs } from '../api.js';
import { useAuth } from '../auth.jsx';
import { Badge, Card, ErrorBox, Spinner, fmt } from '../components/ui.jsx';

const STATUSES = ['', 'PENDING', 'UNDER_REVIEW', 'CHANGES_REQUESTED', 'APPROVED', 'REJECTED'];

export default function Dashboard() {
  const { user } = useAuth();
  const nav = useNavigate();
  const isDev = user.role === 'DEVELOPER';
  const [status, setStatus] = useState('');
  const [page, setPage] = useState(0);
  const [data, setData] = useState(null);
  const [mine, setMine] = useState(null);
  const [err, setErr] = useState(null);

  useEffect(() => {
    setData(null); setErr(null);
    const url = isDev ? `/submissions/my${qs({ page, size: 10 })}` : `/submissions${qs({ status, page, size: 10 })}`;
    api(url).then(setData).catch(setErr);
  }, [isDev, status, page]);

  useEffect(() => {
    if (!isDev) api('/reviews/my?size=5').then(setMine).catch(() => setMine({ content: [] }));
  }, [isDev]);

  return (
    <>
      <h1 style={{ marginTop: 28 }}>{isDev ? 'My submissions' : 'Review queue'}</h1>
      <Card
        flat
        right={isDev ? <Link className="btn sm" to="/submit">+ New submission</Link> : (
          <select style={{ width: 200 }} value={status} onChange={(e) => { setStatus(e.target.value); setPage(0); }}>
            {STATUSES.map((s) => <option key={s} value={s}>{s ? s.replace(/_/g, ' ') : 'All statuses'}</option>)}
          </select>
        )}
      >
        <ErrorBox err={err} />
        {!data && !err && <Spinner />}
        {data && (
          <>
            <table>
              <thead><tr><th>#</th><th>Title</th><th>Source</th><th>AI</th><th>Status</th><th>Updated</th></tr></thead>
              <tbody>
                {data.content.map((s) => (
                  <tr key={s.id} className="click" onClick={() => nav(`/submissions/${s.id}`)}>
                    <td>{s.id}</td>
                    <td>{s.title}{!isDev && <div className="muted small">{s.developerEmail}</div>}</td>
                    <td className="muted small">{s.source || (s.branchName ? 'github' : 'manual')}{s.branchName ? ` · ${s.branchName}` : ''}</td>
                    <td>{s.aiAssisted ? <Badge v="BOT">AI</Badge> : <span className="muted">—</span>}</td>
                    <td><Badge v={s.status} /></td>
                    <td className="muted small">{fmt(s.updatedAt || s.createdAt)}</td>
                  </tr>
                ))}
                {data.content.length === 0 && <tr><td colSpan="6" className="muted">Nothing here yet.</td></tr>}
              </tbody>
            </table>
            <div className="row" style={{ marginTop: 12 }}>
              <button className="btn sm ghost" disabled={page === 0} onClick={() => setPage(page - 1)}>‹ prev</button>
              <span className="muted small">page {data.page + 1} / {Math.max(1, data.totalPages)} · {data.totalElements} total</span>
              <button className="btn sm ghost" disabled={page + 1 >= data.totalPages} onClick={() => setPage(page + 1)}>next ›</button>
            </div>
          </>
        )}
      </Card>

      {!isDev && mine && (
        <Card title="My recent reviews" flat>
          <table>
            <thead><tr><th>Submission</th><th>Decision</th><th>Coverage</th><th>Receipt</th><th>When</th></tr></thead>
            <tbody>
              {mine.content.map((r) => (
                <tr key={r.id}>
                  <td><Link to={`/submissions/${r.submissionId}`}>#{r.submissionId}</Link></td>
                  <td><Badge v={r.decision} /></td>
                  <td>{r.coveragePct != null ? `${Math.round(r.coveragePct)}%` : '—'}{r.overridden && <> <Badge v="PENDING">override</Badge></>}</td>
                  <td>{r.receiptId ? <Link to={`/verify/${r.receiptId}`}>verify</Link> : <Badge v={r.receiptStatus || 'PENDING'} />}</td>
                  <td className="muted small">{fmt(r.reviewedAt)}</td>
                </tr>
              ))}
              {mine.content.length === 0 && <tr><td colSpan="5" className="muted">No reviews yet.</td></tr>}
            </tbody>
          </table>
        </Card>
      )}
    </>
  );
}
