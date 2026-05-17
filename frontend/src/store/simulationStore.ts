import { create } from 'zustand';
import type { EventLog, Message, NodeState, SimulationNode } from '../simulation/types/simulation.types';

const MESSAGE_TTL_MS = 1500;

export type SimulationStoreState = {
  nodes: Map<string, SimulationNode>;
  messages: Message[];
  logs: EventLog[];
  latencyNodes: Set<string>;

  updateNodeState: (nodeId: string, to: NodeState, lamportClock?: number) => void;
  upsertNodes: (nodes: SimulationNode[]) => void;
  addMessage: (msg: Omit<Message, 'id' | 'createdAt'> & Partial<Pick<Message, 'id' | 'createdAt'>>) => void;
  appendLog: (entry: EventLog) => void;
  injectFault: (nodeId: string, faultType: string) => void;
  resetSimulation: () => void;
  hasNode: (nodeId: string) => boolean;
};

const nowMs = () => Date.now();

const genId = () => `${nowMs()}-${Math.random().toString(16).slice(2)}`;

export const useSimulationStore = create<SimulationStoreState>((set, get) => ({
  nodes: new Map(),
  messages: [],
  logs: [],
  latencyNodes: new Set(),

  updateNodeState: (nodeId, to, lamportClock) => {
    const FAULT_STATES = new Set<string>(['CRASHED', 'PARTITIONED', 'BYZANTINE', 'CASCADE']);
    set((state) => {
      const next = new Map(state.nodes);
      const existing = next.get(nodeId);
      // Node not in store means simulation was reset — ignore stale WebSocket events
      if (!existing) return {};
      // Don't overwrite a fault state with an algorithm state transition
      if (FAULT_STATES.has(existing.state)) return {};
      next.set(nodeId, { ...existing, state: to, lamportClock: lamportClock ?? existing.lamportClock });
      return { nodes: next };
    });
  },

  upsertNodes: (nodes) => {
    set((state) => {
      const next = new Map(state.nodes);
      for (const n of nodes) next.set(n.id, n);
      return { nodes: next };
    });
  },

  addMessage: (msg) => {
    const id = msg.id ?? genId();
    const createdAt = msg.createdAt ?? nowMs();
    const full: Message = { ...msg, id, createdAt } as Message;
    set((state) => ({ messages: [...state.messages, full] }));
    window.setTimeout(() => {
      set((state) => ({ messages: state.messages.filter((m) => m.id !== id) }));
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
    } else if (faultType === 'BYZANTINE') {
      get().updateNodeState(nodeId, 'BYZANTINE');
    } else if (faultType === 'CASCADE') {
      get().updateNodeState(nodeId, 'CASCADE');
    } else if (faultType === 'RECOVERED') {
      // Bypass the fault-state guard by writing directly so RELEASED always wins
      set((state) => {
        const next = new Map(state.nodes);
        const existing = next.get(nodeId);
        if (existing) next.set(nodeId, { ...existing, state: 'RELEASED' });
        return { nodes: next, latencyNodes: new Set([...state.latencyNodes].filter((n) => n !== nodeId)) };
      });
    }
    get().appendLog({
      id: genId(),
      nodeId,
      eventType: 'FAULT_INJECTED',
      payload: JSON.stringify({ nodeId, faultType }),
      occurredAt: new Date().toISOString(),
    });
  },

  resetSimulation: () => {
    set(() => ({ nodes: new Map(), messages: [], logs: [], latencyNodes: new Set() }));
  },

  hasNode: (nodeId) => get().nodes.has(nodeId),
}));
