export type NodeState = 'RELEASED' | 'WANTED' | 'HELD' | 'CRASHED' | 'PARTITIONED' | 'BYZANTINE' | 'CASCADE';

export type FaultType = 'CRASH' | 'NETWORK_PARTITION' | 'LATENCY' | 'BYZANTINE' | 'CASCADE' | 'RECOVER';

export type SimulationNode = {
  id: string;
  host: string;
  port: number;
  state: NodeState;
  lamportClock: number;
};

export type MessageType = 'REQUEST' | 'REPLY' | 'HEARTBEAT';

export type Message = {
  id: string;
  from: string;
  to: string;
  msgType: MessageType;
  lamportTs: number;
  createdAt: number;
};

export type SimulationEventType =
  | 'STATE_CHANGE'
  | 'MESSAGE_SENT'
  | 'FAULT_INJECTED'
  | 'TIMEOUT'
  | 'SNAPSHOT';

export type SimulationEvent =
  | {
      type: 'STATE_CHANGE';
      nodeId: string;
      from: NodeState;
      to: NodeState;
      timestamp: number;
    }
  | {
      type: 'MESSAGE_SENT';
      from: string;
      to: string;
      msgType: 'REQUEST' | 'REPLY';
      lamportTs: number;
    }
  | {
      type: 'FAULT_INJECTED';
      nodeId: string;
      faultType: FaultType;
    }
  | {
      type: 'TIMEOUT';
      waitingNode: string;
      crashedNode: string;
    }
  | {
      type: 'SNAPSHOT';
      nodes: SimulationNode[];
      messages: Message[];
    };

export type EventLog = {
  id: string;
  nodeId: string;
  eventType: string;
  payload: string;
  occurredAt: string;
};
