import React from 'react';
import { Navigate, Outlet } from 'react-router-dom';
import { useAuth } from '../auth/useAuth';

export const ProtectedRoute: React.FC = () => {
  const { auth } = useAuth();
  return auth ? <Outlet /> : <Navigate to="/login" replace />;
};
