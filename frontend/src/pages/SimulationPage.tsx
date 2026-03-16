import React, { useEffect, useMemo } from 'react';
import type { AuthState } from '../app/App';
import { useSimulationStore, useSimulationWebSocket } from '../store/simulationStore';
import { ControlPanel } from '../components/ControlPanel';
import { LogPanel } from '../components/LogPanel';
import { NodeGraph } from '../components/NodeGraph';
import { Timeline } from '../components/Timeline';

export type SimulationPageProps = {
  apiBaseUrl: string;
  auth: AuthState;
  onLogout: () => void;
};

export const SimulationPage: React.FC<SimulationPageProps> = ({ apiBaseUrl, auth, onLogout }) => {
  const wsUrl = useMemo(() => {
    const http = apiBaseUrl.replace(/^http/, 'ws');
    return `${http}/ws/simulation`;
  }, [apiBaseUrl]);

  const setAuth = useSimulationStore((s) => s.setAuth);
  const clearAuth = useSimulationStore((s) => s.clearAuth);

  useEffect(() => {
    setAuth({
      userId: auth.userId,
      role: auth.role,
      accessToken: auth.accessToken,
      refreshToken: auth.refreshToken
    });
  }, [auth.accessToken, auth.refreshToken, auth.role, auth.userId, setAuth]);

  useSimulationWebSocket({ wsUrl, enabled: Boolean(auth.accessToken) });

  return (
    <div className="bg-appBg font-ui text-slate-100" style={{ display: 'flex', flexDirection: 'column', height: '100vh', overflow: 'hidden' }}>

      {/* ── Navbar ─────────────────────────────────────────────────── */}
      <div className="shrink-0 border-b border-slate-700/60 bg-appSurface">
        <div className="mx-auto flex w-full max-w-[1400px] items-center justify-between px-6 py-3">
          <div className="flex items-baseline gap-3">
            <div className="text-lg font-semibold">Symulator Algorytmu Ricarta‑Agrawali</div>
            <div className="text-xs text-slate-400">
              API: <span className="log-mono text-slate-200">{apiBaseUrl}</span>
            </div>
          </div>
          <div className="flex items-center gap-3">
            <div className="text-sm text-slate-300">
              <span className="text-slate-400">user</span>{' '}
              <span className="log-mono">{auth.userId}</span> ·{' '}
              <span className="text-slate-400">role</span>{' '}
              <span className="log-mono">{auth.role}</span>
            </div>
            <button
              type="button"
              className="rounded-lg border border-slate-600/70 bg-slate-900/30 px-3 py-1.5 text-sm hover:border-slate-500"
              onClick={() => { clearAuth(); onLogout(); }}
            >
              Logout
            </button>
          </div>
        </div>
      </div>

      {/*
       * ── CSS Grid — fills remaining height below navbar ────────────
       *
       * Columns: main area (1fr) | right sidebar (300px)
       * Rows:    NodeGraph (1fr) | Timeline (280px)
       *
       * Cell assignments:
       *   NodeGraph    row 1,   col 1
       *   Timeline     row 2,   col 1
       *   Right col    row 1/3, col 2  — flex column inside:
       *                                   ControlPanel (shrink-0, natural height)
       *                                   LogPanel     (flex-1, scrollable)
       */}
      <div
        style={{
          flex: 1,
          minHeight: 0,
          display: 'grid',
          gridTemplateColumns: '1fr 300px',
          gridTemplateRows: '1fr 280px',
          gap: '8px',
          padding: '8px',
          overflow: 'hidden'
        }}
      >

        {/* ── NodeGraph — row 1, col 1 ─────────────────────────────── */}
        <div
          className="surface rounded-xl border border-slate-700/60"
          style={{ gridRow: 1, gridColumn: 1, minHeight: 0, position: 'relative' }}
        >
          <div style={{ position: 'absolute', inset: 0 }}>
            <NodeGraph />
          </div>
        </div>

        {/* ── Timeline — row 2, col 1 ──────────────────────────────── */}
        <div
          className="surface rounded-xl border border-slate-700/60"
          style={{ gridRow: 2, gridColumn: 1, minHeight: 0, display: 'flex', flexDirection: 'column', padding: '12px', gap: '4px' }}
        >
          <div className="shrink-0 text-sm text-slate-400">Timeline</div>
          <div style={{ flex: 1, minHeight: 0, position: 'relative' }}>
            <div style={{ position: 'absolute', inset: 0 }}>
              <Timeline />
            </div>
          </div>
        </div>

        {/* ── Right sidebar — rows 1–2, col 2 ─────────────────────── */}
        {/* flex column: ControlPanel (natural height) + LogPanel (fills rest) */}
        <div
          className="surface rounded-xl border border-slate-700/60"
          style={{ gridRow: '1 / 3', gridColumn: 2, minHeight: 0, display: 'flex', flexDirection: 'column', padding: '12px', gap: '8px', overflow: 'hidden' }}
        >
          {/* ControlPanel — shrinks to content, never clipped */}
          <div style={{ flexShrink: 0 }}>
            <ControlPanel
              apiBaseUrl={apiBaseUrl}
              accessToken={auth.accessToken}
              role={auth.role}
            />
          </div>

          {/* LogPanel — takes remaining space, internal scroll */}
          <div style={{ flex: 1, minHeight: 0, overflow: 'hidden' }}>
            <LogPanel />
          </div>
        </div>

      </div>
    </div>
  );
};

