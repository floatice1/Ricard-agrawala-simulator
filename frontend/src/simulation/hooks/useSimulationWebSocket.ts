import { useEffect } from 'react';
import { useSimulationStore } from '../../store/simulationStore';
import { ingestEvent } from '../events/simulationEventHandler';
import type { SimulationEvent } from '../types/simulation.types';

export type UseSimulationWebSocketArgs = {
  wsUrl: string;
  enabled: boolean;
};

export const useSimulationWebSocket = ({ wsUrl, enabled }: UseSimulationWebSocketArgs) => {
  const updateNodeState = useSimulationStore((s) => s.updateNodeState);
  const upsertNodes     = useSimulationStore((s) => s.upsertNodes);
  const addMessage      = useSimulationStore((s) => s.addMessage);
  const appendLog       = useSimulationStore((s) => s.appendLog);
  const injectFault     = useSimulationStore((s) => s.injectFault);
  const hasNode         = useSimulationStore((s) => s.hasNode);

  useEffect(() => {
    if (!enabled) return;

    const ws = new WebSocket(wsUrl);

    ws.onmessage = (ev) => {
      try {
        const event = JSON.parse(ev.data as string) as SimulationEvent;
        ingestEvent(event, { updateNodeState, upsertNodes, addMessage, appendLog, injectFault, hasNode });
      } catch {
        // ignore malformed payloads
      }
    };

    ws.onerror = () => console.warn('[WS] connection error');

    return () => ws.close();
  }, [enabled, wsUrl, updateNodeState, upsertNodes, addMessage, appendLog, injectFault, hasNode]);
};
