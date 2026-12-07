import { useState } from 'react';
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom';
import { useAuth } from '../auth.jsx';
import { ErrorBox } from '../components/ui.jsx';

export default function Login() {
  const { user, login } = useAuth();
  const nav = useNavigate();
  const loc = useLocation();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [err, setErr] = useState(null);
  const [busy, setBusy] = useState(false);
  if (user) return <Navigate to="/" replace />;

  const submit = async (e) => {
    e.preventDefault();
    setBusy(true); setErr(null);
    try { await login(email, password); nav((loc.state && loc.state.from) || '/', { replace: true }); }
    catch (x) { setErr(x); } finally { setBusy(false); }
  };

  return (
    <div className="auth-wrap">
      <div className="auth-box">
        <h1 className="glitch">REVIO</h1>
        <div className="tagline">// CODE REVIEW YOU CAN PROVE</div>
        <form className="card" onSubmit={submit}>
          <h2>Authenticate</h2>
          <label>Email</label>
          <input type="email" value={email} onChange={(e) => setEmail(e.target.value)} required autoFocus />
          <label>Password</label>
          <input type="password" value={password} onChange={(e) => setPassword(e.target.value)} required />
          <ErrorBox err={err} />
          <div className="row" style={{ marginTop: 18 }}>
            <button className="btn" disabled={busy}>{busy ? 'Connecting…' : 'Sign in'}</button>
            <Link to="/register" className="small">create account</Link>
            <span className="spacer" />
            <Link to="/verify" className="small">verify a receipt</Link>
          </div>
        </form>
      </div>
    </div>
  );
}
