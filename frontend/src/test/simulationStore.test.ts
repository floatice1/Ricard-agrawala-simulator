import { describe, it, expect, beforeEach, vi } from 'vitest';
import { useSimulationStore } from '../store/simulationStore';
import type { SimulationNode } from '../simulation/types/simulation.types';

const node = (id: string, state: SimulationNode['state'] = 'RELEASED'): SimulationNode => ({
  id,
  host: 'localhost',
  port: 9001,
  state,
  lamportClock: 0,
});

beforeEach(() => {
  useSimulationStore.getState().resetSimulation();
  vi.useFakeTimers();
});

describe('upsertNodes', () => {
  it('adds nodes to an empty store', () => {
    useSimulationStore.getState().upsertNodes([node('node-1'), node('node-2')]);
    expect(useSimulationStore.getState().nodes.size).toBe(2);
  });

  it('updates an existing node', () => {
    useSimulationStore.getState().upsertNodes([node('node-1', 'RELEASED')]);
    useSimulationStore.getState().upsertNodes([node('node-1', 'WANTED')]);
    expect(useSimulationStore.getState().nodes.get('node-1')?.state).toBe('WANTED');
  });
});

describe('updateNodeState', () => {
  it('updates state and lamportClock for a known node', () => {
    useSimulationStore.getState().upsertNodes([node('node-1')]);
    useSimulationStore.getState().updateNodeState('node-1', 'HELD', 5);
    expect(useSimulationStore.getState().nodes.get('node-1')?.state).toBe('HELD');
    expect(useSimulationStore.getState().nodes.get('node-1')?.lamportClock).toBe(5);
  });

  it('ignores updates for unknown nodes', () => {
    useSimulationStore.getState().updateNodeState('missing', 'HELD');
    expect(useSimulationStore.getState().nodes.size).toBe(0);
  });

  it('does not overwrite a fault state', () => {
    useSimulationStore.getState().upsertNodes([node('node-1', 'CRASHED')]);
    useSimulationStore.getState().updateNodeState('node-1', 'RELEASED');
    expect(useSimulationStore.getState().nodes.get('node-1')?.state).toBe('CRASHED');
  });
});

describe('addMessage', () => {
  it('adds a message with generated id', () => {
    useSimulationStore.getState().upsertNodes([node('node-1'), node('node-2')]);
    useSimulationStore.getState().addMessage({ from: 'node-1', to: 'node-2', msgType: 'REQUEST', lamportTs: 1 });
    expect(useSimulationStore.getState().messages).toHaveLength(1);
  });

  it('removes message after TTL', () => {
    useSimulationStore.getState().upsertNodes([node('node-1'), node('node-2')]);
    useSimulationStore.getState().addMessage({ from: 'node-1', to: 'node-2', msgType: 'REQUEST', lamportTs: 1 });
    vi.advanceTimersByTime(1500);
    expect(useSimulationStore.getState().messages).toHaveLength(0);
  });
});

describe('appendLog', () => {
  it('appends log entries', () => {
    useSimulationStore.getState().appendLog({ id: '1', nodeId: 'node-1', eventType: 'TEST', payload: '{}', occurredAt: '' });
    useSimulationStore.getState().appendLog({ id: '2', nodeId: 'node-1', eventType: 'TEST', payload: '{}', occurredAt: '' });
    expect(useSimulationStore.getState().logs).toHaveLength(2);
  });
});

describe('injectFault', () => {
  beforeEach(() => {
    useSimulationStore.getState().upsertNodes([node('node-1')]);
  });

  it('CRASH sets state to CRASHED', () => {
    useSimulationStore.getState().injectFault('node-1', 'CRASH');
    expect(useSimulationStore.getState().nodes.get('node-1')?.state).toBe('CRASHED');
  });

  it('NETWORK_PARTITION sets state to PARTITIONED', () => {
    useSimulationStore.getState().injectFault('node-1', 'NETWORK_PARTITION');
    expect(useSimulationStore.getState().nodes.get('node-1')?.state).toBe('PARTITIONED');
  });

  it('LATENCY adds node to latencyNodes', () => {
    useSimulationStore.getState().injectFault('node-1', 'LATENCY');
    expect(useSimulationStore.getState().latencyNodes.has('node-1')).toBe(true);
  });

  it('BYZANTINE sets state to BYZANTINE', () => {
    useSimulationStore.getState().injectFault('node-1', 'BYZANTINE');
    expect(useSimulationStore.getState().nodes.get('node-1')?.state).toBe('BYZANTINE');
  });

  it('CASCADE sets state to CASCADE', () => {
    useSimulationStore.getState().injectFault('node-1', 'CASCADE');
    expect(useSimulationStore.getState().nodes.get('node-1')?.state).toBe('CASCADE');
  });

  it('RECOVERED sets state to RELEASED and removes from latencyNodes', () => {
    useSimulationStore.getState().injectFault('node-1', 'LATENCY');
    useSimulationStore.getState().injectFault('node-1', 'RECOVERED');
    expect(useSimulationStore.getState().nodes.get('node-1')?.state).toBe('RELEASED');
    expect(useSimulationStore.getState().latencyNodes.has('node-1')).toBe(false);
  });
});

describe('resetSimulation', () => {
  it('clears all state', () => {
    useSimulationStore.getState().upsertNodes([node('node-1')]);
    useSimulationStore.getState().appendLog({ id: '1', nodeId: 'node-1', eventType: 'T', payload: '{}', occurredAt: '' });
    useSimulationStore.getState().resetSimulation();
    const s = useSimulationStore.getState();
    expect(s.nodes.size).toBe(0);
    expect(s.messages).toHaveLength(0);
    expect(s.logs).toHaveLength(0);
    expect(s.latencyNodes.size).toBe(0);
  });
});

describe('hasNode', () => {
  it('returns true for existing node', () => {
    useSimulationStore.getState().upsertNodes([node('node-1')]);
    expect(useSimulationStore.getState().hasNode('node-1')).toBe(true);
  });

  it('returns false for missing node', () => {
    expect(useSimulationStore.getState().hasNode('missing')).toBe(false);
  });
});
