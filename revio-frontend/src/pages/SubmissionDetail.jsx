import { useCallback, useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { api, list } from '../api.js';
import { useAuth } from '../auth.jsx';
import { Badge, Card, ErrorBox, Spinner, fmt, useToast } from '../components/ui.jsx';

function Comments({ reviewId }) {
  const [items, setItems] = useState(null);
  useEffect(() => { api(`/comments/${reviewId}`).then((x) => setItems(list(x))).catch(() => setItems([])); }, [reviewId]);
  if (!items || items.length === 0) return null;
  return (
    <div style={{ marginTop: 10 }}>
      {items.map((c) => (
        <div key={c.id} className="small" style={{ borderLeft: '2px solid var(--magenta)', paddingLeft: 10, margin: '6px 0' }}>
          {c.issueType && <Badge v="CHANGES_REQUESTED">{c.issueType}</Badge>} {c.filePath && <span className="muted">{c.filePath}{c.lineNumber ? `:${c.lineNumber}` : ''}</span>}
          <div>{c.commentText}</div><div className="muted">{c.authorEmail} · {fmt(c.createdAt)}</div>
        </div>
      ))}
    </div>
  );
}

export default function SubmissionDetail() {
  const { id } = useParams();
  const { user } = useAuth();
  const nav = useNavigate();
  const toast = useToast();
  const [sub, setSub] = useState(null);
  const [reviews, setReviews] = useState([]);
  const [err, setErr] = useState(null);
  const [order, setOrder] = useState('DEPENDENCY');
  const [busy, setBusy] = useState(false);
  const [diff, setDiff] = useState('');

  const load = useCallback(() => {
    api(`/submissions/${id}`).then(setSub).catch(setErr);
    api(`/reviews/${id}`).then((x) => setReviews(list(x))).catch(() => setReviews([]));
  }, [id]);
  useEffect(load, [load]);

  if (err) return <ErrorBox err={err} />;
  if (!sub) return <Spinner />;

  const canReview = (user.role === 'REVIEWER' || user.role === 'ADMIN') && ['PENDING', 'UNDER_REVIEW'].includes(sub.status);
  const canResubmit = user.role === 'DEVELOPER' && sub.status === 'CHANGES_REQUESTED';

  const start = async () => {
    setBusy(true);
    try {
      const s = await api(`/review-sessions?order=${order}`, { method: 'POST', body: { submissionId: sub.id } });
      nav(`/sessions/${s.id}?order=${order}`);
    } catch (x) { toast(x.message, 'error'); setBusy(false); }
  };
  const resubmit = async () => {
    setBusy(true);
    try {
      await api(`/submissions/${sub.id}/resubmit`, { method: 'POST', body: diff.trim() ? { diffText: diff } : {} });
      toast('Resubmitted'); setDiff(''); load();
    } catch (x) { toast(x.message, 'error'); } finally { setBusy(false); }
  };

  return (
    <>
      <h1 style={{ marginTop: 28 }}>#{sub.id} · {sub.title}</h1>
      <Card>
        <div className="row"><Badge v={sub.status} />{sub.aiAssisted && <Badge v="BOT">AI-assisted</Badge>}<span className="muted small">by {sub.developerEmail} · {fmt(sub.createdAt)}</span></div>
        {sub.description && <p>{sub.description}</p>}
        <dl className="kv">
          {sub.githubUrl && <><dt>Repository</dt><dd className="mono-wrap">{sub.githubUrl}</dd></>}
          {sub.branchName && <><dt>Branch</dt><dd>{sub.branchName}{sub.baseBranch ? ` → ${sub.baseBranch}` : ''}</dd></>}
          {sub.pullRequestNumber && <><dt>Pull request</dt><dd>#{sub.pullRequestNumber}</dd></>}
          {sub.headSha && <><dt>Pinned commit</dt><dd className="mono-wrap">{sub.headSha}</dd></>}
          {sub.aiAssisted && <><dt>AI tools</dt><dd>{sub.aiTools}</dd><dt>Verification</dt><dd>{sub.aiVerificationNotes}</dd></>}
        </dl>
      </Card>

      {canReview && (
        <Card title="Start a measured review">
          <div className="muted small">Opening a session freezes the diff. Revio records which hunks you actually look at; approval needs enough coverage.</div>
          <div className="row" style={{ marginTop: 12 }}>
            <select style={{ width: 280 }} value={order} onChange={(e) => setOrder(e.target.value)}>
              <option value="DEPENDENCY">Order: dependencies first</option>
              <option value="RISK">Order: highest risk first</option>
              <option value="ALPHABETICAL">Order: alphabetical</option>
            </select>
            <button className="btn" onClick={start} disabled={busy}>Open review session</button>
          </div>
        </Card>
      )}

      {canResubmit && (
        <Card title="Resubmit">
          <div className="muted small">For GitHub submissions, push your fix then resubmit with no diff. For pasted diffs, paste the new one.</div>
          <textarea value={diff} onChange={(e) => setDiff(e.target.value)} placeholder="(optional) new diff" />
          <div style={{ marginTop: 12 }}><button className="btn" onClick={resubmit} disabled={busy}>Resubmit</button></div>
        </Card>
      )}

      <Card title={`Reviews (${reviews.length})`}>
        {reviews.length === 0 && <div className="muted">No reviews yet.</div>}
        {reviews.map((r) => (
          <div key={r.id} style={{ borderTop: '1px dashed var(--line)', padding: '12px 0' }}>
            <div className="row">
              <Badge v={r.decision} /><Badge v={r.actorType}>{r.actorType}</Badge>
              <span>{r.reviewerEmail}</span>
              <span className="muted small">{fmt(r.reviewedAt)}</span>
              <span className="spacer" />
              {r.coveragePct != null && <span className="small">coverage <b>{Math.round(r.coveragePct)}%</b></span>}
              {r.overridden && <Badge v="PENDING">override</Badge>}
              {r.receiptId ? <Link className="btn sm" to={`/verify/${r.receiptId}`}>⛓ receipt</Link> : <Badge v={r.receiptStatus || 'PENDING'}>receipt {String(r.receiptStatus || 'PENDING').toLowerCase()}</Badge>}
            </div>
            {r.summary && <p>{r.summary}</p>}
            {r.overridden && <div className="small" style={{ color: 'var(--amber)' }}>Override reason: {r.overrideReason}</div>}
            <Comments reviewId={r.id} />
          </div>
        ))}
      </Card>
    </>
  );
}
