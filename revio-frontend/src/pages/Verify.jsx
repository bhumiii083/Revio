import { useEffect, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { api } from '../api.js';
import { Badge, Card, ErrorBox, Spinner, fmt } from '../components/ui.jsx';

const Check = ({ ok, children }) => <div className={ok ? 'check-ok' : 'check-bad'}>{ok ? '✔' : '✘'} {children}</div>;

export default function Verify() {
  const { id } = useParams();
  const nav = useNavigate();
  const [input, setInput] = useState(id || '');
  const [res, setRes] = useState(null);
  const [err, setErr] = useState(null);
  const [keys, setKeys] = useState(null);

  useEffect(() => { api('/receipts/public-key', { auth: false }).then(setKeys).catch(() => {}); }, []);
  useEffect(() => {
    setRes(null); setErr(null);
    if (!id) return;
    api(`/receipts/${encodeURIComponent(id)}/verify`, { auth: false }).then(setRes).catch(setErr);
  }, [id]);

  return (
    <>
      <h1 style={{ marginTop: 28 }}>Verify a receipt</h1>
      <p className="muted">No account needed. A receipt proves who decided what, on which commit, with how much of the diff actually viewed — and that nobody edited it afterwards.</p>
      <Card flat>
        <form className="row" onSubmit={(e) => { e.preventDefault(); if (input.trim()) nav(`/verify/${input.trim()}`); }}>
          <input style={{ flex: 1, minWidth: 260 }} placeholder="receipt id" value={input} onChange={(e) => setInput(e.target.value)} />
          <button className="btn">Verify</button>
        </form>
      </Card>

      {id && !res && !err && <Spinner />}
      {err && <ErrorBox err={err.status === 404 ? { message: 'No receipt with that id.' } : err} />}
      {res && (
        <Card title="Result">
          <div className="row"><span className="big" style={{ color: res.valid ? 'var(--lime)' : 'var(--red)' }}>{res.valid ? 'VALID' : 'INVALID'}</span></div>
          <div style={{ margin: '12px 0' }}>
            <Check ok={res.payloadHashMatches}>payload hash matches stored content</Check>
            <Check ok={res.chainHashMatches}>chain hash recomputes correctly</Check>
            <Check ok={res.signatureValid}>Ed25519 signature valid (key {res.keyId})</Check>
            {res.linkedToPreviousReceipt != null && <Check ok={res.linkedToPreviousReceipt}>linked to the previous receipt in the chain</Check>}
          </div>
          <dl className="kv">
            <dt>Decision</dt><dd><Badge v={res.decision} /></dd>
            <dt>Reviewer type</dt><dd><Badge v={res.actorType} /></dd>
            <dt>Submission</dt><dd>#{res.submissionId}</dd>
            <dt>Commit</dt><dd className="mono-wrap">{res.headSha || 'manual diff'}</dd>
            <dt>Diff coverage</dt><dd>{res.coveragePct != null ? `${res.coveragePct}%` : 'not measured (bot / no session)'}</dd>
            <dt>Override used</dt><dd>{res.overrideUsed == null ? '—' : res.overrideUsed ? 'yes — reviewer justified approving below policy' : 'no'}</dd>
            <dt>Issued</dt><dd>{fmt(res.issuedAt)}</dd>
          </dl>
        </Card>
      )}

      {keys && (
        <Card title="Signing keys (public)" flat>
          <div className="muted small">Algorithm {keys.algorithm}. Pin these to verify receipts yourself, offline.</div>
          {keys.keys.map((k) => (
            <div key={k.keyId} className="small mono-wrap" style={{ marginTop: 8 }}>
              <b>{k.keyId}</b>{k.keyId === keys.activeKeyId && <> <Badge v="OK">active</Badge></>}<br />{k.publicKey}
            </div>
          ))}
        </Card>
      )}
    </>
  );
}
