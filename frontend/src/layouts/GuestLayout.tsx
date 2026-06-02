import React from 'react';
import { Outlet } from 'react-router-dom';

export const GuestLayout: React.FC = () => (
  <div className="min-h-screen bg-appBg text-slate-100 font-ui">
    <Outlet />
  </div>
);
