import { useMemo, useState } from 'react';
import { createApiClient } from '../../api/apiClient';
import type { FaultType } from '../types/simulation.types';

export const useFaultInjection = (apiBaseUrl: string, accessToken: string) => {
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const client = useMemo(
    () => createApiClient({ baseUrl: apiBaseUrl, accessToken }),
    [apiBaseUrl, accessToken]
  );

  const inject = async (nodeId: string, faultType: FaultType, latencyMs?: number) => {
    if (!nodeId) return;
    setError(null);
    setLoading(true);
    try {
      const payload: { nodeId: string; faultType: FaultType; latencyMs?: number } = {
        nodeId,
        faultType,
      };
      if (faultType === 'LATENCY' && latencyMs !== undefined) {
        payload.latencyMs = latencyMs;
      }
      await client.post('/api/admin/fault-inject', payload);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Failed to inject fault');
    } finally {
      setLoading(false);
    }
  };

  return { inject, loading, error };
};
