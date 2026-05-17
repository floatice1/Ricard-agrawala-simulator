import React, { useMemo } from 'react';
import { AuthProvider } from '../auth/AuthContext';
import { useAuth } from '../auth/useAuth';
import { LoginPage } from '../pages/LoginPage';
import { SimulationPage } from '../pages/SimulationPage';

const API_BASE_URL = 'http://localhost:8080';

const AppInner: React.FC = () => {
  const { auth, clearAuth } = useAuth();

  const apiBaseUrl = useMemo(() => API_BASE_URL, []);

  if (!auth) {
    return <LoginPage apiBaseUrl={apiBaseUrl} />;
  }

  return (
    <SimulationPage
      apiBaseUrl={apiBaseUrl}
      onLogout={clearAuth}
    />
  );
};

export const App: React.FC = () => (
  <AuthProvider>
    <AppInner />
  </AuthProvider>
);
