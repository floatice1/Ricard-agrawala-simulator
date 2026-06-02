import { describe, it, expect, vi, beforeEach } from 'vitest';
import { ingestEvent } from '../simulation/events/simulationEventHandler';
import type { SimulationEvent } from '../simulation/types/simulation.types';

const makeActions = (overrides: Partial<Parameters<typeof ingestEvent>[1]> = {}) => ({
  updateNodeState: vi.fn(),
  upsertNodes: vi.fn(),
  addMessage: vi.fn(),
  appendLog: vi.fn(),
  injectFault: vi.fn(),
  hasNode: vi.fn().mockReturnValue(true),
  ...overrides,
});

describe('ingestEvent', () => {
  let actions: ReturnType<typeof makeActions>;

  beforeEach(() => {
    actions = makeActions();
  });

  it('STATE_CHANGE: calls updateNodeState and appendLog', () => {
    const event: SimulationEvent = { type: 'STATE_CHANGE', nodeId: 'node-1', from: 'RELEASED', to: 'WANTED', timestamp: 1 };
    ingestEvent(event, actions);
    expect(actions.updateNodeState).toHaveBeenCalledWith('node-1', 'WANTED', 1);
    expect(actions.appendLog).toHaveBeenCalledOnce();
  });

  it('STATE_CHANGE: skipped when node not in store', () => {
    actions.hasNode.mockReturnValue(false);
    const event: SimulationEvent = { type: 'STATE_CHANGE', nodeId: 'node-1', from: 'RELEASED', to: 'WANTED', timestamp: 1 };
    ingestEvent(event, actions);
    expect(actions.updateNodeState).not.toHaveBeenCalled();
  });

  it('MESSAGE_SENT: calls addMessage and appendLog', () => {
    const event: SimulationEvent = { type: 'MESSAGE_SENT', from: 'node-1', to: 'node-2', msgType: 'REQUEST', lamportTs: 5 };
    ingestEvent(event, actions);
    expect(actions.addMessage).toHaveBeenCalledWith({ from: 'node-1', to: 'node-2', msgType: 'REQUEST', lamportTs: 5 });
    expect(actions.appendLog).toHaveBeenCalledOnce();
  });

  it('MESSAGE_SENT: skipped when sender not in store', () => {
    actions.hasNode.mockImplementation((id: string) => id !== 'node-1');
    const event: SimulationEvent = { type: 'MESSAGE_SENT', from: 'node-1', to: 'node-2', msgType: 'REQUEST', lamportTs: 5 };
    ingestEvent(event, actions);
    expect(actions.addMessage).not.toHaveBeenCalled();
  });

  it('TIMEOUT: appends log only', () => {
    const event: SimulationEvent = { type: 'TIMEOUT', waitingNode: 'node-1', crashedNode: 'node-2' };
    ingestEvent(event, actions);
    expect(actions.appendLog).toHaveBeenCalledOnce();
    expect(actions.updateNodeState).not.toHaveBeenCalled();
  });

  it('TIMEOUT: skipped when node not in store', () => {
    actions.hasNode.mockReturnValue(false);
    const event: SimulationEvent = { type: 'TIMEOUT', waitingNode: 'node-1', crashedNode: 'node-2' };
    ingestEvent(event, actions);
    expect(actions.appendLog).not.toHaveBeenCalled();
  });

  it('FAULT_INJECTED: calls injectFault and appendLog', () => {
    const event: SimulationEvent = { type: 'FAULT_INJECTED', nodeId: 'node-1', faultType: 'CRASH' };
    ingestEvent(event, actions);
    expect(actions.injectFault).toHaveBeenCalledWith('node-1', 'CRASH');
    expect(actions.appendLog).toHaveBeenCalledOnce();
  });

  it('FAULT_INJECTED: skipped when node not in store', () => {
    actions.hasNode.mockReturnValue(false);
    const event: SimulationEvent = { type: 'FAULT_INJECTED', nodeId: 'node-1', faultType: 'CRASH' };
    ingestEvent(event, actions);
    expect(actions.injectFault).not.toHaveBeenCalled();
  });

  it('SNAPSHOT: calls upsertNodes and addMessage for each message', () => {
    const event: SimulationEvent = {
      type: 'SNAPSHOT',
      nodes: [{ id: 'node-1', host: 'localhost', port: 9001, state: 'RELEASED', lamportClock: 0 }],
      messages: [{ id: 'm1', from: 'node-1', to: 'node-2', msgType: 'REQUEST', lamportTs: 1, createdAt: 0 }],
    };
    ingestEvent(event, actions);
    expect(actions.upsertNodes).toHaveBeenCalledWith(event.nodes);
    expect(actions.addMessage).toHaveBeenCalledOnce();
    expect(actions.appendLog).toHaveBeenCalledOnce();
  });
});
