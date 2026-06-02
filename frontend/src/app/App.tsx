import React from 'react';
import { Navigate, Route, Routes } from 'react-router-dom';
import { AuthProvider } from '../auth/AuthContext';
import { GuestLayout } from '../layouts/GuestLayout';
import { DefaultLayout } from '../layouts/DefaultLayout';
import { ProtectedRoute } from '../router/ProtectedRoute';
import { GuestRoute } from '../router/GuestRoute';
import { RootRedirect } from '../router/RootRedirect';
import { LoginPage } from '../pages/LoginPage';
import { SimulationPage } from '../pages/SimulationPage';
import { VerifyEmailPage } from '../pages/VerifyEmailPage';

export const App: React.FC = () => (
  <AuthProvider>
    <Routes>
      <Route path="/" element={<RootRedirect />} />

      <Route element={<GuestRoute />}>
        <Route element={<GuestLayout />}>
          <Route path="/login" element={<LoginPage />} />
        </Route>
      </Route>

      <Route element={<GuestLayout />}>
        <Route path="/verify-email" element={<VerifyEmailPage />} />
      </Route>

      <Route element={<ProtectedRoute />}>
        <Route element={<DefaultLayout />}>
          <Route path="/simulation" element={<SimulationPage />} />
        </Route>
      </Route>

      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  </AuthProvider>
);
