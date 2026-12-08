import { StrictMode, useEffect, useState } from 'react';
import type { FormEvent } from 'react';
import { createRoot } from 'react-dom/client';
import { Dashboard } from './dashboard';
import { ApiError, api, errorMessage } from './api';
import './styles.css';

type Session = { accessToken: string; account: { id: string; email: string }; expiresAt: number };

function ConnectionStatus() {
  const [status, setStatus] = useState<'checking' | 'ready' | 'unavailable'>('checking');
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    api<{ status: string }>('/health', { signal: controller.signal }, 5_000)
      .then(({ status }) => setStatus(status === 'UP' ? 'ready' : 'unavailable'))
      .catch(() => { if (!controller.signal.aborted) setStatus('unavailable'); });
    return () => controller.abort();
  }, [attempt]);

  return <div className="connection">
    <span className={`dot ${status}`} aria-hidden="true" />
    <span role="status">{{ checking: 'Checking connection', ready: 'Core is reachable', unavailable: 'Core is unavailable' }[status]}</span>
    {status === 'unavailable' && <button className="text-button" onClick={() => {
      setStatus('checking');
      setAttempt(value => value + 1);
    }}>Check again</button>}
  </div>;
}

function SignIn({ onSession, notice }: { onSession: (session: Session) => void; notice: string }) {
  const [signup, setSignup] = useState(false);
  const [pending, setPending] = useState(false);
  const [error, setError] = useState('');

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const values = new FormData(event.currentTarget);
    const password = String(values.get('password'));
    const email = String(values.get('email')).trim();
    setError('');
    if (signup && (Array.from(password).length < 12 || new TextEncoder().encode(password).length > 72)) {
      setError('Use at least 12 characters and no more than 72 UTF-8 bytes.');
      return;
    }
    setPending(true);
    try {
      const request = { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ email, password }) };
      if (signup) await api('/auth/signup', request);
      const { accessToken, expiresIn } = await api<{ accessToken: string; expiresIn: number }>('/auth/login', request);
      const account = await api<Session['account']>('/auth/me', { headers: { Authorization: `Bearer ${accessToken}` } });
      onSession({ accessToken, account, expiresAt: Date.now() + expiresIn * 1000 });
    } catch (failure) {
      setError(errorMessage(failure, 'Unable to reach AUREON. Try again.'));
    } finally {
      setPending(false);
    }
  }

  return <main id="main" tabIndex={-1} className="landing wrap">
    <div>
      <p className="eyebrow">Document workspace</p>
      <h1>Understand what<br className="wide-break" /> you’re reading.</h1>
      <p className="lede">Find key terms in an agreement, offer, or invoice. Review the supporting page before you act.</p>
    </div>
    <section className="panel auth-panel" aria-labelledby="auth-title">
      <h2 id="auth-title">{signup ? 'Create an account' : 'Sign in'}</h2>
      {notice && <p role="status" className="muted">{notice}</p>}
      <form className="stack" onSubmit={submit}>
        <label>Email <input type="email" name="email" autoComplete="email" maxLength={254} required /></label>
        <label>Password <input type="password" name="password" autoComplete={signup ? 'new-password' : 'current-password'} required aria-describedby={signup ? 'password-hint' : undefined} /></label>
        {signup && <p id="password-hint" className="muted">At least 12 characters and up to 72 UTF-8 bytes.</p>}
        {error && <p className="error" role="alert">{error}</p>}
        <button className="primary" disabled={pending}>{pending ? 'Please wait…' : signup ? 'Create account' : 'Sign in'}</button>
      </form>
      <button className="text-button auth-switch" disabled={pending} onClick={() => { setSignup(!signup); setError(''); }}>
        {signup ? 'Already have an account? Sign in' : 'New to AUREON? Create an account'}
      </button>
    </section>
  </main>;
}

function App() {
  const [session, setSession] = useState<Session | null>(null);
  const [notice, setNotice] = useState('');
  const [largeText, setLargeText] = useState(false);

  useEffect(() => {
    document.documentElement.classList.toggle('large-text', largeText);
  }, [largeText]);

  function signOut(expired = false) {
    setNotice(expired ? 'Your session expired. Sign in to continue.' : '');
    setSession(null);
  }

  useEffect(() => {
    if (!session) return;
    const timer = window.setTimeout(() => signOut(true), Math.max(0, session.expiresAt - Date.now()));
    return () => window.clearTimeout(timer);
  }, [session]);

  function handlePreviewError(error: unknown) {
    if (error instanceof ApiError && error.status === 401) {
      signOut(true);
      return '';
    }
    return errorMessage(error, 'The preview could not finish. Try again.');
  }

  return <>
    <a className="skip-link" href="#main">Skip to content</a>
    <header className="topbar"><div className="wrap topbar-inner">
      <span className="brand">Aureon <span>AI</span></span>
      <div className="header-actions">
        <ConnectionStatus />
        <button className="secondary" aria-pressed={largeText} onClick={() => setLargeText(value => !value)}>Larger text</button>
        {session && <button className="secondary" onClick={() => signOut()}>Sign out</button>}
      </div>
    </div></header>
    {session ? <Dashboard email={session.account.email} token={session.accessToken} onError={handlePreviewError} />
      : <SignIn notice={notice} onSession={value => { setNotice(''); setSession(value); }} />}
  </>;
}

createRoot(document.getElementById('root')!).render(<StrictMode><App /></StrictMode>);
