import type { EventLog, Message, NodeState, SimulationEvent, SimulationNode } from '../types/simulation.types';

type IngestActions = {
  updateNodeState: (nodeId: string, to: NodeState, lamportClock?: number) => void;
  upsertNodes: (nodes: SimulationNode[]) => void;
  addMessage: (msg: Omit<Message, 'id' | 'createdAt'> & Partial<Pick<Message, 'id' | 'createdAt'>>) => void;
  appendLog: (entry: EventLog) => void;
  injectFault: (nodeId: string, faultType: string) => void;
  hasNode: (nodeId: string) => boolean;
};

const genId = () => `${Date.now()}-${Math.random().toString(16).slice(2)}`;

export function ingestEvent(event: SimulationEvent, actions: IngestActions): void {
  const logEvent = (eventType: string, nodeId: string, payload: unknown) => {
    actions.appendLog({
      id: genId(),
      nodeId,
      eventType,
      payload: JSON.stringify(payload),
      occurredAt: new Date().toISOString(),
    });
  };

  if (event.type === 'STATE_CHANGE') {
    if (!actions.hasNode(event.nodeId)) return;
    actions.updateNodeState(event.nodeId, event.to, event.timestamp);
    logEvent('STATE_CHANGE', event.nodeId, event);
    return;
  }

  if (event.type === 'MESSAGE_SENT') {
    if (!actions.hasNode(event.from) || !actions.hasNode(event.to)) return;
    actions.addMessage({
      from: event.from,
      to: event.to,
      msgType: event.msgType,
      lamportTs: event.lamportTs,
    });
    logEvent('MESSAGE_SENT', event.from, event);
    return;
  }

  if (event.type === 'TIMEOUT') {
    if (!actions.hasNode(event.waitingNode)) return;
    logEvent('TIMEOUT', event.waitingNode, event);
    return;
  }

  if (event.type === 'FAULT_INJECTED') {
    if (!actions.hasNode(event.nodeId)) return;
    actions.injectFault(event.nodeId, event.faultType);
    logEvent('FAULT_INJECTED', event.nodeId, event);
    return;
  }

  if (event.type === 'SNAPSHOT') {
    actions.upsertNodes(event.nodes);
    for (const msg of event.messages) {
      actions.addMessage(msg);
    }
    logEvent('SNAPSHOT', 'SYSTEM', { nodes: event.nodes.length, messages: event.messages.length });
  }
}
