import React, { createContext, useState } from 'react';
import type { AuthState } from './auth.types';

export type AuthContextValue = {
  auth: AuthState | null;
  setAuth: (a: AuthState) => void;
  clearAuth: () => void;
};

export const AuthContext = createContext<AuthContextValue | null>(null);

export const AuthProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [auth, setAuthState] = useState<AuthState | null>(null);

  return (
    <AuthContext.Provider value={{
      auth,
      setAuth: setAuthState,
      clearAuth: () => setAuthState(null),
    }}>
      {children}
    </AuthContext.Provider>
  );
};
