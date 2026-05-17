import React, { useMemo, useState } from 'react';
import type { AuthRole } from '../auth/auth.types';
import { useSimulationStore } from '../store/simulationStore';
import type { FaultType } from '../simulation/types/simulation.types';
import { useSimulationControls } from '../simulation/hooks/useSimulationControls';
import { useFaultInjection } from '../simulation/hooks/useFaultInjection';

export type ControlPanelProps = {
  apiBaseUrl: string;
  accessToken: string;
  role: AuthRole;
};

const MIN_NODES = 2;
const MAX_NODES = 10;

const MIN_CS_SECONDS = 1;
const MAX_CS_SECONDS = 10;
const DEFAULT_CS_SECONDS = 5;

const MIN_TIMEOUT_SECONDS = 5;
const MAX_TIMEOUT_SECONDS = 120;
const DEFAULT_TIMEOUT_SECONDS = 30;

export const ControlPanel: React.FC<ControlPanelProps> = ({ apiBaseUrl, accessToken, role }) => {
  const nodesMap = useSimulationStore((s) => s.nodes);
  const nodes = useMemo(() => Array.from(nodesMap.values()), [nodesMap]);

  const [nodeCount, setNodeCount] = useState<number>(3);
  const [selectedNodeId, setSelectedNodeId] = useState<string>('');
  const [csDurationSeconds, setCsDurationSeconds] = useState<number>(DEFAULT_CS_SECONDS);
  const [replyTimeoutSeconds, setReplyTimeoutSeconds] = useState<number>(DEFAULT_TIMEOUT_SECONDS);

  const [faultNodeId, setFaultNodeId] = useState<string>('');
  const [faultType, setFaultType] = useState<FaultType>('CRASH');
  const [latencyMs, setLatencyMs] = useState<number>(500);

  const { start, requestCs, reset, configure, recoverNode, loading, error } = useSimulationControls(apiBaseUrl, accessToken);
  const { inject, loading: faultLoading, error: faultError } = useFaultInjection(apiBaseUrl, accessToken);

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
              disabled={loading}
              onClick={() => void start(nodeCount)}
              className="rounded-md bg-appAccent px-2.5 py-1 text-[12px] font-semibold text-slate-950 disabled:opacity-50"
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
                void configure(next * 1000, replyTimeoutSeconds * 1000);
              }}
              className="w-full"
            />
            <div className="log-mono w-8 text-right text-[12px] text-slate-200">{csDurationSeconds}s</div>
          </div>
        </div>

        <div className="rounded-lg border border-slate-700/60 bg-slate-900/20 p-2">
          <div className="mb-1.5 text-[13px] font-semibold text-slate-300">Timeout odpowiedzi</div>
          <div className="flex items-center gap-2">
            <input
              type="range"
              min={MIN_TIMEOUT_SECONDS}
              max={MAX_TIMEOUT_SECONDS}
              value={replyTimeoutSeconds}
              onChange={(e) => {
                const next = Number(e.target.value);
                setReplyTimeoutSeconds(next);
                void configure(csDurationSeconds * 1000, next * 1000);
              }}
              className="w-full"
            />
            <div className="log-mono w-12 text-right text-[12px] text-slate-200">{replyTimeoutSeconds}s</div>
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
              disabled={loading || !selectedNodeId}
              onClick={() => void requestCs(selectedNodeId)}
              className="rounded-md border border-slate-600/70 bg-slate-900/30 px-2.5 py-1 text-[12px] hover:border-slate-500 disabled:opacity-50"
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
                  <option value="BYZANTINE">BYZANTINE</option>
                  <option value="CASCADE">CASCADE</option>
                  <option value="RECOVER">RECOVER</option>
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
                  disabled={faultLoading || loading || !faultNodeId}
                  onClick={() => {
                    if (faultType === 'RECOVER') {
                      void recoverNode(faultNodeId);
                    } else {
                      void inject(faultNodeId, faultType, faultType === 'LATENCY' ? latencyMs : undefined);
                    }
                  }}
                  className="rounded-md border border-slate-600/70 bg-slate-900/30 px-2.5 py-1 text-[12px] hover:border-slate-500 disabled:opacity-50"
                >
                  {faultType === 'RECOVER' ? 'Recover' : 'Wstrzyknij'}
                </button>
              </div>
              {faultError ? (
                <div className="text-[11px] text-red-300">{faultError}</div>
              ) : null}
            </div>
          </div>
        ) : null}

        {error ? (
          <div className="rounded-lg border border-red-500/30 bg-red-500/10 p-1.5 text-[11px] text-red-200">
            {error}
          </div>
        ) : null}

        <button
          type="button"
          disabled={loading}
          onClick={() => void reset()}
          className="rounded-md border border-slate-600/70 bg-slate-900/30 px-2.5 py-1 text-[12px] hover:border-slate-500 disabled:opacity-50"
        >
          Reset
        </button>
      </div>
    </div>
  );
};
