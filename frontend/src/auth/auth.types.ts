export type AuthRole = 'USER' | 'ADMIN';

export type AuthState = {
  userId: string;
  role: AuthRole;
  accessToken: string;
  refreshToken: string;
};
