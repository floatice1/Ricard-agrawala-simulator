import React, { useMemo, useState } from 'react';
import type { AuthState } from '../app/App';
import { authLogin, authVerifyMfa } from '../api/apiClient';
import { useSimulationStore } from '../store/simulationStore';

export type LoginPageProps = {
  apiBaseUrl: string;
  onLoggedIn: (auth: AuthState) => void;
};

export const LoginPage: React.FC<LoginPageProps> = ({ apiBaseUrl, onLoggedIn }) => {
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [totpCode, setTotpCode] = useState('');
  const [step, setStep] = useState<'PASSWORD' | 'MFA'>('PASSWORD');
  const [tempToken, setTempToken] = useState<string>('');
  const [error, setError] = useState<string>('');

  const setAuth = useSimulationStore((s) => s.setAuth);

  const canSubmit = useMemo(() => {
    if (step === 'PASSWORD') {
      return username.trim().length > 0 && password.trim().length > 0;
    }
    return totpCode.trim().length === 6 && tempToken.trim().length > 0;
  }, [password, step, tempToken, totpCode, username]);

  const handleLogin = async (e: React.FormEvent) => {
    e.preventDefault();
    setError('');

    if (step === 'PASSWORD') {
      try {
        const resp = await authLogin(apiBaseUrl, { username, password });
        if (!resp.requiresMfa) {
          throw new Error('MFA not required response is not supported');
        }
        setTempToken(resp.tempToken);
        setStep('MFA');
      } catch (err) {
        setError(err instanceof Error ? err.message : 'Login failed');
      }
      return;
    }

    try {
      const code = Number(totpCode);
      if (!Number.isFinite(code)) {
        setError('Invalid TOTP code');
        return;
      }
      const resp = await authVerifyMfa(apiBaseUrl, { tempToken, totpCode: code });

      setAuth({
        userId: resp.userId,
        role: resp.role,
        accessToken: resp.accessToken,
        refreshToken: resp.refreshToken
      });

      onLoggedIn({
        userId: resp.userId,
        role: resp.role,
        accessToken: resp.accessToken,
        refreshToken: resp.refreshToken
      });
    } catch (err) {
      setError(err instanceof Error ? err.message : 'MFA verification failed');
    }
  };

  return (
    <div className="min-h-full bg-appBg text-slate-100 font-ui">
      <div className="mx-auto flex min-h-full w-full max-w-md flex-col justify-center p-6">
        <div className="surface rounded-2xl border border-slate-700/60 p-6 shadow-xl">
          <div className="mb-6">
            <div className="text-sm text-slate-400">Symulator</div>
            <div className="text-2xl font-semibold">Algorytm Ricarta-Agrawali</div>
            <div className="mt-2 text-sm text-slate-400">
              Backend: <span className="log-mono text-slate-200">{apiBaseUrl}</span>
            </div>
          </div>

          <form onSubmit={handleLogin} className="space-y-4">
            <label className="block">
              <div className="mb-1 text-sm text-slate-300">Username</div>
              <input
                className="w-full rounded-lg border border-slate-700 bg-slate-900/40 px-3 py-2 outline-none focus:border-appAccent"
                value={username}
                onChange={(ev) => setUsername(ev.target.value)}
                autoComplete="username"
                disabled={step === 'MFA'}
              />
            </label>

            {step === 'PASSWORD' ? (
              <label className="block">
                <div className="mb-1 text-sm text-slate-300">Password</div>
                <input
                  className="w-full rounded-lg border border-slate-700 bg-slate-900/40 px-3 py-2 outline-none focus:border-appAccent"
                  value={password}
                  onChange={(ev) => setPassword(ev.target.value)}
                  autoComplete="current-password"
                  type="password"
                />
              </label>
            ) : (
              <label className="block">
                <div className="mb-1 text-sm text-slate-300">TOTP (6 cyfr)</div>
                <input
                  className="w-full rounded-lg border border-slate-700 bg-slate-900/40 px-3 py-2 font-mono outline-none focus:border-appAccent"
                  value={totpCode}
                  onChange={(ev) => setTotpCode(ev.target.value)}
                  inputMode="numeric"
                  placeholder="123456"
                  maxLength={6}
                />
              </label>
            )}

            {error ? <div className="rounded-lg border border-red-500/30 bg-red-500/10 p-2 text-sm text-red-200">{error}</div> : null}

            <button
              className="w-full rounded-lg bg-appAccent px-4 py-2 font-semibold text-slate-950 disabled:opacity-50"
              type="submit"
              disabled={!canSubmit}
            >
              {step === 'PASSWORD' ? 'Dalej' : 'Zweryfikuj MFA'}
            </button>

            {step === 'MFA' ? (
              <button
                type="button"
                className="w-full rounded-lg border border-slate-600/70 bg-slate-900/30 px-4 py-2 text-sm hover:border-slate-500"
                onClick={() => {
                  setStep('PASSWORD');
                  setTempToken('');
                  setTotpCode('');
                  setError('');
                }}
              >
                Wróć
              </button>
            ) : null}
          </form>
        </div>

        <div className="mt-4 text-center text-xs text-slate-500">
          Logowanie działa przez backend: `/api/auth/login` → `/api/auth/verify-mfa`.
        </div>
      </div>
    </div>
  );
};

