import React from 'react';
import { Navigate, Outlet } from 'react-router-dom';
import { useAuth } from '../auth/useAuth';

export const GuestRoute: React.FC = () => {
  const { auth } = useAuth();
  return auth ? <Navigate to="/simulation" replace /> : <Outlet />;
};
