import React, { useMemo } from 'react';
import {
  CartesianGrid,
  ResponsiveContainer,
  Scatter,
  ScatterChart,
  Tooltip,
  XAxis,
  YAxis
} from 'recharts';
import { useSimulationStore } from '../store/simulationStore';

type Point = {
  x: number;
  y: number;
  nodeId: string;
  kind: 'HELD' | 'MSG';
  label: string;
};

const parseJsonSafe = (s: string) => {
  try {
    return JSON.parse(s) as unknown;
  } catch {
    return null;
  }
};

export const Timeline: React.FC = () => {
  const logs = useSimulationStore((s) => s.logs);
  const nodesMap = useSimulationStore((s) => s.nodes);
  const nodes = useMemo(() => Array.from(nodesMap.values()), [nodesMap]);

  const nodeIndex = useMemo(() => {
    const map = new Map<string, number>();
    nodes
      .map((n) => n.id)
      .sort()
      .forEach((id, idx) => map.set(id, idx));
    return map;
  }, [nodes]);

  const points: Point[] = useMemo(() => {
    const result: Point[] = [];

    for (const l of logs) {
      if (l.eventType === 'STATE_CHANGE') {
        const payload = parseJsonSafe(l.payload) as
          | { type: 'STATE_CHANGE'; nodeId: string; to: string; timestamp: number }
          | null;
        if (!payload || payload.type !== 'STATE_CHANGE') continue;
        if (payload.to !== 'HELD') continue;

        const y = nodeIndex.get(payload.nodeId);
        if (y === undefined) continue;

        result.push({
          x: payload.timestamp,
          y,
          nodeId: payload.nodeId,
          kind: 'HELD',
          label: `${payload.nodeId} HELD @ ${payload.timestamp}`
        });
      }

      if (l.eventType === 'MESSAGE_SENT') {
        const payload = parseJsonSafe(l.payload) as
          | { type: 'MESSAGE_SENT'; from: string; to: string; msgType: string; lamportTs: number }
          | null;
        if (!payload || payload.type !== 'MESSAGE_SENT') continue;

        const y = nodeIndex.get(payload.from);
        if (y === undefined) continue;

        result.push({
          x: payload.lamportTs,
          y,
          nodeId: payload.from,
          kind: 'MSG',
          label: `${payload.msgType} ${payload.from}→${payload.to} @ ${payload.lamportTs}`
        });
      }
    }

    return result.sort((a, b) => a.x - b.x);
  }, [logs, nodeIndex]);

  const yTicks = useMemo(() => {
    return Array.from(nodeIndex.entries())
      .sort((a, b) => a[1] - b[1])
      .map(([, idx]) => idx);
  }, [nodeIndex]);

  const yTickFormatter = (value: number) => {
    const entry = Array.from(nodeIndex.entries()).find(([, idx]) => idx === value);
    return entry?.[0] ?? '';
  };

  return (
    <div className="h-full w-full rounded-lg border border-slate-700/60 bg-slate-900/20 p-2">
      <ResponsiveContainer width="100%" height="100%">
        <ScatterChart margin={{ left: 16, right: 16, top: 12, bottom: 12 }}>
          <CartesianGrid stroke="#334155" strokeDasharray="3 3" />
          <XAxis
            type="number"
            dataKey="x"
            name="Lamport"
            stroke="#94A3B8"
            tick={{ fill: '#94A3B8', fontSize: 12 }}
            axisLine={{ stroke: '#475569' }}
          />
          <YAxis
            type="number"
            dataKey="y"
            ticks={yTicks}
            tickFormatter={yTickFormatter}
            stroke="#94A3B8"
            tick={{ fill: '#94A3B8', fontSize: 12 }}
            axisLine={{ stroke: '#475569' }}
            width={56}
          />
          <Tooltip
            cursor={{ stroke: '#6366F1', strokeDasharray: '3 3' }}
            contentStyle={{ background: '#0B1220', border: '1px solid #334155', color: '#E2E8F0' }}
            formatter={(_, __, item) => {
              const p = item.payload as Point;
              return [p.label, p.kind];
            }}
          />
          <Scatter
            data={points.filter((p) => p.kind === 'HELD')}
            fill="#10B981"
            name="HELD"
            shape="circle"
          />
          <Scatter
            data={points.filter((p) => p.kind === 'MSG')}
            fill="#60A5FA"
            name="MSG"
            shape="circle"
          />
        </ScatterChart>
      </ResponsiveContainer>
    </div>
  );
};

