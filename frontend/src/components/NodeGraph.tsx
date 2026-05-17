import React, { useMemo } from 'react';
import ReactFlow, {
  Background,
  ConnectionLineType,
  Controls,
  Handle,
  Position,
  type Edge,
  type Node,
  type NodeTypes
} from 'reactflow';
import 'reactflow/dist/style.css';
import { useSimulationStore } from '../store/simulationStore';
import type { Message, NodeState } from '../simulation/types/simulation.types';

type NodeData = {
  label: string;
  state: NodeState;
  hasLatency: boolean;
};

const stateColor = (state: NodeState) => {
  if (state === 'RELEASED')    return '#6B7280';
  if (state === 'WANTED')      return '#F59E0B';
  if (state === 'HELD')        return '#10B981';
  if (state === 'PARTITIONED') return '#8B5CF6';
  if (state === 'BYZANTINE')   return '#EC4899';  // pink
  if (state === 'CASCADE')     return '#F97316';  // orange
  return '#EF4444';  // CRASHED
};

const HANDLE_STYLE: React.CSSProperties = {
  background: 'transparent',
  border: 'none',
  width: 1,
  height: 1,
  minWidth: 0,
  minHeight: 0,
  pointerEvents: 'none'
};

const NodeCard: React.FC<{ data: NodeData }> = ({ data }) => {
  const color = stateColor(data.state);
  const isWanted = data.state === 'WANTED';
  const isHeld = data.state === 'HELD';
  const isCrashed = data.state === 'CRASHED';
  const isByzantine = data.state === 'BYZANTINE';
  const isCascade = data.state === 'CASCADE';

  return (
    <div
      className={[
        'rounded-xl border px-3 py-2 text-sm shadow-lg',
        'bg-slate-900/60 border-slate-700/70',
        isWanted ? 'animate-pulseSoft' : '',
        isHeld ? 'animate-glow' : ''
      ].join(' ')}
      style={{ borderColor: `${color}80` }}
    >
      {/* Invisible handles required by React Flow for edge connections */}
      <Handle type="source" position={Position.Top}    style={HANDLE_STYLE} id="s-top"    />
      <Handle type="source" position={Position.Right}  style={HANDLE_STYLE} id="s-right"  />
      <Handle type="source" position={Position.Bottom} style={HANDLE_STYLE} id="s-bottom" />
      <Handle type="source" position={Position.Left}   style={HANDLE_STYLE} id="s-left"   />
      <Handle type="target" position={Position.Top}    style={HANDLE_STYLE} id="t-top"    />
      <Handle type="target" position={Position.Right}  style={HANDLE_STYLE} id="t-right"  />
      <Handle type="target" position={Position.Bottom} style={HANDLE_STYLE} id="t-bottom" />
      <Handle type="target" position={Position.Left}   style={HANDLE_STYLE} id="t-left"   />

      <div className="flex items-center justify-between gap-3">
        <div className="font-semibold">{data.label}</div>
        <div className="flex items-center gap-2">
          {isCrashed ? <span title="CRASHED">⚠️</span> : null}
          {isByzantine ? <span title="BYZANTINE">⚡</span> : null}
          {isCascade ? <span title="CASCADE">⛓</span> : null}
          {data.hasLatency ? (
            <span
              title="LATENCY injected"
              className="rounded-md px-1.5 py-0.5 text-xs font-semibold"
              style={{ background: 'rgba(251,191,36,0.15)', color: '#FBBF24', border: '1px solid rgba(251,191,36,0.4)' }}
            >
              ⏱ LAG
            </span>
          ) : null}
          <span
            className="rounded-md px-2 py-0.5 text-xs font-semibold"
            style={{ background: `${color}22`, color }}
          >
            {data.state}
          </span>
        </div>
      </div>
    </div>
  );
};

const nodeTypes: NodeTypes = {
  nodeCard: NodeCard
};

const edgeStroke = (msgType: Message['msgType']) => {
  if (msgType === 'REQUEST') return '#F59E0B';
  if (msgType === 'REPLY') return '#60A5FA';
  return '#94A3B8';
};

const makeEdge = (m: Message): Edge => {
  const stroke = edgeStroke(m.msgType);
  return {
    id: m.id,
    source: m.from,
    target: m.to,
    type: 'default',
    animated: true,
    style: { stroke, strokeWidth: 2 },
    markerEnd: { type: 'arrowclosed', color: stroke },
    data: { msgType: m.msgType }
  };
};

const toRad = (deg: number) => (deg * Math.PI) / 180;

export const NodeGraph: React.FC = () => {
  const nodesMap      = useSimulationStore((s) => s.nodes);
  const messages      = useSimulationStore((s) => s.messages);
  const latencyNodes  = useSimulationStore((s) => s.latencyNodes);

  const nodeList = useMemo(() => Array.from(nodesMap.values()), [nodesMap]);

  const flowNodes: Node[] = useMemo(() => {
    const count = nodeList.length;
    const radius = 210;
    const centerX = 320;
    const centerY = 250;

    if (count === 0) return [];

    return nodeList.map((n, idx) => {
      const angle = toRad((360 / count) * idx - 90);
      const x = centerX + radius * Math.cos(angle);
      const y = centerY + radius * Math.sin(angle);
      return {
        id: n.id,
        type: 'nodeCard',
        position: { x, y },
        draggable: false,
        selectable: false,
        data: { label: n.id, state: n.state, hasLatency: latencyNodes.has(n.id) } satisfies NodeData
      };
    });
  }, [nodeList, latencyNodes]);

  const flowEdges: Edge[] = useMemo(() => {
    return messages.map(makeEdge);
  }, [messages]);

  return (
    <div className="h-full w-full rounded-lg border border-slate-700/60 bg-slate-900/20">
      <ReactFlow
        nodes={flowNodes}
        edges={flowEdges}
        nodeTypes={nodeTypes}
        fitView
        fitViewOptions={{ padding: 0.2 }}
        nodesDraggable={false}
        nodesConnectable={false}
        elementsSelectable={false}
        connectionLineType={ConnectionLineType.Bezier}
        proOptions={{ hideAttribution: true }}
      >
        <Background gap={18} size={1} color="#334155" />
        <Controls showInteractive={false} />
      </ReactFlow>
    </div>
  );
};

