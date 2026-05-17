import React, { useEffect, useMemo, useRef, useState } from 'react';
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

  const [timelineH, setTimelineH] = useState(280);
  const [sidebarW,  setSidebarW]  = useState(300);

  const TIMELINE_MIN = 80;
  const TIMELINE_MAX = 620;
  const SIDEBAR_MIN  = 200;
  const SIDEBAR_MAX  = 520;

  const clamp = (v: number, lo: number, hi: number) => Math.min(hi, Math.max(lo, v));

  const drag = useRef<{ startPos: number; startSize: number; axis: 'v' | 'h' } | null>(null);

  const onHandleDown = (axis: 'v' | 'h') =>
    (e: React.PointerEvent<HTMLDivElement>) => {
      e.currentTarget.setPointerCapture(e.pointerId);
      drag.current = {
        axis,
        startPos:  axis === 'v' ? e.clientY : e.clientX,
        startSize: axis === 'v' ? timelineH : sidebarW,
      };
    };

  const onHandleMove = (axis: 'v' | 'h') =>
    (e: React.PointerEvent<HTMLDivElement>) => {
      if (!e.currentTarget.hasPointerCapture(e.pointerId)) return;
      const d = drag.current;
      if (!d || d.axis !== axis) return;
      if (axis === 'v') {
        setTimelineH(clamp(d.startSize + (d.startPos - e.clientY), TIMELINE_MIN, TIMELINE_MAX));
      } else {
        setSidebarW(clamp(d.startSize + (d.startPos - e.clientX), SIDEBAR_MIN, SIDEBAR_MAX));
      }
    };

  const onHandleUp = (e: React.PointerEvent<HTMLDivElement>) => {
    e.currentTarget.releasePointerCapture(e.pointerId);
    drag.current = null;
  };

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
       * Columns: main area (1fr) | 6px handle | right sidebar (sidebarW px)
       * Rows:    NodeGraph (1fr) | 6px handle  | Timeline (timelineH px)
       *
       * Cell assignments:
       *   NodeGraph        row 1,   col 1
       *   H-drag handle    row 2,   col 1
       *   Timeline         row 3,   col 1
       *   V-drag handle    row 1/4, col 2
       *   Right sidebar    row 1/4, col 3  — flex column inside:
       *                                       ControlPanel (shrink-0)
       *                                       LogPanel     (flex-1, scrollable)
       */}
      <div
        style={{
          flex: 1,
          minHeight: 0,
          display: 'grid',
          gridTemplateColumns: `1fr 6px ${sidebarW}px`,
          gridTemplateRows: `1fr 6px ${timelineH}px`,
          gap: 0,
          padding: '8px',
          overflow: 'hidden'
        }}
      >

        {/* ── NodeGraph — row 1, col 1 ─────────────────────────────── */}
        <div
          className="surface rounded-xl border border-slate-700/60"
          style={{ gridRow: 1, gridColumn: 1, minHeight: 0, position: 'relative', margin: '0 4px 0 0' }}
        >
          <div style={{ position: 'absolute', inset: 0 }}>
            <NodeGraph />
          </div>
        </div>

        {/* ── Horizontal drag handle — row 2, col 1 ────────────────── */}
        <div
          style={{ gridRow: 2, gridColumn: 1, cursor: 'row-resize',
                   display: 'flex', alignItems: 'center', justifyContent: 'center',
                   padding: '0 12px', marginRight: '4px' }}
          onPointerDown={onHandleDown('v')}
          onPointerMove={onHandleMove('v')}
          onPointerUp={onHandleUp}
        >
          <div style={{ width: '100%', height: 4, borderRadius: 2,
                        background: 'rgba(71,85,105,0.45)',
                        transition: 'background 0.15s' }}
               className="hover:bg-slate-500/70" />
        </div>

        {/* ── Timeline — row 3, col 1 ──────────────────────────────── */}
        <div
          className="surface rounded-xl border border-slate-700/60"
          style={{ gridRow: 3, gridColumn: 1, minHeight: 0, display: 'flex', flexDirection: 'column', padding: '12px', gap: '4px', marginRight: '4px' }}
        >
          <div className="shrink-0 text-sm text-slate-400">Timeline</div>
          <div style={{ flex: 1, minHeight: 0, position: 'relative' }}>
            <div style={{ position: 'absolute', inset: 0 }}>
              <Timeline />
            </div>
          </div>
        </div>

        {/* ── Vertical drag handle — rows 1–3, col 2 ───────────────── */}
        <div
          style={{ gridRow: '1 / 4', gridColumn: 2, cursor: 'col-resize',
                   display: 'flex', alignItems: 'center', justifyContent: 'center',
                   padding: '12px 0' }}
          onPointerDown={onHandleDown('h')}
          onPointerMove={onHandleMove('h')}
          onPointerUp={onHandleUp}
        >
          <div style={{ height: '100%', width: 4, borderRadius: 2,
                        background: 'rgba(71,85,105,0.45)',
                        transition: 'background 0.15s' }}
               className="hover:bg-slate-500/70" />
        </div>

        {/* ── Right sidebar — rows 1–3, col 3 ─────────────────────── */}
        {/* flex column: ControlPanel (natural height) + LogPanel (fills rest) */}
        <div
          className="surface rounded-xl border border-slate-700/60"
          style={{ gridRow: '1 / 4', gridColumn: 3, minHeight: 0, display: 'flex', flexDirection: 'column', padding: '12px', gap: '8px', overflow: 'hidden' }}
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

