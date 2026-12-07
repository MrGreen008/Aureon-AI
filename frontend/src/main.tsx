import { StrictMode, useEffect, useState } from 'react';
import { createRoot } from 'react-dom/client';
import './styles.css';

const healthDisplay = {
  checking: { label: 'Checking connection', indicator: 'bg-amber-400' },
  ready: { label: 'Core is reachable', indicator: 'bg-emerald-400' },
  unavailable: { label: 'Core is unavailable', indicator: 'bg-red-400' },
} as const;

function App() {
  const [status, setStatus] = useState<keyof typeof healthDisplay>('checking');
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const controller = new AbortController();

    async function checkHealth() {
      try {
        const response = await fetch('/api/v1/health', {
          cache: 'no-store',
          signal: AbortSignal.any([controller.signal, AbortSignal.timeout(5000)]),
        });
        if (!response.ok) {
          throw new Error('Core status request failed');
        }

        const result: { status?: string } = await response.json();
        if (!controller.signal.aborted) {
          setStatus(result.status === 'UP' ? 'ready' : 'unavailable');
        }
      } catch {
        if (!controller.signal.aborted) {
          setStatus('unavailable');
        }
      }
    }

    void checkHealth();
    return () => controller.abort();
  }, [attempt]);

  const health = healthDisplay[status];

  return (
    <main className="mx-auto flex min-h-screen w-full max-w-4xl items-center px-6 py-16 sm:px-10">
      <div className="w-full">
        <h1 className="text-5xl font-semibold tracking-tight text-white sm:text-7xl">AUREON AI</h1>
        <p className="mt-4 text-lg text-slate-300 sm:text-xl">Understand. Protect. Empower.</p>

        <section aria-label="System status" className="mt-12 flex max-w-lg flex-wrap items-center justify-between gap-4 rounded-2xl border border-slate-600 bg-slate-900 p-5">
          <p role="status" className="flex items-center gap-3 text-slate-100">
            <span aria-hidden="true" className={`size-2.5 shrink-0 rounded-full ${health.indicator}`} />
            {health.label}
          </p>
          <button
            className="rounded-lg border border-amber-200/60 px-3 py-2 text-sm font-medium text-amber-100 hover:bg-slate-800 focus-visible:outline-2 focus-visible:outline-offset-4 focus-visible:outline-amber-100 disabled:opacity-50"
            disabled={status === 'checking'}
            onClick={() => {
              setStatus('checking');
              setAttempt((current) => current + 1);
            }}
            type="button"
          >
            Check again
          </button>
        </section>
      </div>
    </main>
  );
}

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <App />
  </StrictMode>,
);
