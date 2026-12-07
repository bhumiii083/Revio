import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { api } from '../api.js';
import { useAuth } from '../auth.jsx';
import { ErrorBox, FieldError, useToast } from '../components/ui.jsx';

export default function Register() {
  const nav = useNavigate();
  const { login } = useAuth();
  const toast = useToast();
  const [f, setF] = useState({ name: '', email: '', password: '', role: 'DEVELOPER' });
  const [err, setErr] = useState(null);
  const [busy, setBusy] = useState(false);
  const set = (k) => (e) => setF({ ...f, [k]: e.target.value });

  const submit = async (e) => {
    e.preventDefault();
    setBusy(true); setErr(null);
    try {
      await api('/auth/register', { method: 'POST', body: f, auth: false });
      await login(f.email, f.password);
      toast('Account created');
      nav('/', { replace: true });
    } catch (x) { setErr(x); } finally { setBusy(false); }
  };

  return (
    <div className="auth-wrap">
      <div className="auth-box">
        <h1 className="glitch">REVIO</h1>
        <div className="tagline">// NEW OPERATOR</div>
        <form className="card" onSubmit={submit}>
          <h2>Create account</h2>
          <label>Name</label><input value={f.name} onChange={set('name')} required />
          <FieldError err={err} name="name" />
          <label>Email</label><input type="email" value={f.email} onChange={set('email')} required />
          <FieldError err={err} name="email" />
          <label>Password</label><input type="password" value={f.password} onChange={set('password')} required />
          <div className="muted small">8+ characters, at least one letter and one digit.</div>
          <FieldError err={err} name="password" />
          <label>Role</label>
          <select value={f.role} onChange={set('role')}>
            <option value="DEVELOPER">Developer — submits code</option>
            <option value="REVIEWER">Reviewer — reviews code</option>
          </select>
          <ErrorBox err={err} />
          <div className="row" style={{ marginTop: 18 }}>
            <button className="btn" disabled={busy}>{busy ? 'Creating…' : 'Register'}</button>
            <Link to="/login" className="small">have an account?</Link>
          </div>
        </form>
      </div>
    </div>
  );
}
