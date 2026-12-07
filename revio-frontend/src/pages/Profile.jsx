import { useState } from 'react';
import { api } from '../api.js';
import { useAuth } from '../auth.jsx';
import { Card, ErrorBox, FieldError, useToast } from '../components/ui.jsx';

export default function Profile() {
  const { user, setUser, logout } = useAuth();
  const toast = useToast();
  const [p, setP] = useState({ name: user.name, email: user.email });
  const [pw, setPw] = useState({ currentPassword: '', newPassword: '' });
  const [e1, setE1] = useState(null);
  const [e2, setE2] = useState(null);

  const save = async (e) => {
    e.preventDefault(); setE1(null);
    try { setUser(await api('/users/me', { method: 'PUT', body: p })); toast('Profile updated'); } catch (x) { setE1(x); }
  };
  const change = async (e) => {
    e.preventDefault(); setE2(null);
    try {
      await api('/auth/change-password', { method: 'POST', body: pw });
      toast('Password changed — please sign in again'); await logout();
    } catch (x) { setE2(x); }
  };

  return (
    <>
      <h1 style={{ marginTop: 28 }}>Profile</h1>
      <div className="grid2">
        <form className="card" onSubmit={save}>
          <h2>Details</h2>
          <label>Name</label><input value={p.name} onChange={(e) => setP({ ...p, name: e.target.value })} />
          <label>Email</label><input type="email" value={p.email} onChange={(e) => setP({ ...p, email: e.target.value })} />
          <FieldError err={e1} name="email" /><ErrorBox err={e1} />
          <div style={{ marginTop: 16 }}><button className="btn">Save</button></div>
        </form>
        <form className="card" onSubmit={change}>
          <h2>Change password</h2>
          <label>Current password</label><input type="password" value={pw.currentPassword} onChange={(e) => setPw({ ...pw, currentPassword: e.target.value })} required />
          <label>New password</label><input type="password" value={pw.newPassword} onChange={(e) => setPw({ ...pw, newPassword: e.target.value })} required />
          <ErrorBox err={e2} />
          <div style={{ marginTop: 16 }}><button className="btn alt">Change</button></div>
        </form>
      </div>
    </>
  );
}
