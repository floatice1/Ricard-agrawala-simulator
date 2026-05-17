import axios from 'axios';

export type ApiClientOptions = {
  baseUrl: string;
  accessToken?: string;
};

export const createApiClient = ({ baseUrl, accessToken }: ApiClientOptions) => {
  const client = axios.create({
    baseURL: baseUrl,
    headers: { 'Content-Type': 'application/json' },
  });

  if (accessToken) {
    client.interceptors.request.use((config) => {
      config.headers ??= {};
      config.headers.Authorization = `Bearer ${accessToken}`;
      return config;
    });
  }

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

export type RegisterRequest  = { username: string; password: string; email?: string };
export type RegisterResponse = { qrCodeUrl: string };

export const authRegister = async (baseUrl: string, req: RegisterRequest): Promise<RegisterResponse> => {
  const client = createApiClient({ baseUrl });
  const { data } = await client.post<RegisterResponse>('/api/auth/register', req);
  return data;
};

export const verifyEmail = async (baseUrl: string, token: string): Promise<void> => {
  const client = createApiClient({ baseUrl });
  await client.get(`/api/auth/verify-email/${token}`);
};
