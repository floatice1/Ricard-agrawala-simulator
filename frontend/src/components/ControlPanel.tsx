import React, { useMemo, useState } from 'react';
import type { AuthRole } from '../app/App';
import { createApiClient } from '../api/apiClient';
import { useSimulationStore } from '../store/simulationStore';
import type { FaultType } from '../types/simulation.types';

export type ControlPanelProps = {
  apiBaseUrl: string;
  accessToken: string;
  role: AuthRole;
};

const MIN_NODES = 2;
const MAX_NODES = 6;

const MIN_CS_SECONDS = 1;
const MAX_CS_SECONDS = 10;
const DEFAULT_CS_SECONDS = 5;

export const ControlPanel: React.FC<ControlPanelProps> = ({ apiBaseUrl, accessToken, role }) => {
  const nodesMap = useSimulationStore((s) => s.nodes);
  const nodes = useMemo(() => Array.from(nodesMap.values()), [nodesMap]);
  const resetSimulation = useSimulationStore((s) => s.resetSimulation);

  const [nodeCount, setNodeCount] = useState<number>(3);
  const [selectedNodeId, setSelectedNodeId] = useState<string>('');
  const [csDurationSeconds, setCsDurationSeconds] = useState<number>(DEFAULT_CS_SECONDS);

  const [faultNodeId, setFaultNodeId] = useState<string>('');
  const [faultType, setFaultType] = useState<FaultType>('CRASH');
  const [latencyMs, setLatencyMs] = useState<number>(500);

  const client = useMemo(() => createApiClient({ baseUrl: apiBaseUrl }), [apiBaseUrl]);

  const start = async () => {
    resetSimulation();
    await client.post('/api/simulation/start', { nodeCount });
  };

  const requestCs = async () => {
    if (!selectedNodeId) return;
    await client.post(`/api/simulation/node/${encodeURIComponent(selectedNodeId)}/request-cs`);
  };

  const reset = async () => {
    await client.post('/api/simulation/reset');
    resetSimulation();
  };

  const updateCsDuration = async (seconds: number) => {
    await client.post('/api/simulation/config', { criticalSectionDurationMs: seconds * 1000 });
  };

  const injectFault = async () => {
    if (!faultNodeId) return;
    const payload: { nodeId: string; faultType: FaultType; latencyMs?: number } = {
      nodeId: faultNodeId,
      faultType
    };
    if (faultType === 'LATENCY') payload.latencyMs = latencyMs;
    await client.post('/api/admin/fault-inject', payload);
  };

  return (
    <div className="surface rounded-xl border border-slate-700/60 p-2">
      <div className="mb-2 text-xs text-slate-400">ControlPanel</div>

      <div className="grid grid-cols-1 gap-2">
        <div className="rounded-lg border border-slate-700/60 bg-slate-900/20 p-2">
          <div className="mb-1.5 text-[13px] font-semibold text-slate-300">Start symulacji</div>
          <div className="flex items-center gap-2">
            <input
              type="range"
              min={MIN_NODES}
              max={MAX_NODES}
              value={nodeCount}
              onChange={(e) => setNodeCount(Number(e.target.value))}
              className="w-full"
            />
            <div className="log-mono w-8 text-right text-[12px] text-slate-200">{nodeCount}</div>
            <button
              type="button"
              onClick={() => void start()}
              className="rounded-md bg-appAccent px-2.5 py-1 text-[12px] font-semibold text-slate-950"
            >
              Start
            </button>
          </div>
        </div>

        <div className="rounded-lg border border-slate-700/60 bg-slate-900/20 p-2">
          <div className="mb-1.5 text-[13px] font-semibold text-slate-300">Czas w sekcji krytycznej</div>
          <div className="flex items-center gap-2">
            <input
              type="range"
              min={MIN_CS_SECONDS}
              max={MAX_CS_SECONDS}
              value={csDurationSeconds}
              onChange={(e) => {
                const next = Number(e.target.value);
                setCsDurationSeconds(next);
                void updateCsDuration(next);
              }}
              className="w-full"
            />
            <div className="log-mono w-8 text-right text-[12px] text-slate-200">{csDurationSeconds}s</div>
          </div>
        </div>

        <div className="rounded-lg border border-slate-700/60 bg-slate-900/20 p-2">
          <div className="mb-1.5 text-[13px] font-semibold text-slate-300">Żądanie sekcji krytycznej</div>
          <div className="flex items-center gap-2">
            <select
              className="w-full rounded-md border border-slate-700 bg-slate-900/40 px-1.5 py-0.5 text-[12px] text-slate-200 outline-none focus:border-appAccent"
              value={selectedNodeId}
              onChange={(e) => setSelectedNodeId(e.target.value)}
            >
              <option value="">Wybierz węzeł…</option>
              {nodes.map((n) => (
                <option key={n.id} value={n.id}>
                  {n.id}
                </option>
              ))}
            </select>
            <button
              type="button"
              onClick={() => void requestCs()}
              className="rounded-md border border-slate-600/70 bg-slate-900/30 px-2.5 py-1 text-[12px] hover:border-slate-500"
            >
              Żądaj
            </button>
          </div>
        </div>

        {role === 'ADMIN' ? (
          <div className="rounded-lg border border-slate-700/60 bg-slate-900/20 p-2">
            <div className="mb-1.5 text-[13px] font-semibold text-slate-300">Fault Injection (ADMIN)</div>
            <div className="grid grid-cols-1 gap-1.5">
              <select
                className="w-full rounded-md border border-slate-700 bg-slate-900/40 px-1.5 py-0.5 text-[12px] text-slate-200 outline-none focus:border-appAccent"
                value={faultNodeId}
                onChange={(e) => setFaultNodeId(e.target.value)}
              >
                <option value="">Wybierz węzeł…</option>
                {nodes.map((n) => (
                  <option key={n.id} value={n.id}>
                    {n.id}
                  </option>
                ))}
              </select>
              <div className="flex items-center gap-1.5">
                <select
                  className="w-full rounded-md border border-slate-700 bg-slate-900/40 px-1.5 py-0.5 text-[12px] text-slate-200 outline-none focus:border-appAccent"
                  value={faultType}
                  onChange={(e) => setFaultType(e.target.value as FaultType)}
                >
                  <option value="CRASH">CRASH</option>
                  <option value="NETWORK_PARTITION">NETWORK_PARTITION</option>
                  <option value="LATENCY">LATENCY</option>
                </select>
                {faultType === 'LATENCY' ? (
                  <input
                    className="log-mono w-20 rounded-md border border-slate-700 bg-slate-900/40 px-1.5 py-0.5 text-[12px] text-slate-200 outline-none focus:border-appAccent"
                    value={latencyMs}
                    onChange={(e) => setLatencyMs(Number(e.target.value))}
                    inputMode="numeric"
                    placeholder="ms"
                  />
                ) : null}
                <button
                  type="button"
                  onClick={() => void injectFault()}
                  className="rounded-md border border-slate-600/70 bg-slate-900/30 px-2.5 py-1 text-[12px] hover:border-slate-500"
                >
                  Wstrzyknij
                </button>
              </div>
            </div>
          </div>
        ) : null}

        <button
          type="button"
          onClick={() => void reset()}
          className="rounded-md border border-slate-600/70 bg-slate-900/30 px-2.5 py-1 text-[12px] hover:border-slate-500"
        >
          Reset
        </button>
      </div>
    </div>
  );
};

