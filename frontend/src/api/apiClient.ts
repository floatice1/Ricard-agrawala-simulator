import axios from 'axios';
import { useSimulationStore } from '../store/simulationStore';

export type ApiClientOptions = {
  baseUrl: string;
};

export const createApiClient = ({ baseUrl }: ApiClientOptions) => {
  const client = axios.create({
    baseURL: baseUrl,
    headers: {
      'Content-Type': 'application/json'
    }
  });

  client.interceptors.request.use((config) => {
    const token = useSimulationStore.getState().accessToken;
    if (token) {
      config.headers = config.headers ?? {};
      config.headers.Authorization = `Bearer ${token}`;
    }
    return config;
  });

  return client;
};

export type LoginStep1Request = { username: string; password: string };
export type LoginStep1Response = { tempToken: string; requiresMfa: boolean };

export type VerifyMfaRequest = { tempToken: string; totpCode: number };
export type VerifyMfaResponse = { userId: string; role: 'USER' | 'ADMIN'; accessToken: string; refreshToken: string };

export const authLogin = async (baseUrl: string, req: LoginStep1Request) => {
  const client = createApiClient({ baseUrl });
  const { data } = await client.post<LoginStep1Response>('/api/auth/login', req);
  return data;
};

export const authVerifyMfa = async (baseUrl: string, req: VerifyMfaRequest) => {
  const client = createApiClient({ baseUrl });
  const { data } = await client.post<VerifyMfaResponse>('/api/auth/verify-mfa', req);
  return data;
};

