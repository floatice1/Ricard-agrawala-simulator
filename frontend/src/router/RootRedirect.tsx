import React from 'react';
import { Navigate, useSearchParams } from 'react-router-dom';
import { useAuth } from '../auth/useAuth';

export const RootRedirect: React.FC = () => {
  const { auth } = useAuth();
  const [params] = useSearchParams();
  const verifyToken = params.get('verifyToken');

  if (verifyToken) {
    return <Navigate to={`/verify-email?verifyToken=${encodeURIComponent(verifyToken)}`} replace />;
  }
  return <Navigate to={auth ? '/simulation' : '/login'} replace />;
};
