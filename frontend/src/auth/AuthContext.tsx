import React, { createContext, useState } from 'react';
import type { AuthState } from './auth.types';

const STORAGE_KEY = 'ricart_auth';

const loadAuth = (): AuthState | null => {
  try {
    const raw = sessionStorage.getItem(STORAGE_KEY);
    return raw ? (JSON.parse(raw) as AuthState) : null;
  } catch {
    return null;
  }
};

export type AuthContextValue = {
  auth: AuthState | null;
  setAuth: (a: AuthState) => void;
  clearAuth: () => void;
};

export const AuthContext = createContext<AuthContextValue | null>(null);

export const AuthProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [auth, setAuthState] = useState<AuthState | null>(loadAuth);

  const setAuth = (a: AuthState) => {
    sessionStorage.setItem(STORAGE_KEY, JSON.stringify(a));
    setAuthState(a);
  };

  const clearAuth = () => {
    sessionStorage.removeItem(STORAGE_KEY);
    setAuthState(null);
  };

  return (
    <AuthContext.Provider value={{ auth, setAuth, clearAuth }}>
      {children}
    </AuthContext.Provider>
  );
};
