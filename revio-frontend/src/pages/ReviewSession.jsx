import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import { api } from '../api.js';
import { Badge, Card, ErrorBox, Spinner, riskClass, useToast } from '../components/ui.jsx';

const TICK_MS = 1000;
const FLUSH_MS = 4000;

function Hunk({ h, dwell, observe }) {
  const ref = useRef(null);
  useEffect(() => observe(ref.current, h.id), [observe, h.id]);
  const viewed = dwell >= h.requiredDwellMs;
  return (
    <div ref={ref} id={`hunk-${h.id}`} className={`hunk ${viewed ? 'viewed' : ''} ${h.riskScore >= 70 ? 'hot' : ''}`}>
      <div className="hunk-h">
        <span>{h.header}</span>
        <span className={`risk ${riskClass(h.riskScore)}`} title={(h.riskReasons || []).join(', ')}>risk {h.riskScore}</span>
        <span className="dwell" style={{ color: viewed ? 'var(--lime)' : 'var(--dim)' }}>
          {viewed ? '✓ viewed' : `${(Math.min(dwell, h.requiredDwellMs) / 1000).toFixed(1)}s / ${(h.requiredDwellMs / 1000).toFixed(1)}s`}
        </span>
      </div>
      <pre className="code">
        {String(h.content || '').split('\n').map((l, i) => (
          <span key={i} className={`ln ${l.startsWith('+') ? 'add' : l.startsWith('-') ? 'del' : l.startsWith('\\') ? 'meta' : ''}`}>{l || ' '}</span>
        ))}
      </pre>
    </div>
  );
}

export default function ReviewSession() {
  const { id } = useParams();
  const [sp, setSp] = useSearchParams();
  const order = sp.get('order') || 'DEPENDENCY';
  const nav = useNavigate();
  const toast = useToast();

  const [session, setSession] = useState(null);
  const [err, setErr] = useState(null);
  const [cov, setCov] = useState(null);
  const [local, setLocal] = useState({}); // hunkId -> dwell ms (server value + what we added)
  const [decision, setDecision] = useState('APPROVED');
  const [summary, setSummary] = useState('');
  const [override, setOverride] = useState('');
  const [result, setResult] = useState(null);
  const [busy, setBusy] = useState(false);
  const [cText, setCText] = useState('');
  const [cType, setCType] = useState('BUG');
  const [cFile, setCFile] = useState('');

  // --- dwell tracking -------------------------------------------------------
  const visible = useRef(new Set());
  const pending = useRef({});
  const els = useRef(new Map());
  const observer = useRef(null);
  const done = useRef(false);

  useEffect(() => {
    observer.current = new IntersectionObserver((entries) => {
      for (const e of entries) {
        const hid = els.current.get(e.target);
        if (hid == null) continue;
        const big = e.intersectionRect.height >= window.innerHeight * 0.4;
        if (e.isIntersecting && (e.intersectionRatio >= 0.4 || big)) visible.current.add(hid);
        else visible.current.delete(hid);
      }
    }, { threshold: [0, 0.2, 0.4, 0.6, 1] });
    return () => observer.current && observer.current.disconnect();
  }, []);

  const observe = useCallback((el, hid) => {
    if (!el || !observer.current) return undefined;
    els.current.set(el, hid);
    observer.current.observe(el);
    return () => { observer.current && observer.current.unobserve(el); els.current.delete(el); visible.current.delete(hid); };
  }, []);

  const flush = useCallback(async () => {
    const ev = Object.entries(pending.current).filter(([, ms]) => ms > 0).map(([hunkId, dwellMs]) => ({ hunkId: Number(hunkId), dwellMs: Math.round(dwellMs) }));
    if (ev.length === 0 || done.current) return;
    pending.current = {};
    try { setCov(await api(`/review-sessions/${id}/events`, { method: 'POST', body: { events: ev } })); }
    catch (x) {
      ev.forEach((e) => { pending.current[e.hunkId] = (pending.current[e.hunkId] || 0) + e.dwellMs; });
      if (x.status === 409 || x.status === 410) done.current = true;
    }
  }, [id]);

  useEffect(() => {
    const tick = setInterval(() => {
      if (done.current || document.visibilityState !== 'visible' || !document.hasFocus()) return;
      const add = {};
      visible.current.forEach((hid) => { add[hid] = TICK_MS; pending.current[hid] = (pending.current[hid] || 0) + TICK_MS; });
      if (Object.keys(add).length) setLocal((p) => { const n = { ...p }; for (const k in add) n[k] = (n[k] || 0) + add[k]; return n; });
    }, TICK_MS);
    const fl = setInterval(flush, FLUSH_MS);
    return () => { clearInterval(tick); clearInterval(fl); flush(); };
  }, [flush]);

  // --- load -----------------------------------------------------------------
  useEffect(() => {
    setErr(null);
    api(`/review-sessions/${id}?order=${order}`).then((s) => {
      setSession(s); setCov(s.coverage);
      setLocal((p) => {
        const n = { ...p };
        s.files.forEach((f) => f.hunks.forEach((h) => { n[h.id] = Math.max(n[h.id] || 0, h.dwellMs || 0); }));
        return n;
      });
    }).catch(setErr);
  }, [id, order]);

  const hunks = useMemo(() => (session ? session.files.flatMap((f) => f.hunks) : []), [session]);
  const stats = useMemo(() => {
    let tot = 0, seen = 0;
    hunks.forEach((h) => { tot += h.changedLines; if ((local[h.id] || 0) >= h.requiredDwellMs) seen += h.changedLines; });
    return { pct: tot ? (seen / tot) * 100 : 100 };
  }, [hunks, local]);

  if (err) return <><ErrorBox err={err} /><Link to="/">Back</Link></>;
  if (!session) return <Spinner />;

  const policy = session.policy;
  const serverPct = cov ? cov.coveragePct : 0;
  const shownPct = Math.max(stats.pct, serverPct);
  const unviewedHot = hunks.filter((h) => h.riskScore >= policy.highRiskThreshold && (local[h.id] || 0) < h.requiredDwellMs);
  const meets = shownPct >= policy.minCoveragePct && unviewedHot.length === 0;
  const needsOverride = decision === 'APPROVED' && !meets;

  const submit = async () => {
    setBusy(true);
    await flush();
    try {
      const r = await api(`/reviews/${session.submissionId}`, {
        method: 'POST',
        body: { decision, sessionId: session.id, summary: summary || undefined, overrideReason: needsOverride ? override : undefined },
      });
      done.current = true;
      setResult(r);
    } catch (x) { toast(x.message, 'error'); } finally { setBusy(false); }
  };

  const addComment = async () => {
    try {
      await api(`/review-sessions/${session.id}/comments`, { method: 'POST', body: { commentText: cText, issueType: cType, filePath: cFile || undefined } });
      setCText(''); toast('Comment saved');
    } catch (x) { toast(x.message, 'error'); }
  };

  if (result) {
    return (
      <Card title="Review recorded">
        <p>Decision: <Badge v={result.decision} /> · coverage {result.coveragePct != null ? Math.round(result.coveragePct) + '%' : '—'}</p>
        <p>{result.receiptId ? <>Receipt issued: <Link to={`/verify/${result.receiptId}`}>{result.receiptId}</Link></> : <>Receipt is <b>{String(result.receiptStatus).toLowerCase()}</b>. It will be issued automatically; check the submission page shortly.</>}</p>
        <button className="btn" onClick={() => nav(`/submissions/${session.submissionId}`)}>Back to submission</button>
      </Card>
    );
  }

  return (
    <>
      <div className="row" style={{ marginTop: 24 }}>
        <h1 style={{ margin: 0 }}>Review session · #{session.submissionId}</h1>
        <Badge v={session.status} />
        <span className="spacer" />
        <select style={{ width: 220 }} value={order} onChange={(e) => setSp({ order: e.target.value })}>
          <option value="DEPENDENCY">Dependencies first</option>
          <option value="RISK">Highest risk first</option>
          <option value="ALPHABETICAL">Alphabetical</option>
        </select>
      </div>
      <div className="muted small">Keep a hunk on screen to count it as read. The timer only runs while this tab is focused. head {session.headSha ? session.headSha.slice(0, 10) : 'n/a (manual diff)'}</div>

      <div className="review-layout">
        <div>
          {session.files.map((f) => (
            <div key={f.id} className="file">
              <div className="file-h">
                <span className="path">{f.path}</span>
                <Badge v={f.changeType === 'ADDED' ? 'APPROVED' : f.changeType === 'DELETED' ? 'REJECTED' : 'ACTIVE'}>{f.changeType}</Badge>
                <span className="small" style={{ color: 'var(--lime)' }}>+{f.additions}</span><span className="small" style={{ color: 'var(--red)' }}>−{f.deletions}</span>
                <span className={`risk ${riskClass(f.riskScore)}`} title={(f.riskReasons || []).join(', ')}>risk {f.riskScore}</span>
                <span className="muted small">#{f.orderIndex + 1}</span>
              </div>
              {f.binary ? <div className="muted" style={{ padding: 14 }}>Binary file — no hunks to read.</div>
                : f.hunks.map((h) => <Hunk key={h.id} h={h} dwell={local[h.id] || 0} observe={observe} />)}
            </div>
          ))}
          {hunks.length === 0 && <Card>This diff has no reviewable hunks.</Card>}
        </div>

        <aside className="side">
          <Card title="Coverage">
            <div className="big">{Math.round(shownPct)}%</div>
            <div className="bar"><i style={{ width: `${Math.min(100, shownPct)}%` }} /><b style={{ left: `${policy.minCoveragePct}%` }} /></div>
            <div className="muted small" style={{ marginTop: 6 }}>need ≥ {policy.minCoveragePct}% and every hunk with risk ≥ {policy.highRiskThreshold}</div>
            {unviewedHot.length > 0 && (
              <div style={{ marginTop: 10 }}>
                <div className="small" style={{ color: 'var(--red)' }}>{unviewedHot.length} high-risk hunk(s) unread:</div>
                {unviewedHot.slice(0, 6).map((h) => (
                  <a key={h.id} className="small" style={{ display: 'block', cursor: 'pointer' }} onClick={() => document.getElementById(`hunk-${h.id}`)?.scrollIntoView({ behavior: 'smooth', block: 'center' })}>→ {h.header}</a>
                ))}
              </div>
            )}
            <div style={{ marginTop: 10 }}><Badge v={meets ? 'OK' : 'PENDING'}>{meets ? 'policy met' : 'policy not met'}</Badge></div>
          </Card>

          <Card title="Decision">
            <select value={decision} onChange={(e) => setDecision(e.target.value)}>
              <option value="APPROVED">Approve</option>
              <option value="CHANGES_REQUESTED">Request changes</option>
              <option value="REJECTED">Reject</option>
            </select>
            <label>Summary</label><textarea value={summary} onChange={(e) => setSummary(e.target.value)} />
            {needsOverride && (
              <>
                <label>Override reason (min 20 chars) — recorded in the receipt</label>
                <textarea value={override} onChange={(e) => setOverride(e.target.value)} />
              </>
            )}
            <div style={{ marginTop: 12 }}>
              <button className="btn alt" disabled={busy || (needsOverride && override.trim().length < 20)} onClick={submit}>{busy ? 'Signing…' : 'Submit review'}</button>
            </div>
          </Card>

          <Card title="Add comment">
            <select value={cType} onChange={(e) => setCType(e.target.value)}>
              {['BUG', 'STYLE', 'SECURITY', 'OPTIMIZATION'].map((t) => <option key={t}>{t}</option>)}
            </select>
            <label>File (optional)</label>
            <select value={cFile} onChange={(e) => setCFile(e.target.value)}>
              <option value="">—</option>
              {session.files.map((f) => <option key={f.id} value={f.path}>{f.path}</option>)}
            </select>
            <textarea style={{ marginTop: 10 }} value={cText} onChange={(e) => setCText(e.target.value)} />
            <div style={{ marginTop: 10 }}><button className="btn sm" disabled={!cText.trim()} onClick={addComment}>Save comment</button></div>
          </Card>
        </aside>
      </div>
    </>
  );
}
