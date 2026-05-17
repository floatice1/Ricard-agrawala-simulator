import React, { useMemo, useState } from 'react';
import { authLogin, authRegister, authVerifyMfa } from '../api/apiClient';
import { useAuth } from '../auth/useAuth';

export type LoginPageProps = {
  apiBaseUrl: string;
};

export const LoginPage: React.FC<LoginPageProps> = ({ apiBaseUrl }) => {
  const { setAuth } = useAuth();

  const [mode, setMode] = useState<'LOGIN' | 'REGISTER' | 'REGISTER_SUCCESS'>('LOGIN');

  // Login state
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [totpCode, setTotpCode] = useState('');
  const [step, setStep] = useState<'PASSWORD' | 'MFA'>('PASSWORD');
  const [tempToken, setTempToken] = useState<string>('');
  const [error, setError] = useState<string>('');

  // Register state
  const [regUsername, setRegUsername] = useState('');
  const [regPassword, setRegPassword] = useState('');
  const [regEmail, setRegEmail] = useState('');
  const [regError, setRegError] = useState('');
  const [regLoading, setRegLoading] = useState(false);
  const [qrCodeUrl, setQrCodeUrl] = useState('');

  const canSubmitLogin = useMemo(() => {
    if (step === 'PASSWORD') {
      return username.trim().length > 0 && password.trim().length > 0;
    }
    return totpCode.trim().length === 6 && tempToken.trim().length > 0;
  }, [password, step, tempToken, totpCode, username]);

  const canSubmitRegister = regUsername.trim().length > 0 && regPassword.trim().length > 0;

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
        refreshToken: resp.refreshToken,
      });
    } catch (err) {
      setError(err instanceof Error ? err.message : 'MFA verification failed');
    }
  };

  const handleRegister = async (e: React.FormEvent) => {
    e.preventDefault();
    setRegError('');
    setRegLoading(true);
    try {
      const resp = await authRegister(apiBaseUrl, {
        username: regUsername,
        password: regPassword,
        email: regEmail.trim() || undefined,
      });
      setQrCodeUrl(resp.qrCodeUrl);
      setMode('REGISTER_SUCCESS');
    } catch (err) {
      setRegError(err instanceof Error ? err.message : 'Registration failed');
    } finally {
      setRegLoading(false);
    }
  };

  const goToLogin = () => {
    setMode('LOGIN');
    setRegUsername('');
    setRegPassword('');
    setRegEmail('');
    setRegError('');
    setError('');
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

          {mode === 'REGISTER_SUCCESS' ? (
            <div className="space-y-4">
              <div className="rounded-lg border border-green-500/30 bg-green-500/10 p-3 text-sm text-green-200">
                <div className="font-semibold">Konto utworzone!</div>
                {regEmail.trim() ? (
                  <div className="mt-1 text-green-300/80">
                    Sprawdź konsolę backendu — pojawi się link weryfikacyjny. Kliknij go, aby aktywować konto.
                  </div>
                ) : null}
              </div>

              <div className="rounded-lg border border-amber-500/30 bg-amber-500/10 p-3 text-sm">
                <div className="mb-2 font-semibold text-amber-300">Skonfiguruj aplikację TOTP</div>
                <p className="mb-3 text-amber-200/80 text-xs">
                  Zeskanuj poniższy kod QR w Google Authenticator lub Authy,
                  albo wprowadź klucz ręcznie. Zapisz go teraz — nie będzie dostępny ponownie.
                </p>
                {qrCodeUrl ? (
                  <div className="flex flex-col items-center gap-3">
                    <img
                      src={`https://api.qrserver.com/v1/create-qr-code/?data=${encodeURIComponent(qrCodeUrl)}&size=180x180&bgcolor=1e293b&color=e2e8f0`}
                      alt="TOTP QR Code"
                      className="rounded-lg"
                      width={180}
                      height={180}
                    />
                    <div className="w-full">
                      <div className="mb-1 text-[11px] text-slate-400">Klucz do ręcznego wpisu:</div>
                      <div className="log-mono break-all rounded bg-slate-900/60 px-2 py-1.5 text-xs text-slate-200 select-all">
                        {(() => { try { return new URLSearchParams(qrCodeUrl.split('?')[1]).get('secret') ?? qrCodeUrl; } catch { return qrCodeUrl; } })()}
                      </div>
                    </div>
                  </div>
                ) : null}
              </div>

              <button
                type="button"
                onClick={goToLogin}
                className="w-full rounded-lg bg-appAccent px-4 py-2 font-semibold text-slate-950"
              >
                Zapisałem klucz — zaloguj się
              </button>
            </div>
          ) : mode === 'REGISTER' ? (
            <form onSubmit={handleRegister} className="space-y-4">
              <label className="block">
                <div className="mb-1 text-sm text-slate-300">Username</div>
                <input
                  className="w-full rounded-lg border border-slate-700 bg-slate-900/40 px-3 py-2 outline-none focus:border-appAccent"
                  value={regUsername}
                  onChange={(e) => setRegUsername(e.target.value)}
                  autoComplete="username"
                />
              </label>
              <label className="block">
                <div className="mb-1 text-sm text-slate-300">Password</div>
                <input
                  className="w-full rounded-lg border border-slate-700 bg-slate-900/40 px-3 py-2 outline-none focus:border-appAccent"
                  value={regPassword}
                  onChange={(e) => setRegPassword(e.target.value)}
                  type="password"
                  autoComplete="new-password"
                />
              </label>
              <label className="block">
                <div className="mb-1 text-sm text-slate-300">
                  Email <span className="text-slate-500">(opcjonalny — do weryfikacji)</span>
                </div>
                <input
                  className="w-full rounded-lg border border-slate-700 bg-slate-900/40 px-3 py-2 outline-none focus:border-appAccent"
                  value={regEmail}
                  onChange={(e) => setRegEmail(e.target.value)}
                  type="email"
                  autoComplete="email"
                  placeholder="user@example.com"
                />
              </label>
              {regError ? (
                <div className="rounded-lg border border-red-500/30 bg-red-500/10 p-2 text-sm text-red-200">{regError}</div>
              ) : null}
              <button
                className="w-full rounded-lg bg-appAccent px-4 py-2 font-semibold text-slate-950 disabled:opacity-50"
                type="submit"
                disabled={!canSubmitRegister || regLoading}
              >
                {regLoading ? 'Rejestrowanie…' : 'Zarejestruj się'}
              </button>
              <button
                type="button"
                className="w-full rounded-lg border border-slate-600/70 bg-slate-900/30 px-4 py-2 text-sm hover:border-slate-500"
                onClick={goToLogin}
              >
                Mam już konto — zaloguj się
              </button>
            </form>
          ) : (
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

              {error ? (
                <div className="rounded-lg border border-red-500/30 bg-red-500/10 p-2 text-sm text-red-200">{error}</div>
              ) : null}

              <button
                className="w-full rounded-lg bg-appAccent px-4 py-2 font-semibold text-slate-950 disabled:opacity-50"
                type="submit"
                disabled={!canSubmitLogin}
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
              ) : (
                <button
                  type="button"
                  className="w-full rounded-lg border border-slate-600/70 bg-slate-900/30 px-4 py-2 text-sm hover:border-slate-500"
                  onClick={() => { setMode('REGISTER'); setError(''); }}
                >
                  Nie masz konta? Zarejestruj się
                </button>
              )}
            </form>
          )}
        </div>

        <div className="mt-4 text-center text-xs text-slate-500">
          Logowanie działa przez backend: `/api/auth/login` → `/api/auth/verify-mfa`.
        </div>
      </div>
    </div>
  );
};
