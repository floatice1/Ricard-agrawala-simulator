import { useMemo, useState } from 'react';
import { createApiClient } from '../../api/apiClient';
import { useSimulationStore } from '../../store/simulationStore';

export const useSimulationControls = (apiBaseUrl: string, accessToken: string) => {
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const resetSimulation = useSimulationStore((s) => s.resetSimulation);

  const client = useMemo(
    () => createApiClient({ baseUrl: apiBaseUrl, accessToken }),
    [apiBaseUrl, accessToken]
  );

  const start = async (nodeCount: number) => {
    setError(null);
    setLoading(true);
    try {
      resetSimulation();
      await client.post('/api/simulation/start', { nodeCount });
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Failed to start simulation');
    } finally {
      setLoading(false);
    }
  };

  const requestCs = async (nodeId: string) => {
    setError(null);
    setLoading(true);
    try {
      await client.post(`/api/simulation/node/${encodeURIComponent(nodeId)}/request-cs`);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Failed to request critical section');
    } finally {
      setLoading(false);
    }
  };

  const reset = async () => {
    setError(null);
    setLoading(true);
    try {
      await client.post('/api/simulation/reset');
      resetSimulation();
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Failed to reset simulation');
    } finally {
      setLoading(false);
    }
  };

  const configure = async (criticalSectionDurationMs: number, replyTimeoutMs?: number) => {
    setError(null);
    try {
      await client.post('/api/simulation/config', {
        criticalSectionDurationMs,
        replyTimeoutMs: replyTimeoutMs ?? 0,
      });
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Failed to configure simulation');
    }
  };

  const recoverNode = async (nodeId: string) => {
    setError(null);
    setLoading(true);
    try {
      await client.post(`/api/simulation/node/${encodeURIComponent(nodeId)}/recover`);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Failed to recover node');
    } finally {
      setLoading(false);
    }
  };

  return { start, requestCs, reset, configure, recoverNode, loading, error };
};
