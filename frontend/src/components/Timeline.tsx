import React, { useRef, useState, useEffect, useMemo } from 'react';
import { useSimulationStore } from '../store/simulationStore';

// ── Layout ─────────────────────────────────────────────────────────────
const LANE_H     = 62;
const MIN_LANE_H = 38;
const LEFT_W     = 84;
const R_PAD      = 20;
const T_PAD      = 10;
const AXIS_H     = 34;
const DOT_R      = 4.5;

// ── Visual styles per state ────────────────────────────────────────────
const STATE_S = {
  RELEASED:    { bg: 'none',                    stroke: '#475569', dot: '#475569' },
  WANTED:      { bg: 'rgba(245,158,11,0.13)',   stroke: '#F59E0B', dot: '#F59E0B' },
  HELD:        { bg: 'rgba(16,185,129,0.15)',   stroke: '#10B981', dot: '#10B981' },
  CRASHED:     { bg: 'rgba(239,68,68,0.13)',    stroke: '#EF4444', dot: '#EF4444' },
  PARTITIONED: { bg: 'rgba(139,92,246,0.13)',   stroke: '#8B5CF6', dot: '#8B5CF6' },
  BYZANTINE:   { bg: 'rgba(236,72,153,0.13)',   stroke: '#EC4899', dot: '#EC4899' },
  CASCADE:     { bg: 'rgba(249,115,22,0.13)',   stroke: '#F97316', dot: '#F97316' },
} as const;

type KnownState = keyof typeof STATE_S;

const resolveState = (state: string): KnownState =>
  (state in STATE_S ? state : 'CRASHED') as KnownState;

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
  const [w, setW] = useState(0);
  const [tip, setTip] = useState<Tip | null>(null);

  // ── Responsive width ─────────────────────────────────────────────
  useEffect(() => {
    const el = wrapRef.current;
    if (!el) return;
    const ro = new ResizeObserver(es => setW(es[0].contentRect.width));
    ro.observe(el);
    setW(el.clientWidth);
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
      if (e.nodeId && e.nodeId !== 'SYSTEM') ids.add(e.nodeId);
      const { from, to } = e.d as { from?: string; to?: string };
      if (typeof from === 'string' && from.includes('-')) ids.add(from);
      if (typeof to   === 'string' && to.includes('-'))   ids.add(to);
    });
    const toNum = (v: string) => parseInt(v.replace(/\D/g, ''), 10) || 0;
    return [...ids].sort((a, b) => toNum(a) - toNum(b));
  }, [items, nodesMap]);

  // ── Event-index helpers ───────────────────────────────────────────
  // x-axis = ordinal position of each event in the received stream.
  // Every event gets an equally-spaced slot, so fast gRPC handshakes
  // are just as readable as long CS hold periods, and causal ordering
  // is always preserved (events arrive in the order they were broadcast).
  const itemIndex = useMemo(() => {
    const m = new Map<string, number>();
    items.forEach((e, i) => m.set(e.id, i));
    return m;
  }, [items]);

  const maxIdx = Math.max(items.length - 1, 8);

  // ── State intervals (data only, no pixel coords) ──────────────────
  type Interval = { nodeId: string; state: KnownState; fromTs: number; toTs: number };
  const intervals = useMemo<Interval[]>(() => {
    const changes = items
      .filter(e => e.eventType === 'STATE_CHANGE')
      .map(e => ({
        nodeId: e.nodeId,
        to:     (e.d.to as KnownState) ?? 'RELEASED',
        ts:     itemIndex.get(e.id) ?? 0,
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
      if (state !== 'RELEASED') out.push({ nodeId, state, fromTs: ts, toTs: maxIdx + 2 });
    });
    return out;
  }, [items, nodeIds, maxIdx, itemIndex]);

  // ── Message arrows ────────────────────────────────────────────────
  // sendTs / recvTs are event indices.
  // REQUEST(A→B) arrival = index of first REPLY(B→A) received after request.
  // REPLY(B→A)   arrival = index of first HELD event on A received after reply.
  type Arrow = { from: string; to: string; kind: 'REQUEST' | 'REPLY'; sendTs: number; recvTs: number };
  const arrows = useMemo<Arrow[]>(() => {
    const msgSents     = items.filter(e => e.eventType === 'MESSAGE_SENT');
    const stateChanges = items.filter(e => e.eventType === 'STATE_CHANGE');

    const sortedReplies = [...msgSents]
      .filter(e => e.d.msgType === 'REPLY')
      .sort((a, b) => (itemIndex.get(a.id) ?? 0) - (itemIndex.get(b.id) ?? 0));

    const sortedHeld = [...stateChanges]
      .filter(e => (e.d.to as string) === 'HELD')
      .sort((a, b) => (itemIndex.get(a.id) ?? 0) - (itemIndex.get(b.id) ?? 0));

    return msgSents
      .map(e => {
        const from       = e.d.from as string;
        const to         = e.d.to   as string;
        const kind       = e.d.msgType as 'REQUEST' | 'REPLY';
        const sendIdx    = itemIndex.get(e.id) ?? 0;
        let recvTs: number;
        if (kind === 'REQUEST') {
          const reply = sortedReplies.find(r =>
            r.d.from === to && r.d.to === from &&
            (itemIndex.get(r.id) ?? 0) > sendIdx
          );
          recvTs = reply
            ? Math.max(sendIdx + 1, itemIndex.get(reply.id) ?? sendIdx + 2)
            : sendIdx + 2;
        } else {
          const held = sortedHeld.find(s =>
            s.nodeId === to &&
            (itemIndex.get(s.id) ?? 0) > sendIdx
          );
          recvTs = held
            ? Math.max(sendIdx + 1, itemIndex.get(held.id) ?? sendIdx + 2)
            : sendIdx + 2;
        }

        return { from, to, kind, sendTs: sendIdx, recvTs };
      })
      .filter(a => nodeIds.includes(a.from) && nodeIds.includes(a.to) && a.from !== a.to);
  }, [items, nodeIds, itemIndex]);

  // ── State transition dots ─────────────────────────────────────────
  type Dot = { nodeId: string; from: KnownState; to: KnownState; ts: number; lamport: number };
  const dots = useMemo<Dot[]>(() =>
    items
      .filter(e => e.eventType === 'STATE_CHANGE')
      .map(e => ({
        nodeId:  e.nodeId,
        from:    (e.d.from as KnownState) ?? 'RELEASED',
        to:      (e.d.to   as KnownState) ?? 'RELEASED',
        ts:      itemIndex.get(e.id) ?? 0,
        lamport: (e.d.timestamp as number) ?? 0,
      })),
    [items, itemIndex]);

  // ── Axis ticks ────────────────────────────────────────────────────
  const ticks = useMemo(() => {
    const step = maxIdx <= 20 ? 2 : maxIdx <= 50 ? 5 : 10;
    const arr: number[] = [];
    for (let t = 0; t <= maxIdx + 2; t += step) arr.push(t);
    return arr;
  }, [maxIdx]);

  // ── Pixel helpers (recalculated each render — cheap arithmetic) ───
  const drawW  = Math.max(1, w - LEFT_W - R_PAD);
  const xScale = (idx: number) => LEFT_W + (idx / (maxIdx + 2)) * drawW;
  const laneTop = (id: string) => T_PAD + nodeIds.indexOf(id) * LANE_H;
  const lineY   = (id: string) => laneTop(id) + LANE_H / 2;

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
        {(['WANTED', 'HELD', 'CRASHED', 'PARTITIONED', 'BYZANTINE', 'CASCADE'] as const).map(s => (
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
      <div ref={wrapRef} className="relative flex-1 min-h-0 min-w-0 overflow-y-auto overflow-x-hidden">
        <svg width={w || 1} height={svgH} style={{ display: w > 0 ? 'block' : 'none' }}>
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
            const sc  = STATE_S[resolveState(iv.state)];
            const x1  = xScale(iv.fromTs);
            const x2  = xScale(iv.toTs);
            const cy  = lineY(iv.nodeId);
            const y   = laneTop(iv.nodeId);
            const ww  = Math.max(0, x2 - x1);
            return (
              <g key={`iv-${i}`} style={{ cursor: 'default' }}
                onMouseMove={e => showTip(e, iv.nodeId, [
                  `State: ${iv.state}`,
                  `#${iv.fromTs} → ${iv.toTs >= maxIdx + 1 ? 'now' : `#${iv.toTs}`}`,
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
            const sx = xScale(a.sendTs);
            const ex = xScale(a.recvTs);
            const sy = lineY(a.from);
            const ey = lineY(a.to);
            const sc = MSG_S[a.kind];
            return (
              <g key={`arr-${i}`} style={{ cursor: 'default' }}
                onMouseMove={e => showTip(e, a.kind, [
                  `${a.from}  →  ${a.to}`,
                  `Send: #${a.sendTs}  Recv: ~#${a.recvTs}`,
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
                {/* Receive marker — dot at arrival point */}
                <circle cx={ex} cy={ey} r={2.5}
                  fill={sc.color} opacity={0.8} />
              </g>
            );
          })}

          {/* ── State-change dots ──────────────────────────────── */}
          {dots.map((d, i) => {
            const sc = STATE_S[d.to] ?? STATE_S.RELEASED;
            const cx = xScale(d.ts);
            const cy = lineY(d.nodeId);
            return (
              <g key={`dot-${i}`}>
                <circle
                  cx={cx} cy={cy} r={DOT_R}
                  fill={sc.dot} stroke="#0F172A" strokeWidth={1.5}
                  style={{ cursor: 'default' }}
                  onMouseMove={e => showTip(e, d.nodeId, [
                    `${d.from}  →  ${d.to}`,
                    `event #${d.ts}  (L${d.lamport})`,
                  ])}
                  onMouseLeave={() => setTip(null)}
                />
                {/* Lamport clock label above the dot */}
                <text x={cx} y={cy - DOT_R - 3}
                  textAnchor="middle" fontSize={8}
                  fill={sc.dot} opacity={0.75}
                  fontFamily="ui-monospace,SFMono-Regular,monospace"
                  style={{ pointerEvents: 'none', userSelect: 'none' }}>
                  L{d.lamport}
                </text>
              </g>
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
            Event index  ·  dots labeled with Lamport clock (L)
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
