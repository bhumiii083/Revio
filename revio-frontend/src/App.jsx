import { Navigate, NavLink, Outlet, Route, Routes, useLocation } from 'react-router-dom';
import { useAuth } from './auth.jsx';
import { Spinner } from './components/ui.jsx';
import Login from './pages/Login.jsx';
import Register from './pages/Register.jsx';
import Dashboard from './pages/Dashboard.jsx';
import NewSubmission from './pages/NewSubmission.jsx';
import SubmissionDetail from './pages/SubmissionDetail.jsx';
import ReviewSession from './pages/ReviewSession.jsx';
import Verify from './pages/Verify.jsx';
import Admin from './pages/Admin.jsx';
import Profile from './pages/Profile.jsx';

function Protected({ roles }) {
  const { user, ready } = useAuth();
  const loc = useLocation();
  if (!ready) return <Spinner />;
  if (!user) return <Navigate to="/login" state={{ from: loc.pathname }} replace />;
  if (roles && !roles.includes(user.role)) return <Navigate to="/" replace />;
  return <Outlet />;
}

function Layout() {
  const { user, logout } = useAuth();
  const link = ({ isActive }) => `link${isActive ? ' active' : ''}`;
  return (
    <>
      <header className="nav">
        <span className="brand">RE<span>V</span>IO</span>
        {user && <NavLink className={link} to="/" end>Dashboard</NavLink>}
        {user && user.role === 'DEVELOPER' && <NavLink className={link} to="/submit">Submit</NavLink>}
        <NavLink className={link} to="/verify">Verify receipt</NavLink>
        {user && user.role === 'ADMIN' && <NavLink className={link} to="/admin">Admin</NavLink>}
        <span className="spacer" />
        {user ? (
          <>
            <NavLink className={link} to="/profile">{user.name} · {user.role}</NavLink>
            <button className="btn sm ghost" onClick={logout}>Logout</button>
          </>
        ) : (
          <NavLink className={link} to="/login">Sign in</NavLink>
        )}
      </header>
      <main className="shell"><Outlet /></main>
    </>
  );
}

export default function App() {
  return (
    <Routes>
      <Route path="/login" element={<Login />} />
      <Route path="/register" element={<Register />} />
      <Route element={<Layout />}>
        <Route path="/verify" element={<Verify />} />
        <Route path="/verify/:id" element={<Verify />} />
        <Route element={<Protected />}>
          <Route path="/" element={<Dashboard />} />
          <Route path="/submissions/:id" element={<SubmissionDetail />} />
          <Route path="/profile" element={<Profile />} />
        </Route>
        <Route element={<Protected roles={['DEVELOPER']} />}>
          <Route path="/submit" element={<NewSubmission />} />
        </Route>
        <Route element={<Protected roles={['REVIEWER', 'ADMIN']} />}>
          <Route path="/sessions/:id" element={<ReviewSession />} />
        </Route>
        <Route element={<Protected roles={['ADMIN']} />}>
          <Route path="/admin" element={<Admin />} />
        </Route>
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}
