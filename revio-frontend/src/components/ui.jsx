import { createContext, useCallback, useContext, useState } from 'react';

const ToastCtx = createContext(() => {});
export const useToast = () => useContext(ToastCtx);

export function ToastProvider({ children }) {
  const [items, setItems] = useState([]);
  const push = useCallback((message, kind = 'info') => {
    const id = Math.random().toString(36).slice(2);
    setItems((x) => [...x, { id, message, kind }]);
    setTimeout(() => setItems((x) => x.filter((i) => i.id !== id)), 5000);
  }, []);
  return (
    <ToastCtx.Provider value={push}>
      {children}
      <div className="toasts">
        {items.map((i) => <div key={i.id} className={`toast ${i.kind}`}>{i.message}</div>)}
      </div>
    </ToastCtx.Provider>
  );
}

export const Badge = ({ v, children }) => <span className={`badge b-${v}`}>{children ?? String(v).replace(/_/g, ' ')}</span>;
export const Spinner = () => <div className="center"><span className="spin" /></div>;
export const Card = ({ title, children, flat, right }) => (
  <section className={`card ${flat ? 'flat' : ''}`}>
    {(title || right) && <div className="row" style={{ marginBottom: 8 }}>{title && <h2 style={{ margin: 0 }}>{title}</h2>}<span className="spacer" />{right}</div>}
    {children}
  </section>
);
export const FieldError = ({ err, name }) => (err && err.fieldErrors && err.fieldErrors[name] ? <div className="err">{err.fieldErrors[name]}</div> : null);
export const ErrorBox = ({ err }) => (err ? <div className="err" style={{ margin: '10px 0' }}>! {err.message}{err.fieldErrors ? ' — ' + Object.values(err.fieldErrors).join('; ') : ''}</div> : null);
export const fmt = (d) => (d ? new Date(d).toLocaleString() : '—');
export const riskClass = (n) => (n >= 70 ? 'hi' : n >= 40 ? 'mid' : 'lo');
