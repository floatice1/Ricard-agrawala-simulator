import React, { useEffect, useMemo, useRef, useState } from 'react';
import { useSimulationStore } from '../store/simulationStore';

const iconFor = (eventType: string) => {
  if (eventType === 'STATE_CHANGE') return '●';
  if (eventType === 'MESSAGE_SENT') return '➜';
  if (eventType === 'FAULT_INJECTED') return '⚠';
  if (eventType === 'TIMEOUT') return '⏱';
  return '•';
};

const colorFor = (eventType: string) => {
  if (eventType === 'STATE_CHANGE') return '#10B981';
  if (eventType === 'MESSAGE_SENT') return '#60A5FA';
  if (eventType === 'FAULT_INJECTED') return '#EF4444';
  if (eventType === 'TIMEOUT') return '#F59E0B';
  return '#94A3B8';
};

export const LogPanel: React.FC = () => {
  const logs = useSimulationStore((s) => s.logs);
  const [nodeFilter, setNodeFilter] = useState<string>('');
  const containerRef = useRef<HTMLDivElement | null>(null);

  const filtered = useMemo(() => {
    const f = nodeFilter.trim();
    if (!f) return logs;
    return logs.filter((l) => l.nodeId === f);
  }, [logs, nodeFilter]);

  useEffect(() => {
    const el = containerRef.current;
    if (!el) return;
    el.scrollTop = el.scrollHeight;
  }, [filtered.length]);

  return (
    <div className="flex h-full flex-col">
      <div className="mb-2 flex items-center justify-between gap-2">
        <div className="text-sm text-slate-400">LogPanel</div>
        <input
          className="w-32 rounded-md border border-slate-700 bg-slate-900/40 px-2 py-1 text-xs text-slate-200 outline-none focus:border-appAccent"
          placeholder="filter nodeId"
          value={nodeFilter}
          onChange={(e) => setNodeFilter(e.target.value)}
        />
      </div>

      <div
        ref={containerRef}
        className="log-mono h-full overflow-auto rounded-lg border border-slate-700/60 bg-slate-900/20 p-3 text-xs text-slate-200"
      >
        {filtered.length === 0 ? (
          <div className="text-slate-500">Brak logów.</div>
        ) : (
          <div className="space-y-2">
            {filtered.map((l) => {
              const color = colorFor(l.eventType);
              return (
                <div key={l.id} className="flex gap-2">
                  <span style={{ color }} className="w-4 text-center">
                    {iconFor(l.eventType)}
                  </span>
                  <div className="min-w-0 flex-1">
                    <div className="flex items-center justify-between gap-2">
                      <div className="truncate">
                        <span className="text-slate-400">{l.occurredAt}</span>{' '}
                        <span className="text-slate-300">{l.nodeId}</span>{' '}
                        <span style={{ color }} className="font-semibold">
                          {l.eventType}
                        </span>
                      </div>
                    </div>
                    <div className="mt-1 break-words text-slate-300/90">{l.payload}</div>
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </div>
    </div>
  );
};

