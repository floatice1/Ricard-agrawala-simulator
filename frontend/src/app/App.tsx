import React, { useEffect, useMemo, useState } from 'react';
import { AuthProvider } from '../auth/AuthContext';
import { useAuth } from '../auth/useAuth';
import { LoginPage } from '../pages/LoginPage';
import { SimulationPage } from '../pages/SimulationPage';
import { verifyEmail } from '../api/apiClient';

const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL as string) || 'http://localhost:8080';

type VerifyState = 'idle' | 'pending' | 'ok' | 'error';

const VerifyPage: React.FC<{ state: VerifyState }> = ({ state }) => (
  <div className="min-h-full bg-appBg text-slate-100 font-ui flex items-center justify-center">
    <div className="surface rounded-2xl border border-slate-700/60 p-8 max-w-sm w-full text-center shadow-xl">
      {state === 'pending' && (
        <p className="text-slate-300">Weryfikacja adresu email…</p>
      )}
      {state === 'ok' && (
        <>
          <p className="text-green-400 font-semibold text-lg">Email zweryfikowany!</p>
          <p className="mt-2 text-sm text-slate-400">Możesz się teraz zalogować.</p>
          <a
            href="/"
            className="mt-5 inline-block rounded-lg bg-appAccent px-5 py-2 text-sm font-semibold text-slate-950"
          >
            Zaloguj się
          </a>
        </>
      )}
      {state === 'error' && (
        <>
          <p className="text-red-400 font-semibold text-lg">Weryfikacja nie powiodła się</p>
          <p className="mt-2 text-sm text-slate-400">Link jest nieprawidłowy lub wygasł.</p>
          <a
            href="/"
            className="mt-5 inline-block rounded-lg border border-slate-600/70 px-5 py-2 text-sm text-slate-300 hover:border-slate-500"
          >
            Powrót
          </a>
        </>
      )}
    </div>
  </div>
);

const AppInner: React.FC = () => {
  const { auth, clearAuth } = useAuth();
  const apiBaseUrl = useMemo(() => API_BASE_URL, []);
  const [verifyState, setVerifyState] = useState<VerifyState>('idle');

  useEffect(() => {
    const params = new URLSearchParams(window.location.search);
    const token = params.get('verifyToken');
    if (!token) return;
    setVerifyState('pending');
    verifyEmail(apiBaseUrl, token)
      .then(() => setVerifyState('ok'))
      .catch(() => setVerifyState('error'));
  }, [apiBaseUrl]);

  if (verifyState !== 'idle') return <VerifyPage state={verifyState} />;

  if (!auth) return <LoginPage apiBaseUrl={apiBaseUrl} />;

  return <SimulationPage apiBaseUrl={apiBaseUrl} onLogout={clearAuth} />;
};

export const App: React.FC = () => (
  <AuthProvider>
    <AppInner />
  </AuthProvider>
);
