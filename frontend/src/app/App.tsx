import React, { useMemo, useState } from 'react';
import { LoginPage } from '../pages/LoginPage';
import { SimulationPage } from '../pages/SimulationPage';

export type AuthRole = 'USER' | 'ADMIN';

export type AuthState = {
  userId: string;
  role: AuthRole;
  accessToken: string;
  refreshToken: string;
};

export const App: React.FC = () => {
  const [auth, setAuth] = useState<AuthState | null>(null);

  const apiBaseUrl = useMemo(() => {
    return 'http://localhost:8080';
  }, []);

  if (!auth) {
    return <LoginPage apiBaseUrl={apiBaseUrl} onLoggedIn={setAuth} />;
  }

  return (
    <SimulationPage
      apiBaseUrl={apiBaseUrl}
      auth={auth}
      onLogout={() => setAuth(null)}
    />
  );
};

