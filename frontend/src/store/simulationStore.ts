import { create } from 'zustand';
import { useEffect, useMemo } from 'react';
import type { EventLog, Message, NodeState, SimulationEvent, SimulationNode } from '../types/simulation.types';

const MESSAGE_TTL_MS = 1500;

export type SimulationStoreState = {
  nodes: Map<string, SimulationNode>;
  messages: Message[];
  logs: EventLog[];
  latencyNodes: Set<string>;

  accessToken: string | null;
  refreshToken: string | null;
  userId: string | null;
  role: 'USER' | 'ADMIN' | null;

  updateNodeState: (nodeId: string, to: NodeState, lamportClock?: number) => void;
  upsertNodes: (nodes: SimulationNode[]) => void;
  addMessage: (msg: Omit<Message, 'id' | 'createdAt'> & Partial<Pick<Message, 'id' | 'createdAt'>>) => void;
  appendLog: (entry: EventLog) => void;
  injectFault: (nodeId: string, faultType: string) => void;
  resetSimulation: () => void;
  setAuth: (auth: { accessToken: string; refreshToken: string; userId: string; role: 'USER' | 'ADMIN' }) => void;
  clearAuth: () => void;

  ingestEvent: (event: SimulationEvent) => void;
};

const nowMs = () => Date.now();

const genId = () => {
  return `${nowMs()}-${Math.random().toString(16).slice(2)}`;
};

export const useSimulationStore = create<SimulationStoreState>((set, get) => ({
  nodes: new Map(),
  messages: [],
  logs: [],
  latencyNodes: new Set(),
  accessToken: null,
  refreshToken: null,
  userId: null,
  role: null,

  setAuth: (auth) => {
    set(() => ({
      accessToken: auth.accessToken,
      refreshToken: auth.refreshToken,
      userId: auth.userId,
      role: auth.role
    }));
  },

  clearAuth: () => {
    set(() => ({
      accessToken: null,
      refreshToken: null,
      userId: null,
      role: null
    }));
  },

  updateNodeState: (nodeId, to, lamportClock) => {
    set((state) => {
      const next = new Map(state.nodes);
      const existing = next.get(nodeId);
      if (!existing) {
        next.set(nodeId, {
          id: nodeId,
          host: 'localhost',
          port: 0,
          state: to,
          lamportClock: lamportClock ?? 0
        });
        return { nodes: next };
      }

      next.set(nodeId, {
        ...existing,
        state: to,
        lamportClock: lamportClock ?? existing.lamportClock
      });

      return { nodes: next };
    });
  },

  upsertNodes: (nodes) => {
    set((state) => {
      const next = new Map(state.nodes);
      for (const n of nodes) {
        next.set(n.id, n);
      }
      return { nodes: next };
    });
  },

  addMessage: (msg) => {
    const id = msg.id ?? genId();
    const createdAt = msg.createdAt ?? nowMs();
    const full: Message = { ...msg, id, createdAt } as Message;

    set((state) => ({
      messages: [...state.messages, full]
    }));

    window.setTimeout(() => {
      set((state) => ({
        messages: state.messages.filter((m) => m.id !== id)
      }));
    }, MESSAGE_TTL_MS);
  },

  appendLog: (entry) => {
    set((state) => ({ logs: [...state.logs, entry] }));
  },

  injectFault: (nodeId, faultType) => {
    if (faultType === 'CRASH') {
      get().updateNodeState(nodeId, 'CRASHED');
    } else if (faultType === 'NETWORK_PARTITION') {
      get().updateNodeState(nodeId, 'PARTITIONED');
    } else if (faultType === 'LATENCY') {
      set((state) => ({ latencyNodes: new Set(state.latencyNodes).add(nodeId) }));
    }
    get().appendLog({
      id: genId(),
      nodeId,
      eventType: 'FAULT_INJECTED',
      payload: JSON.stringify({ nodeId, faultType }),
      occurredAt: new Date().toISOString()
    });
  },

  resetSimulation: () => {
    set(() => ({
      nodes: new Map(),
      messages: [],
      logs: [],
      latencyNodes: new Set()
    }));
  },

  ingestEvent: (event) => {
    const logEvent = (eventType: string, nodeId: string, payload: unknown) => {
      get().appendLog({
        id: genId(),
        nodeId,
        eventType,
        payload: JSON.stringify(payload),
        occurredAt: new Date().toISOString()
      });
    };

    if (event.type === 'STATE_CHANGE') {
      get().updateNodeState(event.nodeId, event.to, event.timestamp);
      logEvent('STATE_CHANGE', event.nodeId, event);
      return;
    }

    if (event.type === 'MESSAGE_SENT') {
      get().addMessage({
        from: event.from,
        to: event.to,
        msgType: event.msgType,
        lamportTs: event.lamportTs
      });
      logEvent('MESSAGE_SENT', event.from, event);
      return;
    }

    if (event.type === 'TIMEOUT') {
      logEvent('TIMEOUT', event.waitingNode, event);
      return;
    }

    if (event.type === 'FAULT_INJECTED') {
      get().injectFault(event.nodeId, event.faultType);
      logEvent('FAULT_INJECTED', event.nodeId, event);
      return;
    }

    if (event.type === 'SNAPSHOT') {
      get().upsertNodes(event.nodes);
      for (const msg of event.messages) {
        get().addMessage(msg);
      }
      logEvent('SNAPSHOT', 'SYSTEM', { nodes: event.nodes.length, messages: event.messages.length });
    }
  }
}));

export type UseSimulationWebSocketArgs = {
  wsUrl: string;
  enabled: boolean;
};

/**
 * React hook that opens a WebSocket connection and dispatches received events
 * into the Zustand store.
 */
export const useSimulationWebSocket = ({ wsUrl, enabled }: UseSimulationWebSocketArgs) => {
  const ingestEvent = useSimulationStore((s) => s.ingestEvent);

  const stableUrl = useMemo(() => wsUrl, [wsUrl]);

  useEffect(() => {
    if (!enabled) return;

    const ws = new WebSocket(stableUrl);

    ws.onmessage = (ev) => {
      try {
        const parsed = JSON.parse(ev.data as string) as SimulationEvent;
        // Debug log for investigating state transitions and message order.
        // eslint-disable-next-line no-console
        console.log(
          `[WS] ${parsed.type}` +
            (parsed as any).nodeId
            ? ` node=${(parsed as any).nodeId}`
            : '',
          (parsed as any).from ? `from=${(parsed as any).from}` : '',
          (parsed as any).to ? `to=${(parsed as any).to}` : '',
          `@ ${Date.now()}`
        );
        ingestEvent(parsed);
      } catch {
        // ignore malformed payloads
      }
    };

    return () => {
      ws.close();
    };
  }, [enabled, ingestEvent, stableUrl]);
};

