import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { api } from '../api.js';
import { Card, ErrorBox, FieldError, useToast } from '../components/ui.jsx';

export default function NewSubmission() {
  const nav = useNavigate();
  const toast = useToast();
  const [mode, setMode] = useState('github');
  const [f, setF] = useState({ title: '', description: '', githubUrl: '', branchName: '', baseBranch: '', pullRequestNumber: '', diffText: '', aiAssisted: false, aiTools: '', aiVerificationNotes: '' });
  const [err, setErr] = useState(null);
  const [busy, setBusy] = useState(false);
  const set = (k) => (e) => setF({ ...f, [k]: e.target.type === 'checkbox' ? e.target.checked : e.target.value });

  const submit = async (e) => {
    e.preventDefault();
    setBusy(true); setErr(null);
    const body = { title: f.title, description: f.description, aiAssisted: f.aiAssisted };
    if (f.aiAssisted) { body.aiTools = f.aiTools; body.aiVerificationNotes = f.aiVerificationNotes; }
    if (mode === 'github') {
      body.githubUrl = f.githubUrl; body.branchName = f.branchName;
      if (f.baseBranch) body.baseBranch = f.baseBranch;
      if (f.pullRequestNumber) body.pullRequestNumber = Number(f.pullRequestNumber);
    } else body.diffText = f.diffText;
    try {
      const s = await api('/submissions', { method: 'POST', body });
      toast('Submission created');
      nav(`/submissions/${s.id}`);
    } catch (x) { setErr(x); } finally { setBusy(false); }
  };

  return (
    <form onSubmit={submit}>
      <h1 style={{ marginTop: 28 }}>New submission</h1>
      <Card>
        <label>Title</label><input value={f.title} onChange={set('title')} required maxLength={200} />
        <FieldError err={err} name="title" />
        <label>Description</label><textarea value={f.description} onChange={set('description')} />
        <div className="tabs" style={{ marginTop: 18 }}>
          <button type="button" className={`tab ${mode === 'github' ? 'on' : ''}`} onClick={() => setMode('github')}>From GitHub</button>
          <button type="button" className={`tab ${mode === 'diff' ? 'on' : ''}`} onClick={() => setMode('diff')}>Paste a diff</button>
        </div>
        {mode === 'github' ? (
          <>
            <label>Repository URL</label><input placeholder="https://github.com/owner/repo" value={f.githubUrl} onChange={set('githubUrl')} required />
            <div className="grid2">
              <div><label>Branch (head)</label><input value={f.branchName} onChange={set('branchName')} required /></div>
              <div><label>Base branch (optional)</label><input placeholder="main" value={f.baseBranch} onChange={set('baseBranch')} /></div>
            </div>
            <label>Pull request # (optional)</label><input type="number" min="1" value={f.pullRequestNumber} onChange={set('pullRequestNumber')} />
            <div className="muted small" style={{ marginTop: 8 }}>Revio pins the exact commit and fetches the diff. An approval applies only to that commit.</div>
          </>
        ) : (
          <>
            <label>Unified diff (git diff output)</label>
            <textarea style={{ minHeight: 260 }} value={f.diffText} onChange={set('diffText')} required placeholder={'diff --git a/x b/x\n--- a/x\n+++ b/x\n@@ -1 +1 @@\n-old\n+new'} />
          </>
        )}
        <label className="check" style={{ marginTop: 22 }}>
          <input type="checkbox" checked={f.aiAssisted} onChange={set('aiAssisted')} /> This change was written with AI assistance
        </label>
        {f.aiAssisted && (
          <>
            <label>AI tools used</label><input value={f.aiTools} onChange={set('aiTools')} required />
            <label>How did you verify it?</label><textarea value={f.aiVerificationNotes} onChange={set('aiVerificationNotes')} required />
          </>
        )}
        <ErrorBox err={err} />
        <div style={{ marginTop: 20 }}><button className="btn" disabled={busy}>{busy ? 'Submitting…' : 'Submit for review'}</button></div>
      </Card>
    </form>
  );
}
