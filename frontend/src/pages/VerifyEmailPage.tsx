import React, { useEffect, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { verifyEmail } from '../api/apiClient';
import { API_BASE_URL } from '../config';

type VerifyState = 'pending' | 'ok' | 'error';

export const VerifyEmailPage: React.FC = () => {
  const [params] = useSearchParams();
  const [state, setState] = useState<VerifyState>('pending');

  useEffect(() => {
    const token = params.get('verifyToken');
    if (!token) {
      setState('error');
      return;
    }
    verifyEmail(API_BASE_URL, token)
      .then(() => setState('ok'))
      .catch(() => setState('error'));
  }, [params]);

  return (
    <div className="flex min-h-screen items-center justify-center">
      <div className="surface rounded-2xl border border-slate-700/60 p-8 max-w-sm w-full text-center shadow-xl">
        {state === 'pending' && (
          <p className="text-slate-300">Weryfikacja adresu email…</p>
        )}
        {state === 'ok' && (
          <>
            <p className="text-green-400 font-semibold text-lg">Email zweryfikowany!</p>
            <p className="mt-2 text-sm text-slate-400">Możesz się teraz zalogować.</p>
            <a
              href="/login"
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
              href="/login"
              className="mt-5 inline-block rounded-lg border border-slate-600/70 px-5 py-2 text-sm text-slate-300 hover:border-slate-500"
            >
              Powrót
            </a>
          </>
        )}
      </div>
    </div>
  );
};
