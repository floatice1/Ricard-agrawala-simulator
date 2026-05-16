import { useRef, useState, useEffect, useMemo } from 'react';
import { useSimulationStore } from '../store/simulationStore';

// ── Layout ─────────────────────────────────────────────────────────────
const LANE_H = 62;
const LEFT_W = 84;
const R_PAD  = 20;
const T_PAD  = 10;
const AXIS_H = 34;
const DOT_R  = 4.5;

// ── Visual styles per state ────────────────────────────────────────────
const STATE_S = {
  RELEASED:    { bg: 'none',                    stroke: '#475569', dot: '#475569' },
  WANTED:      { bg: 'rgba(245,158,11,0.13)',   stroke: '#F59E0B', dot: '#F59E0B' },
  HELD:        { bg: 'rgba(16,185,129,0.15)',   stroke: '#10B981', dot: '#10B981' },
  CRASHED:     { bg: 'rgba(239,68,68,0.13)',    stroke: '#EF4444', dot: '#EF4444' },
  PARTITIONED: { bg: 'rgba(139,92,246,0.13)',   stroke: '#8B5CF6', dot: '#8B5CF6' },
} as const;

type KnownState = keyof typeof STATE_S;

const MSG_S = {
  REQUEST: { color: '#F59E0B', dash: '5 3' },
  REPLY:   { color: '#818CF8', dash: undefined },
} as const;

// ── Tooltip state ──────────────────────────────────────────────────────
type Tip = { x: number; y: number; title: string; rows: string[] };

export const Timeline: React.FC = () => {
  const logs     = useSimulationStore(s => s.logs);
  const nodesMap = useSimulationStore(s => s.nodes);

  const wrapRef = useRef<HTMLDivElement>(null);
  const [w, setW] = useState(700);
  const [tip, setTip] = useState<Tip | null>(null);

  // ── Responsive width ─────────────────────────────────────────────
  useEffect(() => {
    const el = wrapRef.current;
    if (!el) return;
    const ro = new ResizeObserver(es => setW(es[0].contentRect.width));
    ro.observe(el);
    setW(el.clientWidth || 700);
    return () => ro.disconnect();
  }, []);

  // ── Parse logs once ───────────────────────────────────────────────
  type Parsed = typeof logs[number] & { d: Record<string, unknown> };
  const items = useMemo<Parsed[]>(() =>
    logs.flatMap(log => {
      try { return [{ ...log, d: JSON.parse(log.payload) as Record<string, unknown> }]; }
      catch { return []; }
    }), [logs]);

  // ── Sorted node IDs ───────────────────────────────────────────────
  const nodeIds = useMemo(() => {
    const ids = new Set<string>();
    nodesMap.forEach((_, k) => ids.add(k));
    items.forEach(e => {
      if (e.nodeId) ids.add(e.nodeId);
      const { from, to } = e.d as { from?: string; to?: string };
      if (typeof from === 'string' && from.includes('-')) ids.add(from);
      if (typeof to   === 'string' && to.includes('-'))   ids.add(to);
    });
    const toNum = (v: string) => parseInt(v.replace(/\D/g, ''), 10) || 0;
    return [...ids].sort((a, b) => toNum(a) - toNum(b));
  }, [items, nodesMap]);

  // ── Max Lamport timestamp ─────────────────────────────────────────
  const maxTs = useMemo(() => {
    let m = 8;
    items.forEach(e => {
      const ts = (e.d.timestamp ?? e.d.lamportTs) as number | undefined;
      if (typeof ts === 'number' && ts > m) m = ts;
    });
    return m;
  }, [items]);

  // ── State intervals (data only, no pixel coords) ──────────────────
  type Interval = { nodeId: string; state: KnownState; fromTs: number; toTs: number };
  const intervals = useMemo<Interval[]>(() => {
    const changes = items
      .filter(e => e.eventType === 'STATE_CHANGE')
      .map(e => ({
        nodeId: e.nodeId,
        to:     (e.d.to as KnownState) ?? 'RELEASED',
        ts:     (e.d.timestamp as number) ?? 0,
      }))
      .sort((a, b) => a.ts - b.ts);

    const cur: Record<string, { state: KnownState; ts: number }> = {};
    nodeIds.forEach(id => { cur[id] = { state: 'RELEASED', ts: 0 }; });

    const out: Interval[] = [];
    changes.forEach(ch => {
      const prev = cur[ch.nodeId];
      if (prev && prev.state !== 'RELEASED') {
        out.push({ nodeId: ch.nodeId, state: prev.state, fromTs: prev.ts, toTs: ch.ts });
      }
      cur[ch.nodeId] = { state: ch.to, ts: ch.ts };
    });
    Object.entries(cur).forEach(([nodeId, { state, ts }]) => {
      if (state !== 'RELEASED') out.push({ nodeId, state, fromTs: ts, toTs: maxTs + 3 });
    });
    return out;
  }, [items, nodeIds, maxTs]);

  // ── Message arrows ────────────────────────────────────────────────
  type Arrow = { from: string; to: string; kind: 'REQUEST' | 'REPLY'; ts: number };
  const arrows = useMemo<Arrow[]>(() =>
    items
      .filter(e => e.eventType === 'MESSAGE_SENT')
      .map(e => ({
        from: e.d.from as string,
        to:   e.d.to   as string,
        kind: e.d.msgType as 'REQUEST' | 'REPLY',
        ts:   e.d.lamportTs as number,
      }))
      .filter(a => nodeIds.includes(a.from) && nodeIds.includes(a.to) && a.from !== a.to),
    [items, nodeIds]);

  // ── State transition dots ─────────────────────────────────────────
  type Dot = { nodeId: string; from: KnownState; to: KnownState; ts: number };
  const dots = useMemo<Dot[]>(() =>
    items
      .filter(e => e.eventType === 'STATE_CHANGE')
      .map(e => ({
        nodeId: e.nodeId,
        from:   (e.d.from as KnownState) ?? 'RELEASED',
        to:     (e.d.to   as KnownState) ?? 'RELEASED',
        ts:     (e.d.timestamp as number) ?? 0,
      })),
    [items]);

  // ── Axis ticks ────────────────────────────────────────────────────
  const ticks = useMemo(() => {
    const step = maxTs <= 14 ? 2 : maxTs <= 36 ? 4 : 8;
    const arr: number[] = [];
    for (let t = 0; t <= maxTs + 2; t += step) arr.push(t);
    return arr;
  }, [maxTs]);

  // ── Pixel helpers (recalculated each render — cheap arithmetic) ───
  const drawW  = w - LEFT_W - R_PAD;
  const xScale = (ts: number) => LEFT_W + (ts / (maxTs + 3)) * drawW;
  const laneTop = (id: string) => T_PAD + nodeIds.indexOf(id) * LANE_H;
  const lineY   = (id: string) => laneTop(id) + LANE_H / 2;
  // Arrow tip offset = 1 Lamport unit in pixels (clamped to a sensible range)
  const msgDx  = Math.min(Math.max(14, drawW / (maxTs + 3)), 32);

  const axisY = T_PAD + nodeIds.length * LANE_H;
  const svgH  = axisY + AXIS_H;

  // ── Tooltip helpers ───────────────────────────────────────────────
  const showTip = (e: React.MouseEvent, title: string, rows: string[]) => {
    const r = wrapRef.current?.getBoundingClientRect();
    if (!r) return;
    setTip({ x: e.clientX - r.left + 14, y: e.clientY - r.top - 6, title, rows });
  };

  // ── Empty state ───────────────────────────────────────────────────
  if (nodeIds.length === 0) {
    return (
      <div className="h-full w-full rounded-lg border border-slate-700/60 bg-slate-900/20
                      flex items-center justify-center text-slate-500 text-sm">
        Start the simulation to see the space-time diagram
      </div>
    );
  }

  return (
    <div className="h-full w-full rounded-lg border border-slate-700/60 bg-slate-900/20 p-3 flex flex-col gap-2 overflow-hidden">

      {/* ── Legend ─────────────────────────────────────────────────── */}
      <div className="flex flex-wrap items-center gap-x-5 gap-y-1 text-[11px] text-slate-400 px-1 shrink-0">
        {/* State badges */}
        {(['WANTED', 'HELD', 'CRASHED', 'PARTITIONED'] as const).map(s => (
          <span key={s} className="flex items-center gap-1.5">
            <span style={{
              width: 22, height: 6, borderRadius: 3, display: 'inline-block',
              background: STATE_S[s].stroke, opacity: 0.85,
            }} />
            {s.charAt(0) + s.slice(1).toLowerCase()}
          </span>
        ))}
        {/* Message arrows */}
        {(['REQUEST', 'REPLY'] as const).map(t => (
          <span key={t} className="flex items-center gap-1.5">
            <svg width={26} height={10} style={{ overflow: 'visible' }}>
              <defs>
                <marker id={`leg-${t}`} markerWidth="6" markerHeight="6" refX="5" refY="3" orient="auto">
                  <path d="M0,0 L6,3 L0,6 Z" fill={MSG_S[t].color} />
                </marker>
              </defs>
              <line x1={1} y1={5} x2={19} y2={5}
                stroke={MSG_S[t].color} strokeWidth={1.5}
                strokeDasharray={MSG_S[t].dash}
                markerEnd={`url(#leg-${t})`} />
            </svg>
            {t.charAt(0) + t.slice(1).toLowerCase()}
          </span>
        ))}
        {/* Transition dot */}
        <span className="flex items-center gap-1.5">
          <svg width={10} height={10}>
            <circle cx={5} cy={5} r={4} fill="#10B981" stroke="#0F172A" strokeWidth={1.5} />
          </svg>
          State change
        </span>
      </div>

      {/* ── SVG diagram ───────────────────────────────────────────── */}
      <div ref={wrapRef} className="relative flex-1 min-h-0 overflow-y-auto overflow-x-hidden">
        <svg width={w} height={svgH} style={{ display: 'block' }}>
          <defs>
            {(['REQUEST', 'REPLY'] as const).map(t => (
              <marker key={t} id={`arr-${t}`} markerWidth="8" markerHeight="8"
                refX="7" refY="4" orient="auto">
                <path d="M0,0 L8,4 L0,8 Z" fill={MSG_S[t].color} />
              </marker>
            ))}
          </defs>

          {/* Vertical grid at each tick */}
          {ticks.map(t => (
            <line key={t}
              x1={xScale(t)} y1={T_PAD}
              x2={xScale(t)} y2={axisY}
              stroke="#1E293B" strokeWidth={1} strokeDasharray="3 4" />
          ))}

          {/* ── Node lanes ─────────────────────────────────────── */}
          {nodeIds.map((nid, i) => {
            const y  = T_PAD + i * LANE_H;
            const cy = y + LANE_H / 2;
            return (
              <g key={nid}>
                {/* Subtle alternating background */}
                {i % 2 === 0 && (
                  <rect x={LEFT_W} y={y} width={drawW} height={LANE_H}
                    fill="rgba(255,255,255,0.018)" />
                )}
                {/* Lane separator */}
                <line x1={LEFT_W} y1={y + LANE_H} x2={LEFT_W + drawW} y2={y + LANE_H}
                  stroke="rgba(30,41,59,0.6)" strokeWidth={1} />
                {/* Node label */}
                <text x={LEFT_W - 8} y={cy} dy="0.35em"
                  textAnchor="end" fontSize={11} fill="#94A3B8"
                  fontFamily="ui-monospace,SFMono-Regular,monospace">
                  {nid}
                </text>
                {/* Base process line (RELEASED state) */}
                <line x1={LEFT_W} y1={cy} x2={LEFT_W + drawW} y2={cy}
                  stroke="#2D3F55" strokeWidth={1.5} />
              </g>
            );
          })}

          {/* ── State interval bands ───────────────────────────── */}
          {intervals.map((iv, i) => {
            const sc  = STATE_S[iv.state];
            const x1  = xScale(iv.fromTs);
            const x2  = xScale(iv.toTs);
            const cy  = lineY(iv.nodeId);
            const y   = laneTop(iv.nodeId);
            const ww  = Math.max(0, x2 - x1);
            return (
              <g key={`iv-${i}`} style={{ cursor: 'default' }}
                onMouseMove={e => showTip(e, iv.nodeId, [
                  `State: ${iv.state}`,
                  `From ts ${iv.fromTs} → ${iv.toTs === maxTs + 3 ? 'now' : iv.toTs}`,
                ])}
                onMouseLeave={() => setTip(null)}
              >
                {sc.bg !== 'none' && (
                  <rect x={x1} y={y + 6} width={ww} height={LANE_H - 12}
                    fill={sc.bg} rx={3} />
                )}
                {/* Thicker colored segment on the process line */}
                <line x1={x1} y1={cy} x2={x2} y2={cy}
                  stroke={sc.stroke} strokeWidth={3} strokeLinecap="round" />
              </g>
            );
          })}

          {/* ── Message arrows ─────────────────────────────────── */}
          {arrows.map((a, i) => {
            const sx = xScale(a.ts);
            const ex = sx + msgDx;
            const sy = lineY(a.from);
            const ey = lineY(a.to);
            const sc = MSG_S[a.kind];
            return (
              <g key={`arr-${i}`} style={{ cursor: 'default' }}
                onMouseMove={e => showTip(e, a.kind, [
                  `${a.from}  →  ${a.to}`,
                  `Lamport ts: ${a.ts}`,
                ])}
                onMouseLeave={() => setTip(null)}
              >
                {/* Wide transparent hit-area */}
                <line x1={sx} y1={sy} x2={ex} y2={ey}
                  stroke="transparent" strokeWidth={10} />
                {/* Visible arrow */}
                <line x1={sx} y1={sy} x2={ex} y2={ey}
                  stroke={sc.color} strokeWidth={1.5} opacity={0.88}
                  strokeDasharray={sc.dash}
                  markerEnd={`url(#arr-${a.kind})`} />
              </g>
            );
          })}

          {/* ── State-change dots ──────────────────────────────── */}
          {dots.map((d, i) => {
            const sc = STATE_S[d.to] ?? STATE_S.RELEASED;
            const cx = xScale(d.ts);
            const cy = lineY(d.nodeId);
            return (
              <circle key={`dot-${i}`}
                cx={cx} cy={cy} r={DOT_R}
                fill={sc.dot} stroke="#0F172A" strokeWidth={1.5}
                style={{ cursor: 'default' }}
                onMouseMove={e => showTip(e, d.nodeId, [
                  `${d.from}  →  ${d.to}`,
                  `ts: ${d.ts}`,
                ])}
                onMouseLeave={() => setTip(null)}
              />
            );
          })}

          {/* ── X-axis ─────────────────────────────────────────── */}
          <line x1={LEFT_W} y1={axisY} x2={LEFT_W + drawW} y2={axisY}
            stroke="#334155" strokeWidth={1} />
          {ticks.map(t => {
            const x = xScale(t);
            return (
              <g key={`tick-${t}`}>
                <line x1={x} y1={axisY} x2={x} y2={axisY + 4}
                  stroke="#475569" strokeWidth={1} />
                <text x={x} y={axisY + 15} textAnchor="middle"
                  fontSize={10} fill="#64748B"
                  fontFamily="ui-monospace,SFMono-Regular,monospace">
                  {t}
                </text>
              </g>
            );
          })}
          <text x={LEFT_W + drawW / 2} y={axisY + 28}
            textAnchor="middle" fontSize={10} fill="#475569"
            fontFamily="ui-sans-serif,system-ui,sans-serif">
            Lamport Clock
          </text>
        </svg>

        {/* ── Tooltip ──────────────────────────────────────────── */}
        {tip && (
          <div
            className="absolute z-20 pointer-events-none rounded-md px-2.5 py-2
                        bg-slate-800/95 border border-slate-600/70 shadow-xl
                        text-xs text-slate-200 whitespace-nowrap"
            style={{ left: tip.x, top: tip.y }}
          >
            <div className="font-semibold text-white mb-0.5">{tip.title}</div>
            {tip.rows.map((r, i) => (
              <div key={i} className="text-slate-400">{r}</div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
};
